import base64
import io
import json
import os

import httpx
import pytest
from fastapi.testclient import TestClient
from PIL import Image, ImageDraw

from sitepulse.api import Services, create_app
from sitepulse.config import Config
from sitepulse.inspector import InspectorClient
from sitepulse.net import Fetcher
from sitepulse.providers import GitHub, Supabase

URL = "https://restaurant.example/"
APIS = [
    {"path": "/api/items", "label": "Menu items", "failure_summary": "Restaurant menu unavailable", "required_fields": ["name"], "weight": 40},
    {"path": "/api/settings", "label": "Settings", "is_list": False, "weight": 20},
]
POLICY = {"level": 2, "repo": "owner/AM", "workflow": "ams-watch.yml", "supabase_ref": "abc123", "supabase_name": "ams"}


def png(box=(20, 20, 300, 200)) -> bytes:
    image = Image.new("RGB", (412, 915), "white")
    ImageDraw.Draw(image).rectangle(box, fill=(180, 40, 40))
    out = io.BytesIO()
    image.save(out, "PNG")
    return out.getvalue()


class World:
    """The simulated internet: a website, its inspector, Supabase and GitHub."""

    def __init__(self):
        self.now = 1_800_000_000.0
        self.pages = {}
        self.fix()
        self.inspection = "PASS"
        self.image = png()
        self.database = {"ref": "abc123", "name": "ams", "status": "INACTIVE"}
        self.supabase_code = 200
        self.runs, self.dispatches = [], 0
        self.pushed = []

    def fix(self):
        self.pages = {"/": (200, "Amutha Surabi"), "/api/items": (200, '[{"name": "Idli"}]'), "/api/settings": (200, '{"open": true}')}

    def break_backend(self):
        self.pages["/api/items"] = self.pages["/api/settings"] = (500, "db password authentication failed")

    def site(self, request):
        code, body = self.pages.get(request.url.path, (404, ""))
        return httpx.Response(code, text=body)

    def inspector(self, request):
        assert request.headers["authorization"] == "Bearer inspector-secret"
        critical = [{"component": "Visual", "severity": "critical", "detail": "Blank white screen"}]
        return httpx.Response(200, json={
            "state": self.inspection, "findings": critical if self.inspection == "FAIL" else [], "screenshot_sha256": "ab" * 32,
            "screenshot_base64": base64.b64encode(self.image).decode()})

    def supabase(self, request):
        assert request.method == "GET", "the backend must never change the database project"
        return httpx.Response(self.supabase_code, json=self.database)

    def github(self, request):
        if request.method == "POST":
            assert request.url.path == "/repos/owner/AM/actions/workflows/ams-watch.yml/dispatches"
            assert json.loads(request.content) == {"ref": "main"}
            self.dispatches += 1
            self.add_run("queued", None)
            return httpx.Response(204)
        if "/actions/runs/" in request.url.path:
            wanted = int(request.url.path.rsplit("/", 1)[1])
            return httpx.Response(200, json=next(r for r in self.runs if r["id"] == wanted))
        return httpx.Response(200, json={"workflow_runs": self.runs})

    def add_run(self, status, conclusion, event="workflow_dispatch"):
        from datetime import datetime, timezone
        created = datetime.fromtimestamp(self.now, timezone.utc).strftime("%Y-%m-%dT%H:%M:%SZ")
        self.runs.append({"id": len(self.runs) + 1, "status": status, "conclusion": conclusion, "event": event, "created_at": created})


def client_for(handler):
    return httpx.Client(transport=httpx.MockTransport(handler))


@pytest.fixture
def world():
    return World()


def build(world, tmp_path, **options):
    config = Config(**({"database": os.environ.get("TEST_POSTGRES") or str(tmp_path / "test.db"), "pairing_key": "", "cron_secret": ""} | options))
    return Services(
        config, clock=lambda: world.now, sleep=lambda _s: None,
        fetcher=Fetcher(httpx.MockTransport(world.site), resolver=lambda host: ["1.1.1.1"]),
        inspector=InspectorClient("https://inspector.example/mcp", "inspector-secret", client_for(world.inspector)),
        github=GitHub("github-secret", client_for(world.github)), supabase=Supabase("supabase-secret", client_for(world.supabase)),
        push=lambda token, n: world.pushed.append((token, n["title"])) or True)


@pytest.fixture(autouse=True)
def empty_postgres():
    if url := os.environ.get("TEST_POSTGRES"):
        import psycopg
        with psycopg.connect(url, autocommit=True) as conn:
            conn.execute("DROP SCHEMA IF EXISTS sitepulse CASCADE")


@pytest.fixture
def services(world, tmp_path):
    return build(world, tmp_path)


@pytest.fixture
def api(services):
    client = TestClient(create_app(services, run_scheduler=False))
    token = client.post("/v1/pair", json={"code": services.new_pairing_code(), "name": "OnePlus 7"}).json()["token"]
    client.headers["Authorization"] = f"Bearer {token}"
    return client


@pytest.fixture
def site(api):
    body = {"url": URL, "name": "Restaurant", "profile": {"expected_text": "Amutha", "apis": APIS}}
    return api.put("/v1/sites", json=body).json()
