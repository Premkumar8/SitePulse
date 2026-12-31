"""The deployment guardian with real, public deployment records of GitHub. Read-only: every request to GitHub is a GET.

The repository belongs to somebody else and is only read. The website that is checked is a public page made for practice, so a "good" or "bad"
verdict here says nothing about that repository. The clock is set to shortly after the real deployment.
"""
import os
import sys
import tempfile

sys.path.insert(0, "backend")
from sitepulse.cloud import DeploymentGuardian, Vercel, _seconds  # noqa: E402
from sitepulse.db import Database  # noqa: E402
from sitepulse.doctor import Doctor  # noqa: E402
from sitepulse.monitor import Monitor  # noqa: E402
from sitepulse.net import Fetcher  # noqa: E402
from sitepulse.notify import Notifier  # noqa: E402
from sitepulse.providers import GitHub, ProviderError  # noqa: E402
from sitepulse.visual import VisualStore  # noqa: E402

CANDIDATES = ["vercel/next.js", "vercel/swr", "shadcn-ui/ui", "supabase/supabase", "calcom/cal.com", "dubinc/dub", "formbricks/formbricks", "documenso/documenso", "triggerdotdev/trigger.dev", "resend/react-email", "unkeyed/unkey", "mfts/papermark", "leerob/leerob.io"]
failed = False


def check(name, good, detail=""):
    global failed
    failed |= not good
    print(("PASS " if good else "FAIL ") + name + (f" ({detail})" if detail else ""), flush=True)


github, found = GitHub(os.environ["LIVE_GITHUB_TOKEN"]), None
for repo in CANDIDATES:
    try:
        records = github.http.call("GET", f"/repos/{repo}/deployments", params={"environment": "Production", "per_page": 2}).json()
        state = github.http.call("GET", f"/repos/{repo}/deployments/{records[0]['id']}/statuses", params={"per_page": 1}).json() if len(records) == 2 else []
    except ProviderError as error:
        print("INFO", repo, error)
        continue
    print("INFO", repo, len(records), "production records, newest:", state[0]["state"] if state else "none")
    if state and state[0]["state"] in ("success", "inactive"):
        found = repo, records
        break
if not found:
    print("INFO no public repository on the list has two finished production deployments, so the guardian could not be tried on real records")
    sys.exit(0)
repo, records = found
now = _seconds(records[0]["created_at"]) + 600


class NoRecovery:
    """This check must never start a recovery anywhere."""

    def __getattr__(self, _name):
        return lambda *_args, **_kwargs: None


def clock():
    return now


for title, page, words, verdict in (("a healthy page after a real deployment is good", "https://books.toscrape.com/", "Books to Scrape", "GOOD"),
                                    ("a page that lost its text after a real deployment is a problem", "https://books.toscrape.com/", "Text that is not there", "PROBLEM")):
    db = Database(tempfile.mkdtemp() + "/t.db")
    notifier = Notifier(db, clock, None)
    monitor = Monitor(db, Doctor(Fetcher(), lambda _s: None), VisualStore(db, None, clock), notifier, clock)
    monitor.recovery = NoRecovery()
    guardian = DeploymentGuardian(db, Vercel(""), monitor, notifier, clock, github)
    site = db.insert("INSERT INTO sites (url, name, profile) VALUES (?, 'Practice page', ?)", page, '{"expected_text": "%s"}' % words)
    guardian.link(site, repo)
    db.set_setting("token_seen", now)
    guardian.run()
    check("the first look is only the starting point", guardian.results() == [])
    db.set_setting("deploy_seen", {str(site): f"github-{records[1]['id']}"})  # the real deployment before the newest one
    guardian.run()
    result = guardian.results()
    check(title, len(result) == 1 and result[0]["verdict"] == verdict and result[0]["deployment"] == f"github-{records[0]['id']}", str(result))
    guardian.run()
    check("the same deployment is judged once", len(guardian.results()) == 1)
    told = db.all("SELECT * FROM notifications WHERE kind = 'deployment'")
    check("only a problem is reported", len(told) == (verdict == "PROBLEM"), told[0]["title"] if told else "nothing")
print("INFO real records of", repo, "from", records[1]["created_at"], "and", records[0]["created_at"])
sys.exit(failed)
