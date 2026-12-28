import io

import httpx
from fastapi.testclient import TestClient
from PIL import Image

from sitepulse.api import create_app
from sitepulse.inspector import InspectorClient
from sitepulse.visual import compare

from .conftest import client_for, png
from .test_monitoring import run


def test_every_route_needs_a_paired_device(services):
    app = create_app(services, run_scheduler=False)
    client = TestClient(app)
    for route in app.routes:
        if route.path in ("/health", "/v1/pair", "/internal/tick"):
            continue
        # The network sends the browser here. A one-time state protects it, and pictures exist only while a post is sent.
        if route.path.startswith("/social/"):
            continue
        path = route.path.replace("{kind}", "current").replace("{answer}", "approve").replace("{network}", "linkedin").replace("{action}", "withdraw").replace("{post_id}", "1").replace("{task_id}", "1")
        for name in ("site_id", "inspection_id", "recovery_id", "device_id"):
            path = path.replace("{" + name + "}", "1")
        for method in route.methods - {"HEAD"}:
            assert client.request(method, path, json={}).status_code == 401, (method, path)


def test_pairing_code_works_once_and_expires(world, services):
    client = TestClient(create_app(services, run_scheduler=False))
    code = services.new_pairing_code()
    assert client.post("/v1/pair", json={"code": code.lower(), "name": "a"}).status_code == 200
    assert client.post("/v1/pair", json={"code": code, "name": "b"}).status_code == 401
    late = services.new_pairing_code()
    world.now += 601
    assert client.post("/v1/pair", json={"code": late, "name": "c"}).status_code == 401


def test_guessing_codes_is_limited(world, services):
    client = TestClient(create_app(services, run_scheduler=False))
    for _ in range(5):
        assert client.post("/v1/pair", json={"code": "WRONG", "name": "x"}).status_code == 401
    good = services.new_pairing_code()
    assert client.post("/v1/pair", json={"code": good, "name": "x"}).status_code == 429


def test_revoked_device_loses_access(api):
    api.delete(f"/v1/devices/{api.get('/v1/devices').json()[0]['id']}")
    assert api.get("/v1/status").status_code == 401


def test_secrets_never_appear(api, services, site):
    text = api.get("/v1/status").text + api.get("/v1/sites").text + api.get("/v1/audit").text + repr(services.config)
    for secret in ("inspector-secret", "github-secret", "supabase-secret"):
        assert secret not in text


def test_screenshots_baseline_and_comparison(world, services, api, site):
    first = api.post(f"/v1/sites/{site['id']}/inspect", json={"view": "oneplus7"}).json()
    assert (first["state"], first["has_image"], first["has_baseline"]) == ("PASS", True, False)
    assert api.get(f"/v1/inspections/{first['id']}/current.png").content == world.image
    assert api.get(f"/v1/inspections/{first['id']}/diff.png").status_code == 404
    assert api.post(f"/v1/inspections/{first['id']}/approve-baseline").status_code == 204

    original, world.image = world.image, png((20, 20, 400, 900))
    second = api.post(f"/v1/sites/{site['id']}/inspect", json={"view": "oneplus7"}).json()
    assert second["changed"] > 0.5
    assert "differs from the approved screenshot" in second["findings"][0]["detail"]
    assert api.get(f"/v1/inspections/{second['id']}/baseline.png").content == original
    assert Image.open(io.BytesIO(api.get(f"/v1/inspections/{second['id']}/diff.png").content)).size == (412, 915)


def test_broken_page_cannot_become_the_baseline(world, api, site):
    world.inspection = "FAIL"
    row = api.post(f"/v1/sites/{site['id']}/inspect", json={}).json()
    assert api.post(f"/v1/inspections/{row['id']}/approve-baseline").status_code == 409


def test_identical_pages_have_no_difference():
    assert compare(png(), png())[0] == 0


def test_only_the_newest_screenshots_are_kept(services, api, site):
    for _ in range(12):
        api.post(f"/v1/sites/{site['id']}/inspect", json={})
    assert len(api.get(f"/v1/sites/{site['id']}/inspections").json()) == 8
    assert services.db.one("SELECT COUNT(*) n FROM files")["n"] == 8
    api.delete(f"/v1/sites/{site['id']}")
    assert services.db.one("SELECT COUNT(*) n FROM files")["n"] == 0


def test_page_that_looks_broken_raises_a_notification(world, services, api, site):
    world.inspection = "FAIL"
    services.monitor.tick()
    run(world, services, 6 * 60)
    visual = [n for n in api.get("/v1/notifications").json() if n["kind"] == "visual"]
    assert [n["body"] for n in visual][:1] == ["Blank white screen"]


def test_unreachable_inspector_is_incomplete_not_broken():
    def fail(_request):
        raise httpx.ConnectError("refused")

    result = InspectorClient("https://i.example", "t", client_for(fail)).inspect("https://a.example/", "oneplus7", [])
    assert result["state"] == "INCOMPLETE"


def test_push_respects_quiet_hours_except_for_critical(world, services, api):
    api.put("/v1/push-token", json={"token": "phone-push-token"})
    world.now = 1_800_000_000 // 86400 * 86400 + 23 * 3600
    api.put("/v1/quiet-hours", json={"from": 22, "to": 7})
    services.notifier.add("a", "HIGH", "Later", "")
    services.notifier.add("b", "CRITICAL", "Now", "")
    services.notifier.deliver()
    assert [t for _, t in world.pushed] == ["Now"]
    world.now += 9 * 3600
    services.notifier.deliver()
    assert [t for _, t in world.pushed] == ["Now", "Later"]


def test_repeated_message_is_queued_once(world, services):
    assert services.notifier.add("a", "HIGH", "Same", "")
    assert not services.notifier.add("a", "HIGH", "Same", "")
    world.now += 7 * 3600
    assert services.notifier.add("a", "HIGH", "Same", "")


def test_health_reports_a_stopped_scheduler(world, services):
    services.monitor.tick()
    client = TestClient(create_app(services))  # not entered, so the scheduler thread does not run
    assert client.get("/health").status_code == 200
    world.now += 3601
    assert client.get("/health").status_code == 503


def test_firebase_request_is_signed(tmp_path):
    import base64
    import json

    from cryptography.hazmat.primitives import hashes, serialization
    from cryptography.hazmat.primitives.asymmetric import padding, rsa

    from sitepulse.notify import FirebasePush

    key = rsa.generate_private_key(65537, 2048)
    pem = key.private_bytes(serialization.Encoding.PEM, serialization.PrivateFormat.PKCS8, serialization.NoEncryption()).decode()
    file = tmp_path / "fcm.json"
    file.write_text(json.dumps({"client_email": "a@b", "token_uri": "https://oauth.example/token", "private_key": pem, "project_id": "p1"}))
    seen = []

    def handler(request):
        if request.url.host == "oauth.example":
            assertion = httpx.QueryParams(request.content.decode())["assertion"]
            signed, signature = assertion.rsplit(".", 1)
            key.public_key().verify(base64.urlsafe_b64decode(signature + "=="), signed.encode(), padding.PKCS1v15(), hashes.SHA256())
            return httpx.Response(200, json={"access_token": "at", "expires_in": 3600})
        assert request.headers["authorization"] == "Bearer at"
        seen.append(json.loads(request.content)["message"])
        return httpx.Response(200, json={})

    push = FirebasePush(str(file), client_for(handler))
    assert push("phone", {"id": 7, "title": "T", "body": "B", "kind": "outage", "link": "sitepulse://incidents/1", "severity": "CRITICAL"})
    assert seen[0]["token"] == "phone" and seen[0]["android"]["priority"] == "high"


def test_pairing_key_pairs_phones_but_a_short_key_is_ignored(world, tmp_path):
    from .conftest import build
    client = TestClient(create_app(build(world, tmp_path, pairing_key="a-long-pairing-key"), run_scheduler=False))
    assert client.post("/v1/pair", json={"code": " a-long-pairing-key ", "name": "a"}).status_code == 200
    assert client.post("/v1/pair", json={"code": "a-long-pairing-kez", "name": "a"}).status_code == 401
    client = TestClient(create_app(build(world, tmp_path, pairing_key="short"), run_scheduler=False))
    assert client.post("/v1/pair", json={"code": "short", "name": "a"}).status_code == 401
    assert client.post("/v1/pair", json={"code": "", "name": "a"}).status_code == 401


def test_scheduled_run_needs_the_secret_when_one_is_set(world, tmp_path):
    from .conftest import build
    client = TestClient(create_app(build(world, tmp_path, cron_secret="cron-secret"), run_scheduler=False))
    assert client.get("/internal/tick").status_code == 401
    assert client.get("/internal/tick", headers={"Authorization": "Bearer cron-secret"}).json() == {"ran": True}


def test_scheduled_runs_do_not_overlap(world, services):
    assert services.db.claim("tick", world.now, 290)
    assert services.monitor.run_once() is False
    world.now += 291  # a run that was cut off must not block the next ones
    assert services.monitor.run_once() is True
    assert services.monitor.run_once() is True


def test_push_message_wakes_the_phone_without_the_text(tmp_path):
    from sitepulse.notify import FirebasePush
    seen = []
    push = FirebasePush('{"project_id": "p1"}', client_for(lambda r: seen.append(r) or httpx.Response(200, json={})))
    push._token, push._expires = "at", 9e12
    for severity, kind, priority in (("CRITICAL", "outage", "high"), ("INFO", "resolved", "high"), ("WARNING", "visual", "normal")):
        assert push("phone", {"id": 7, "title": "Secret client", "body": "B", "kind": kind, "link": "", "severity": severity})
        assert b"Secret client" not in seen[-1].content
        assert f'"priority":"{priority}"'.encode() in seen[-1].content.replace(b": ", b":")


def test_push_settings_are_sent_only_when_complete_and_only_to_paired_phones(world, services, api):
    assert api.get("/v1/push-config").status_code == 404
    services.push_project = "p1"
    object.__setattr__(services.config, "fcm_app_id", "1:2:android:3")
    object.__setattr__(services.config, "fcm_api_key", "public")
    assert api.get("/v1/push-config").status_code == 404
    object.__setattr__(services.config, "fcm_sender_id", "2")
    assert api.get("/v1/push-config").json() == {"project_id": "p1", "app_id": "1:2:android:3", "api_key": "public", "sender_id": "2"}
    assert api.get("/v1/push-config", headers={"Authorization": "Bearer wrong"}).status_code == 401
