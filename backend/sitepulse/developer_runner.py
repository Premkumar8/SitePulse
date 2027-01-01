"""The AI developer on a GitHub machine, with an open model and without any key. See docs/AI_DEVELOPER.md.

    python -m sitepulse.developer_runner suggest REQUEST.json OUT    reads and suggests, changes nothing
    python -m sitepulse.developer_runner open REQUEST.json OUT       opens the draft of one exact suggestion

It uses the same agent and the same limits as the backend. The repository is always the one that runs the workflow.
"""

import difflib
import hashlib
import hmac
import json
import os
import sys
import time
from pathlib import Path

from .ai import AiRouter, AiUnavailable
from .db import Database
from .developer import DeveloperAgent, Refused
from .providers import GitHub, ProviderError

WORKFLOW = ".github/workflows/developer.yml"
MAX_TOTAL = 40_000


def fingerprint(task: dict) -> str:
    """Stands for exactly this suggestion. The owner approves it, so nothing can be swapped afterwards."""
    parts = [task[k] for k in ("repo", "base", "head", "request", "summary", "edits")]
    return hashlib.sha256(json.dumps(parts, ensure_ascii=False, sort_keys=True).encode()).hexdigest()[:20]


def suggest(agent: DeveloperAgent, repo: str, base: str, order: dict, out: Path) -> str:
    request, paths = str(order.get("request", "")).strip(), [str(p).strip() for p in order.get("paths", []) if str(p).strip()]
    if not 5 <= len(request) <= 2000:
        raise Refused("Describe the change in 5 to 2,000 characters")
    if sum(len(agent._file(repo, p, base)) for p in dict.fromkeys(paths)) > MAX_TOTAL:
        raise Refused(f"The chosen files are too long together. The free model reads up to {MAX_TOTAL} characters")
    task = agent.plan(repo, request, paths, base)
    before = {p: agent._file(repo, p, task["head"]) for p in dict.fromkeys(paths)}
    after = agent._apply(before, task["edits"])
    for path, text in after.items():  # for the test job, which has no secrets and no write access
        target = out / "changed" / path
        target.parent.mkdir(parents=True, exist_ok=True)
        target.write_text(text, encoding="utf-8", newline="")
    (out / "task.json").write_text(json.dumps(task), encoding="utf-8")
    diff = "\n".join(line for p in after for line in difflib.unified_diff(before[p].splitlines(), after[p].splitlines(), "a/" + p, "b/" + p, lineterm=""))
    return (f"# Suggestion\n\nRequest: {request}\n\nSummary: {task['summary']}\n\nRisk: {task['risk'] or 'not stated'}\n\n"
            f"Nothing was changed. To open a draft, run this workflow again with\n\n- action: `open`\n- run: `{os.environ.get('GITHUB_RUN_ID', '')}`\n- fingerprint: `{fingerprint(task)}`\n\n"
            "````diff\n" + diff.replace("````", "'```") + "\n````\n")


def open_draft(agent: DeveloperAgent, github: GitHub, db: Database, repo: str, order: dict, suggestion: Path) -> str:
    run = github.http.call("GET", f"/repos/{repo}/actions/runs/{int(order['run'])}").json()
    if run["path"].split("@")[0] != WORKFLOW or run["head_repository"]["full_name"] != repo:
        raise Refused("This run does not belong to the AI developer")
    if run["conclusion"] != "success":
        raise Refused("The tests of this suggestion did not pass, so no draft is opened")
    task = json.loads(suggestion.read_text(encoding="utf-8"))
    if not hmac.compare_digest(fingerprint(task), str(order.get("fingerprint", ""))):
        raise Refused("The fingerprint does not belong to this suggestion. Look at it again")
    task = task | {"status": "WAITING"}
    db.set_setting("dev_tasks", [task])
    try:
        return f"# Draft opened\n\n{agent.approve(task['id'])['pull_request']}\n\nIt was tested, but not merged and not deployed. A person decides.\n"
    except ProviderError as error:
        branch = agent.tasks()[0].get("branch")
        if not branch:
            raise
        return (f"# The branch is ready, the pull request is not\n\n{error}. GitHub blocks this until \"Allow GitHub Actions to create and approve pull requests\" is on "
                f"under Settings > Actions > General. Open it by hand here:\n\nhttps://github.com/{repo}/compare/{task['base']}...{branch}?expand=1\n")


def main(argv: list[str]) -> int:
    action, order, out = argv[0], json.loads(Path(argv[1]).read_text(encoding="utf-8")), Path(argv[2])
    out.mkdir(parents=True, exist_ok=True)
    repo, db = os.environ["GITHUB_REPOSITORY"], Database(str(out / "work.db"))
    github = GitHub(os.environ["GITHUB_TOKEN"])
    ai = AiRouter("openai", os.environ.get("AI_BASE_URL", ""), "", os.environ.get("AI_MODEL", ""), long_timeout=1200, json_mode=True)
    agent = DeveloperAgent(db, github, ai, [repo], time.time, attempts=3)
    try:
        text = suggest(agent, repo, os.environ["GITHUB_REF_NAME"], order, out) if action == "suggest" else open_draft(agent, github, db, repo, order, out / "task.json")
        code = 0
    except (Refused, AiUnavailable, ProviderError) as error:
        text, code = f"# Nothing was done\n\n{error}\n", 1
    except (KeyError, ValueError, TypeError):
        text, code = "# Nothing was done\n\nThe request or an answer could not be read.\n", 1
    finally:
        db.close()
        for leftover in out.glob("work.db*"):
            leftover.unlink()
    (out / "report.md").write_text(text, encoding="utf-8")
    print(text)
    return code


if __name__ == "__main__":
    sys.exit(main(sys.argv[1:]))
