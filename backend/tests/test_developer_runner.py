import json

import httpx
import pytest

from sitepulse import developer_runner as runner
from sitepulse.ai import AiRouter
from sitepulse.db import Database
from sitepulse.developer import DeveloperAgent, Refused
from sitepulse.providers import GitHub

from .conftest import client_for
from .test_cloud import Repo

RUN = {"path": runner.WORKFLOW, "conclusion": "success", "head_repository": {"full_name": "me/site"}}


@pytest.fixture
def world_of(tmp_path):
    repo, run, answers = Repo(), dict(RUN), []

    def github(request):
        if "/actions/runs/" in request.url.path:
            return httpx.Response(200, json=run)
        return repo.github(request)

    def ai(request):
        if answers:
            repo.asked.append(json.loads(request.content))
            return httpx.Response(200, json={"choices": [{"message": {"content": answers.pop(0)}}]})
        return repo.ai(request)
    db, hub = Database(":memory:"), GitHub("t", client_for(github))
    agent = DeveloperAgent(db, hub, AiRouter("openai", "http://ai", "", "m", client_for(ai), json_mode=True), ["me/site"], lambda: 1000.0, attempts=3)
    return type("W", (), {"repo": repo, "run": run, "answers": answers, "db": db, "hub": hub, "agent": agent, "out": tmp_path})


ORDER = {"action": "suggest", "request": "Fix the typo in the title", "paths": ["index.html"]}


def suggested(w):
    text = runner.suggest(w.agent, "me/site", "main", ORDER, w.out)
    return text, json.loads((w.out / "task.json").read_text())


def opened(w, **order):
    task = json.loads((w.out / "task.json").read_text())
    return runner.open_draft(w.agent, w.hub, w.db, "me/site", {"run": "5", "fingerprint": runner.fingerprint(task)} | order, w.out / "task.json")


def test_a_suggestion_changes_nothing_and_shows_the_whole_difference(world_of):
    text, task = suggested(world_of)
    assert "+" in text and runner.fingerprint(task) in text and world_of.repo.written == []
    assert "Hello" in (world_of.out / "changed" / "index.html").read_text()


def test_a_refused_answer_is_asked_again_with_the_reason(world_of):
    world_of.answers.extend(['no json', json.dumps({"summary": "s", "edits": [{"path": "index.html", "old": "missing", "new": "x"}]})])
    suggested(world_of)
    assert len(world_of.repo.asked) == 3
    assert "does not match the file exactly" in json.dumps(world_of.repo.asked[2])


def test_the_draft_needs_the_exact_fingerprint_and_passed_tests(world_of):
    suggested(world_of)
    with pytest.raises(Refused, match="fingerprint"):
        opened(world_of, fingerprint="0" * 20)
    task = json.loads((world_of.out / "task.json").read_text())
    good = runner.fingerprint(task)
    task["edits"][0]["new"] = "Something else"
    (world_of.out / "task.json").write_text(json.dumps(task))
    with pytest.raises(Refused, match="fingerprint"):
        opened(world_of, fingerprint=good)
    suggested(world_of)
    for change in ({"conclusion": "failure"}, {"path": ".github/workflows/other.yml"}, {"head_repository": {"full_name": "stranger/fork"}}):
        world_of.run.update(RUN | change)
        with pytest.raises(Refused):
            opened(world_of)
    assert world_of.repo.written == []
    world_of.run.update(RUN)
    assert "/pull/1" in opened(world_of)
    assert world_of.repo.written[-1][1]["draft"] is True


def test_no_change_and_no_request_are_refused(world_of):
    with pytest.raises(Refused):
        runner.suggest(world_of.agent, "me/site", "main", ORDER | {"request": ""}, world_of.out)
    with pytest.raises(Refused, match="protected"):
        runner.suggest(world_of.agent, "me/site", "main", ORDER | {"paths": [".github/workflows/developer.yml"]}, world_of.out)
    with pytest.raises(Refused, match="changes nothing"):
        DeveloperAgent._apply({"a": "x"}, [{"path": "a", "old": "x", "new": "x"}])
