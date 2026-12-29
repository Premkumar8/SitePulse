import socket

import httpx
import pytest

from sitepulse.doctor import Doctor, Profile
from sitepulse.net import Blocked, Fetcher, check_url, resolve_public

from .conftest import APIS, URL, build


def run(world, services, minutes=16):
    world.now += minutes * 60
    services.monitor.tick()


def test_healthy_site(world, services, api, site):
    services.monitor.tick()
    shown = api.get("/v1/sites").json()[0]
    assert (shown["state"], shown["report"]["score"]) == ("HEALTHY", 100)
    assert api.get("/v1/incidents").json() == []


def test_homepage_200_with_backend_500_opens_one_incident(world, services, api, site):
    world.break_backend()
    services.monitor.tick()
    run(world, services)
    incidents = api.get("/v1/incidents").json()
    assert len(incidents) == 1
    assert incidents[0]["title"] == "Restaurant menu unavailable"
    assert incidents[0]["failed_checks"] == 2
    assert incidents[0]["report"]["http_code"] == 200
    assert "password" not in api.get("/v1/incidents").text
    outages = [n for n in api.get("/v1/notifications").json() if n["kind"] == "outage"]
    assert len(outages) == 1


def test_recovery_needs_two_passing_checks(world, services, api, site):
    world.break_backend()
    services.monitor.tick()
    world.fix()
    run(world, services)
    incident = api.get("/v1/incidents").json()[0]
    assert incident["status"] == "RESOLVED"
    assert [e["text"] for e in incident["timeline"]][-2:] == [
        "Checks pass again. Verifying.", "Recovery verified by a second passing check"]


def test_not_due_sites_are_not_checked_again(world, services, api, site):
    services.monitor.tick()
    services.monitor.tick()
    assert services.db.one("SELECT COUNT(*) n FROM checks")["n"] == 1


def test_restart_keeps_incidents_and_schedule(world, services, api, site, tmp_path):
    world.break_backend()
    services.monitor.tick()
    services.db.close()
    again = build(world, tmp_path)
    again.monitor.tick()
    assert again.db.one("SELECT COUNT(*) n FROM checks")["n"] == 1
    assert again.db.one("SELECT COUNT(*) n FROM incidents")["n"] == 1


def test_maintenance_suppresses_incidents_and_uptime(world, services, api, site):
    api.put("/v1/sites", json={"url": URL, "name": "Restaurant", "profile": {"apis": APIS}, "maintenance_until": world.now + 3600})
    world.break_backend()
    services.monitor.tick()
    assert api.get("/v1/sites").json()[0]["state"] == "MAINTENANCE"
    assert api.get("/v1/incidents").json() == []
    assert services.db.one("SELECT COUNT(*) n FROM checks")["n"] == 0


def test_uptime_is_empty_until_there_is_enough_data(world, services, api, site):
    services.monitor.tick()
    assert api.get("/v1/sites").json()[0]["uptime"]["7"] is None
    for _ in range(4):
        run(world, services)
    assert api.get("/v1/sites").json()[0]["uptime"]["7"] == 100


def test_old_data_is_deleted(world, services, api, site):
    services.monitor.tick()
    run(world, services, minutes=91 * 24 * 60)
    assert services.db.one("SELECT COUNT(*) n FROM checks")["n"] == 1


@pytest.mark.parametrize("url", ["http://a.example/", "https://user:pw@a.example/", "https://a.example:8443/", "file:///etc/passwd"])
def test_unsafe_addresses_are_refused(url, api):
    with pytest.raises(Blocked):
        check_url(url)
    assert api.put("/v1/sites", json={"url": url, "name": "x"}).status_code == 422


@pytest.mark.parametrize("address", ["127.0.0.1", "10.0.0.5", "169.254.169.254", "192.168.1.1", "::1"])
def test_names_pointing_to_private_addresses_are_blocked(monkeypatch, address):
    monkeypatch.setattr(socket, "getaddrinfo", lambda *a, **k: [(0, 0, 0, "", ("93.184.216.34", 443)), (0, 0, 0, "", (address, 443))])
    with pytest.raises(Blocked):
        resolve_public("innocent.example")


def test_redirect_to_a_private_address_is_blocked():
    def resolver(host):
        if host != "a.example":
            raise Blocked(host)

    fetcher = Fetcher(httpx.MockTransport(lambda r: httpx.Response(302, headers={"location": "https://metadata.internal/"})), resolver)
    assert fetcher.get("https://a.example/").failure == "BLOCKED"


@pytest.mark.parametrize("error, cause", [
    (httpx.ConnectTimeout("x"), "TIMEOUT"), (httpx.ConnectError("[SSL: CERTIFICATE_VERIFY_FAILED]"), "TLS"),
    (httpx.ConnectError("refused"), "CONNECTION"), (socket.gaierror(), "DNS")])
def test_connection_failures_are_told_apart(error, cause):
    def fail(_request):
        raise error

    report = Doctor(Fetcher(httpx.MockTransport(fail), lambda h: None), lambda s: None).diagnose("https://a.example/", Profile())
    assert (report.state, report.findings[0].cause, report.score, report.attempts) == ("DOWN", cause, 0, 2)


def test_one_broken_site_does_not_stop_the_others(world, services, api, site):
    services.db.execute("INSERT INTO sites (url, name, profile) VALUES ('https://b.example/', 'Broken', 'not json')")
    services.monitor.tick()
    assert services.db.one("SELECT state FROM sites WHERE name = 'Restaurant'")["state"] == "HEALTHY"


def test_a_busy_name_service_is_asked_again(monkeypatch):
    from sitepulse import net
    answers = [OSError(16, "Device or resource busy"), [(2, 1, 6, "", ("1.1.1.1", 443))]]

    def lookup(*_args, **_kwargs):
        answer = answers.pop(0)
        if isinstance(answer, Exception):
            raise answer
        return answer
    monkeypatch.setattr(net.socket, "getaddrinfo", lookup)
    monkeypatch.setattr(net.time, "sleep", lambda _s: None)
    assert net.resolve_public("example.com") == ["1.1.1.1"]
