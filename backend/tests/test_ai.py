import json

import httpx
import pytest
from fastapi.testclient import TestClient

from sitepulse.ai import AiRouter
from sitepulse.api import create_app

from .conftest import client_for


def router(provider, answer, seen):
    def handler(request):
        seen.append((str(request.url), dict(request.headers), json.loads(request.content)))
        if answer is None:
            return httpx.Response(500)
        body = {"content": [{"type": "text", "text": answer}]} if provider == "anthropic" else {"choices": [{"message": {"content": answer}}]}
        return httpx.Response(200, json=body)
    return AiRouter(provider, "https://ai.example/v1" if provider == "openai" else "https://ai.example", "ai-secret", "m", client_for(handler))


@pytest.mark.parametrize("provider, url", [("openai", "https://ai.example/v1/chat/completions"), ("anthropic", "https://ai.example/v1/messages")])
def test_providers_get_only_the_sentence_and_site_names(provider, url):
    seen = []
    ai = router(provider, 'Sure: {"tool": "check_website", "site": "ELT", "view": null}', seen)
    result = ai.route("is ELT ok? mail me at a@b.com or +39 333 1234567, key sk_live_abcdefghijklmnop123456", ["ELT"])
    assert result == {"tool": "check_website", "site": "ELT", "view": None}
    sent = json.dumps(seen[0][2])
    assert seen[0][0] == url
    for private in ("a@b.com", "1234567", "sk_live"):
        assert private not in sent


def test_invented_tools_and_sites_are_dropped():
    assert router("openai", '{"tool": "delete_database", "site": "x", "view": 3}', []).route("hi", ["ELT"]) == {"tool": None, "site": None, "view": None}


def test_endpoint_is_limited_and_fails_clearly(services, api, world):
    body = {"text": "how is everything", "sites": ["ELT"]}
    assert api.post("/v1/assistant/route", json=body).status_code == 409
    for answer, code in ((None, 502), ("no json", 502), ('{"tool": "help"}', 200)):
        services.ai = router("openai", answer, [])
        assert api.post("/v1/assistant/route", json=body).status_code == code
    services.db.set_setting("ai_usage", {"day": int(world.now // 86400), "count": 100})
    assert api.post("/v1/assistant/route", json=body).status_code == 429
    world.now += 86400
    assert api.post("/v1/assistant/route", json=body).status_code == 200
    assert TestClient(create_app(services, run_scheduler=False)).post("/v1/assistant/route", json=body).status_code == 401
