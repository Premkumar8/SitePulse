"""Read-only view of the owner's cloud accounts, and a guardian that checks websites after a deployment.

Nothing here can change, buy, pause or delete anything: every request is a GET.
"""

import json
from datetime import datetime

from .providers import GitHub, Http, ProviderError, Supabase

SLOWER_FACTOR, SLOWER_MS = 1.5, 700


def _seconds(iso: str) -> float:
    return datetime.fromisoformat(iso.replace("Z", "+00:00")).timestamp()


class Vercel:
    def __init__(self, token: str, team: str = "", client=None):
        self.http = Http("https://api.vercel.com", token, client)
        self._team = {"teamId": team} if team else {}

    def deployments(self, project: str = "", limit: int = 20) -> list[dict]:
        params = self._team | {"limit": limit, "target": "production"} | ({"projectId": project} if project else {})
        data = self.http.call("GET", "/v6/deployments", params=params).json()
        return [{"id": d["uid"], "project": d["name"], "state": d.get("state") or d.get("readyState") or "UNKNOWN", "created_at": d["created"] / 1000,
                 "ready_at": d["ready"] / 1000 if d.get("ready") else None, "commit": (d.get("meta") or {}).get("githubCommitSha", "")[:7]}
                for d in data["deployments"]]


class CloudAccounts:
    def __init__(self, vercel: Vercel, supabase: Supabase, github: GitHub):
        self.vercel, self._supabase, self._github = vercel, supabase, github

    def overview(self, repos: list[str]) -> dict:
        """Each provider answers alone, so one missing token does not hide the others."""
        def ask(function):
            try:
                return {"items": function(), "error": None}
            except ProviderError as error:
                return {"items": [], "error": str(error)}
            except (KeyError, TypeError, ValueError):
                return {"items": [], "error": "The provider answered in an unknown format"}

        def projects():
            found = self._supabase.http.call("GET", "/projects").json()
            return [{"name": p["name"], "status": p["status"], "region": p.get("region", "")} for p in found]

        def runs():
            rows = []
            for repo in repos:
                data = self._github.http.call("GET", f"/repos/{repo}/actions/runs", params={"per_page": 5}).json()
                rows += [{"repo": repo, "name": r["name"], "status": r.get("conclusion") or r["status"], "created_at": _seconds(r["created_at"])}
                         for r in data["workflow_runs"]]
            return sorted(rows, key=lambda r: -r["created_at"])

        return {"vercel": ask(self.vercel.deployments), "supabase": ask(projects), "github": ask(runs),
                "oracle": {"items": [], "error": "Not connected. The visual inspector is the only service used on the Oracle server"}}


class DeploymentGuardian:
    """Compares a website before and after each new production deployment. It recommends a rollback and never performs one."""

    def __init__(self, db, vercel: Vercel, monitor, notifier, clock):
        self._db, self._vercel, self._monitor, self._notifier, self._clock = db, vercel, monitor, notifier, clock

    def link(self, site_id: int, project: str) -> None:
        links = self._db.setting("deploy_links", {})
        links.pop(str(site_id), None)
        if project:
            links[str(site_id)] = project
        self._db.set_setting("deploy_links", links)

    def links(self) -> dict:
        return self._db.setting("deploy_links", {})

    def results(self) -> list[dict]:
        return self._db.setting("deploy_results", [])

    def run(self) -> None:
        if not self._vercel.http.configured:
            return
        seen, results = self._db.setting("deploy_seen", {}), self.results()
        for site_id, project in self.links().items():
            site = self._db.one("SELECT * FROM sites WHERE id = ?", int(site_id))
            if site is None:
                continue
            try:
                latest = next(iter(self._vercel.deployments(project, 1)), None)
            except ProviderError:
                continue
            if latest is None or latest["state"] not in ("READY", "ERROR", "CANCELED") or seen.get(site_id) == latest["id"]:
                continue
            first, seen[site_id] = site_id not in seen, latest["id"]
            # The deployment that was live before the guardian was switched on is the starting point, not news.
            if first or self._clock() - latest["created_at"] > 24 * 3600:
                continue
            results.insert(0, self._judge(site, latest))
        self._db.set_setting("deploy_seen", seen)
        self._db.set_setting("deploy_results", results[:50])

    def _judge(self, site: dict, deployment: dict) -> dict:
        result = {"site": site["name"], "at": self._clock(), "deployment": deployment["id"], "commit": deployment["commit"], "problems": []}
        if deployment["state"] != "READY":
            result["verdict"] = "FAILED"
            result["problems"] = [f"Vercel reports {deployment['state']}. The earlier version stays online"]
        else:
            broken_before = self._monitor.active_incident(site["id"]) is not None
            usual = self._db.one("SELECT AVG(response_ms) ms, COUNT(*) n FROM (SELECT response_ms FROM checks WHERE site_id = ? AND ok = 1 AND at < ? "
                                 "ORDER BY at DESC LIMIT 20) recent", site["id"], deployment["created_at"])
            after = self._monitor.check(site)
            if not after.usable:
                # A site that was already broken was not broken by this deployment.
                result["problems"].append(after.headline + (" (this problem is older than the update)" if broken_before else ""))
            if usual["n"] >= 5 and after.response_ms and after.response_ms > usual["ms"] * SLOWER_FACTOR and after.response_ms - usual["ms"] > SLOWER_MS:
                result["problems"].append(f"Slower: {after.response_ms} ms, usually {round(usual['ms'])} ms")
            if self._monitor.visual.configured:
                look = self._monitor.inspect(site, "oneplus7", "deployment")
                if look["state"] == "FAIL":
                    result["problems"] += [f["detail"] for f in json.loads(look["findings"]) if f["severity"] == "critical"]
            result["verdict"] = "PROBLEM" if result["problems"] else "GOOD"
        if result["verdict"] != "GOOD":
            advice = "" if result["verdict"] == "FAILED" else " Consider going back to the previous version in Vercel."
            self._notifier.add("deployment", "HIGH", f"{site['name']}: problem after an update", "; ".join(result["problems"]) + "." + advice,
                               "sitepulse://deployments", f"deployment:{deployment['id']}")
        return result
