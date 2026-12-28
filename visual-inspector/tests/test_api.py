import io

import pytest
from fastapi.testclient import TestClient
from PIL import Image, ImageDraw

from inspector import api
from inspector.capture import CaptureResult, is_public_host, redact_url

TOKEN = "test-token-123"
AUTH = {"Authorization": f"Bearer {TOKEN}"}


def png(colour=(255, 255, 255), with_content=False) -> bytes:
    img = Image.new("RGB", (412, 915), colour)
    if with_content:
        ImageDraw.Draw(img).rectangle([20, 20, 300, 200], fill=(180, 40, 40))
    buf = io.BytesIO()
    img.save(buf, format="PNG")
    return buf.getvalue()


def result(**overrides) -> CaptureResult:
    data = dict(
        final_url="https://restaurant.example/",
        http_status=200,
        page_text="Amutha Surabi Menu Tiffin",
        png=png(with_content=True),
    )
    data.update(overrides)
    return CaptureResult(**data)


@pytest.fixture
def client(monkeypatch):
    monkeypatch.setenv("INSPECTOR_TOKEN", TOKEN)
    monkeypatch.setenv("INSPECTOR_ALLOWED_HOSTS", "restaurant.example")
    return TestClient(api.app)


def fake_capture(returns: CaptureResult):
    async def _capture(url, viewport, timeout_ms=30_000, min_cards=0):
        return returns
    return _capture


def body(**overrides):
    data = {"url": "https://restaurant.example/", "profile": "oneplus7", "required_text": ["Tiffin"]}
    data.update(overrides)
    return data


def test_health_is_open(client):
    assert client.get("/health").json() == {"status": "ok"}


def test_inspect_requires_token(client):
    assert client.post("/inspect", json=body()).status_code == 401


def test_inspect_rejects_wrong_token(client):
    r = client.post("/inspect", json=body(), headers={"Authorization": "Bearer nope"})
    assert r.status_code == 401


def test_missing_token_configuration_refuses_everything(monkeypatch):
    monkeypatch.delenv("INSPECTOR_TOKEN", raising=False)
    client = TestClient(api.app)
    assert client.post("/inspect", json=body(), headers=AUTH).status_code == 503


def test_non_allowlisted_host_is_forbidden(client):
    r = client.post("/inspect", json=body(url="https://other.example/"), headers=AUTH)
    assert r.status_code == 403


def test_plain_http_is_rejected(client):
    r = client.post("/inspect", json=body(url="http://restaurant.example/"), headers=AUTH)
    assert r.status_code == 422


def test_localhost_is_never_allowed(monkeypatch, client):
    monkeypatch.setenv("INSPECTOR_ALLOWED_HOSTS", "localhost")
    r = client.post("/inspect", json=body(url="https://localhost/"), headers=AUTH)
    assert r.status_code == 403


def test_unknown_profile_is_bad_request(client):
    r = client.post("/inspect", json=body(profile="watch_4"), headers=AUTH)
    assert r.status_code == 400


def test_healthy_page_passes(client, monkeypatch):
    monkeypatch.setattr(api, "capture", fake_capture(result()))
    r = client.post("/inspect", json=body(), headers=AUTH).json()
    assert r["state"] == "PASS"
    assert r["findings"] == []
    assert len(r["screenshot_sha256"]) == 64
    assert r["screenshot_base64"] is None


def test_blank_screen_fails(client, monkeypatch):
    monkeypatch.setattr(api, "capture", fake_capture(result(png=png(), page_text="Tiffin")))
    r = client.post("/inspect", json=body(), headers=AUTH).json()
    assert r["state"] == "FAIL"
    assert any(f["detail"] == "Blank white screen" for f in r["findings"])


def test_missing_required_content_fails(client, monkeypatch):
    monkeypatch.setattr(api, "capture", fake_capture(result(page_text="Amutha Surabi only")))
    r = client.post("/inspect", json=body(), headers=AUTH).json()
    assert r["state"] == "FAIL"
    assert any(f["component"] == "Content" for f in r["findings"])


def test_homepage_http_error_fails(client, monkeypatch):
    monkeypatch.setattr(api, "capture", fake_capture(result(http_status=500)))
    r = client.post("/inspect", json=body(), headers=AUTH).json()
    assert r["state"] == "FAIL"


def test_console_errors_are_warnings_not_failures(client, monkeypatch):
    monkeypatch.setattr(api, "capture", fake_capture(result(console_errors=["TypeError: x"])))
    r = client.post("/inspect", json=body(), headers=AUTH).json()
    assert r["state"] == "PASS"
    assert r["findings"][0]["severity"] == "warning"


def test_capture_failure_is_incomplete_not_down(client, monkeypatch):
    async def broken(url, viewport, timeout_ms=30_000, min_cards=0):
        raise RuntimeError("browser crashed")
    monkeypatch.setattr(api, "capture", broken)
    r = client.post("/inspect", json=body(), headers=AUTH).json()
    assert r["state"] == "INCOMPLETE"


def test_screenshot_returned_only_when_requested(client, monkeypatch):
    monkeypatch.setattr(api, "capture", fake_capture(result()))
    r = client.post("/inspect", json=body(include_screenshot=True), headers=AUTH).json()
    assert r["screenshot_base64"]


def test_private_addresses_are_not_public():
    assert not is_public_host("localhost")
    assert not is_public_host("192.168.1.10")
    assert not is_public_host("10.0.0.5")
    assert not is_public_host("printer.local")
    assert is_public_host("am-one-topaz.vercel.app")


def test_urls_are_redacted_of_query_strings():
    assert redact_url("https://x.example/a?token=secret#frag") == "https://x.example/a"
