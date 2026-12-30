"""The backend's GitHub code against the real GitHub. Every request is a GET, with the short-lived read-only token of this run."""
import os
import sys
import time

sys.path.insert(0, "backend")
from sitepulse.cloud import CloudAccounts, GitHubDeployments, Vercel  # noqa: E402
from sitepulse.oracle import Oracle  # noqa: E402
from sitepulse.providers import GitHub, ProviderError, Supabase  # noqa: E402

REPO, failed = "Premkumar8/SitePulse", False


def check(name, good, detail=""):
    global failed
    failed |= not good
    print(("PASS " if good else "FAIL ") + name + (f" ({detail})" if detail else ""), flush=True)


github = GitHub(os.environ["LIVE_GITHUB_TOKEN"])
cloud = CloudAccounts(Vercel(""), Supabase(""), github, Oracle("", "", "", "", "", ""))
seen = cloud.overview([REPO])
runs = seen["github"]["items"]
check("workflow runs of Site Pulse are read", seen["github"]["error"] is None and len(runs) > 0, f"newest: {runs[0]['name']}, {runs[0]['status']}" if runs else str(seen["github"]["error"]))
check("a provider without a token explains itself and hides nothing else", seen["vercel"]["error"] and seen["supabase"]["error"], seen["vercel"]["error"])
repo = cloud.repository(REPO)
check("releases are read", repo["releases"]["error"] is None and repo["releases"]["items"][0]["tag"].startswith("build-"), repo["releases"]["items"][0]["tag"])
check("open pull requests are read", repo["pulls"]["error"] is None, f"{len(repo['pulls']['items'])} open")
print("INFO package alerts:", repo["alerts"]["error"] or f"{len(repo['alerts']['items'])} open")
guard = GitHubDeployments(github)
own = guard.latest(REPO)
print("INFO production deployments of Site Pulse registered on GitHub:", own or "none, so there is nothing to guard")
other = guard.latest("vercel/next.js")
check("a real deployment on GitHub is understood", other is None or (other["state"] in ("READY", "ERROR", "BUILDING") and other["created_at"] < time.time()), str(other))
print("INFO end of the token:", guard.token_expires() or "not named by GitHub for a token of a workflow")
try:
    GitHub("ghp_wrong").http.call("GET", f"/repos/{REPO}")
    check("a wrong token is refused", False)
except ProviderError as error:
    check("a wrong token is explained without showing it", "ghp_" not in str(error), str(error))
sys.exit(failed)
