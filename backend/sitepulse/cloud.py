"""Read-only view of the owner's cloud accounts, and a guardian that checks websites after a deployment.

Nothing here can change, buy, pause or delete anything: every request is a GET.
"""

import json
import math
from datetime import datetime, timezone

from .developer import SECRETS
from .oracle import Oracle
from .providers import GitHub, Http, ProviderError, Supabase

SLOWER_FACTOR, SLOWER_MS = 1.5, 700
EXPIRY_DAYS = (1, 3, 7, 14, 30)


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

    def projects(self) -> list[dict]:
        data = self.http.call("GET", "/v9/projects", params=self._team | {"limit": 50}).json()
        return [{"id": p["id"], "name": p["name"], "framework": p.get("framework") or ""} for p in data["projects"]]

    def domains(self, project: str) -> list[dict]:
        data = self.http.call("GET", f"/v9/projects/{project}/domains", params=self._team).json()
        return [{"name": d["name"], "verified": bool(d.get("verified"))} for d in data["domains"]]

    def build_log(self, deployment: str, lines: int = 60) -> list[str]:
        """The end of the build log. Anything that looks like a secret is removed."""
        events = self.http.call("GET", f"/v3/deployments/{deployment}/events", params=self._team | {"builds": 1, "limit": 400}).json()
        texts = [str(e.get("text") or (e.get("payload") or {}).get("text") or "") for e in events if isinstance(e, dict)]
        return [SECRETS.sub("[removed]", t)[:300] for t in texts if t.strip()][-lines:]


class GitHubDeployments:
    """Production deployments that a host such as Vercel reports to a connected GitHub repository. A read-only token is enough."""

    STATES = {"success": "READY", "inactive": "READY", "failure": "ERROR", "error": "ERROR"}

    def __init__(self, github: GitHub):
        self.http = github.http

    def latest(self, repo: str) -> dict | None:
        found = self.http.call("GET", f"/repos/{repo}/deployments", params={"environment": "Production", "per_page": 1}).json()
        if not found:
            return None
        d = found[0]
        statuses = self.http.call("GET", f"/repos/{repo}/deployments/{d['id']}/statuses", params={"per_page": 1}).json()
        return {"id": f"github-{d['id']}", "project": repo, "state": self.STATES.get(statuses[0]["state"] if statuses else "", "BUILDING"),
                "created_at": _seconds(d["created_at"]), "commit": d["sha"][:7]}

    def token_expires(self) -> float | None:
        """GitHub names the end of a token in every answer. None for a token without an end."""
        end = self.http.call("GET", "/rate_limit").headers.get("github-authentication-token-expiration", "")
        try:
            return datetime.strptime(end, "%Y-%m-%d %H:%M:%S %z").timestamp() if end[-5:-4] in "+-" else datetime.strptime(end, "%Y-%m-%d %H:%M:%S UTC").replace(tzinfo=timezone.utc).timestamp()
        except ValueError:
            return None


class CloudAccounts:
    def __init__(self, vercel: Vercel, supabase: Supabase, github: GitHub, oracle: Oracle):
        self.oracle = oracle
        self.vercel, self._supabase, self._github = vercel, supabase, github

    def repository(self, repo: str) -> dict:
        """Open pull requests, releases and known security problems of one repository on the server's list."""
        def ask(function):
            try:
                return {"items": function(), "error": None}
            except ProviderError as error:
                return {"items": [], "error": str(error)}

        call, root = self._github.http.call, f"/repos/{repo}"
        return {
            "pulls": ask(lambda: [{"number": p["number"], "title": p["title"], "draft": p.get("draft", False), "url": p["html_url"]} for p in call("GET", root + "/pulls", params={"per_page": 10}).json()]),
            "releases": ask(lambda: [{"tag": r["tag_name"], "at": _seconds(r["published_at"]), "url": r["html_url"]} for r in call("GET", root + "/releases", params={"per_page": 5}).json()]),
            "alerts": ask(lambda: [{"package": a["dependency"]["package"]["name"], "severity": a["security_advisory"]["severity"], "title": a["security_advisory"]["summary"][:160], "url": a["html_url"]}
                                   for a in call("GET", root + "/dependabot/alerts", params={"state": "open", "per_page": 20}).json()])}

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
                "oracle": ask(self.oracle.instances)}


class DeploymentGuardian:
    """Compares a website before and after each new production deployment. It recommends a rollback and never performs one."""

    def __init__(self, db, vercel: Vercel, monitor, notifier, clock, github: GitHub | None = None):
        self._db, self._vercel, self._monitor, self._notifier, self._clock = db, vercel, monitor, notifier, clock
        self._github = GitHubDeployments(github) if github else None

    def _latest(self, project: str) -> dict | None:
        """A name with a slash is a GitHub repository, any other name is a Vercel project."""
        if "/" in project:
            return self._github.latest(project) if self._github else None
        return next(iter(self._vercel.deployments(project, 1)), None)

    def _token(self) -> None:
        """Looks once a day whether the GitHub token ends soon."""
        if not self._github or not self._github.http.configured or self._clock() - self._db.setting("token_seen", 0) < 24 * 3600:
            return
        self._db.set_setting("token_seen", self._clock())
        try:
            end = self._github.token_expires()
        except ProviderError as error:
            self._remind("refused", "The GitHub access of the backend does not work", str(error))
            return
        left = math.ceil((end - self._clock()) / 86400) if end else 999
        step = next((d for d in EXPIRY_DAYS if left <= d), None)
        self._remind(f"{end}-{step}" if step else "", f"The GitHub access of the backend ends in {max(left, 0)} days", "Create a new read-only token and replace it in the settings of the backend.")

    def _remind(self, about: str, title: str, body: str) -> None:
        """Each stage is told once, not every day."""
        if about and about != self._db.setting("token_told", ""):
            self._notifier.add("security", "WARNING", title, body, "sitepulse://cloud", f"github-token-{about}")
        self._db.set_setting("token_told", about)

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
        self._token()
        seen, results = self._db.setting("deploy_seen", {}), self.results()
        for site_id, project in self.links().items():
            site = self._db.one("SELECT * FROM sites WHERE id = ?", int(site_id))
            if site is None:
                continue
            try:
                latest = self._latest(project)
            except (ProviderError, KeyError, IndexError, TypeError, ValueError):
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
            result["problems"] = [f"The host reports {deployment['state']}. The earlier version stays online"]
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
            advice = "" if result["verdict"] == "FAILED" else " Consider going back to the previous version at your host."
            self._notifier.add("deployment", "HIGH", f"{site['name']}: problem after an update", "; ".join(result["problems"]) + "." + advice,
                               "sitepulse://deployments", f"deployment:{deployment['id']}")
        return result
