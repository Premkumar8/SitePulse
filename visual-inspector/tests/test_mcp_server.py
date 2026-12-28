import asyncio
import io

import pytest
from PIL import Image
from starlette.testclient import TestClient

from inspector import mcp_server
from inspector.capture import CaptureResult


def png_blank() -> bytes:
    buf = io.BytesIO()
    Image.new("RGB", (412, 915), (255, 255, 255)).save(buf, format="PNG")
    return buf.getvalue()


@pytest.fixture(autouse=True)
def env(monkeypatch):
    monkeypatch.setenv("INSPECTOR_TOKEN", "mcp-secret")
    monkeypatch.setenv("INSPECTOR_ALLOWED_HOSTS", "restaurant.example")


def test_requests_without_token_are_rejected():
    client = TestClient(mcp_server.build_app())
    assert client.post("/mcp", json={}).status_code == 401


def test_wrong_token_is_rejected():
    client = TestClient(mcp_server.build_app())
    r = client.post("/mcp", json={}, headers={"Authorization": "Bearer wrong"})
    assert r.status_code == 401


def test_missing_server_token_refuses_everything(monkeypatch):
    monkeypatch.delenv("INSPECTOR_TOKEN", raising=False)
    client = TestClient(mcp_server.build_app())
    assert client.post("/mcp", json={}, headers={"Authorization": "Bearer "}).status_code == 401


def test_status_lists_allowlist_names_only():
    out = asyncio.run(mcp_server.inspector_status())
    assert out["allowed_hosts"] == ["restaurant.example"]
    assert "oneplus7" in out["profiles"]


def test_inspect_rejects_non_https():
    out = asyncio.run(mcp_server.inspect_website(url="http://restaurant.example/"))
    assert out["state"] == "INCOMPLETE"


def test_inspect_rejects_non_allowlisted_host():
    out = asyncio.run(mcp_server.inspect_website(url="https://other.example/"))
    assert out["error"] == "Host is not in the monitoring allowlist"


def test_inspect_rejects_private_host_even_if_allowlisted(monkeypatch):
    monkeypatch.setenv("INSPECTOR_ALLOWED_HOSTS", "localhost")
    out = asyncio.run(mcp_server.inspect_website(url="https://localhost/"))
    assert out["state"] == "INCOMPLETE"


def test_inspect_returns_findings_not_page_content(monkeypatch):
    async def fake(url, viewport, timeout_ms=30_000, min_cards=0):
        return CaptureResult(final_url=url, http_status=200, page_text="secret customer name",
                             png=png_blank())
    monkeypatch.setattr(mcp_server, "capture", fake)
    out = asyncio.run(mcp_server.inspect_website(url="https://restaurant.example/", required_text=["Menu"]))
    assert out["state"] == "FAIL"
    assert "secret customer name" not in str(out)
    assert len(out["screenshot_sha256"]) == 64


def test_screenshot_api_needs_the_token_and_the_allowlist(monkeypatch):
    async def fake(url, viewport, timeout_ms=30_000, min_cards=0):
        return CaptureResult(final_url=url, http_status=200, page_text="Menu", png=png_blank())
    monkeypatch.setattr("inspector.api.capture", fake)
    client = TestClient(mcp_server.build_app())
    request = {"url": "https://restaurant.example/", "include_screenshot": True}
    auth = {"Authorization": "Bearer mcp-secret"}
    assert client.post("/api/inspect", json=request).status_code == 401
    assert client.post("/api/inspect", json=request | {"url": "https://other.example/"}, headers=auth).status_code == 403
    for path in ("/api/inspect", "/mcp/api/inspect"):
        assert client.post(path, json=request, headers=auth).json()["screenshot_base64"]
