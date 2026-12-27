import pytest

from .conftest import POLICY, build
from .test_monitoring import run


@pytest.fixture
def paused(world, services, api, site):
    """Automatic recovery is on, and one failed check has been recorded."""
    assert api.put(f"/v1/sites/{site['id']}/recovery", json=POLICY).status_code == 200
    world.break_backend()
    services.monitor.tick()
    return site


def latest(api):
    rows = api.get("/v1/recoveries").json()
    return rows[0] if rows else None


def finish_run(world, conclusion="success"):
    world.runs[-1].update(status="completed", conclusion=conclusion)


def test_full_recovery(world, services, api, paused):
    assert world.dispatches == 0  # a single failed check is not enough
    run(world, services)
    assert (world.dispatches, latest(api)["status"]) == (1, "RUNNING")
    run(world, services, 1)
    finish_run(world)
    world.fix()
    run(world, services, 1)
    run(world, services, 1)
    recovery = latest(api)
    assert recovery["status"] == "SUCCEEDED"
    assert "visual inspection pass" in recovery["detail"]
    assert api.get("/v1/incidents").json()[0]["status"] == "RESOLVED"
    assert "Restaurant recovered" in [n["title"] for n in api.get("/v1/notifications").json()]


def test_workflow_is_started_only_once(world, services, api, paused):
    for _ in range(6):
        run(world, services)
    assert world.dispatches == 1


def test_restart_in_the_middle_does_not_start_twice(world, services, api, paused, tmp_path):
    run(world, services)
    services.db.close()
    again = build(world, tmp_path)
    run(world, again, 1)
    finish_run(world)
    world.fix()
    run(world, again, 1)
    run(world, again, 1)
    assert world.dispatches == 1
    assert again.db.one("SELECT status FROM recoveries")["status"] == "SUCCEEDED"


def test_running_scheduled_watchdog_is_followed_not_duplicated(world, services, api, paused):
    world.add_run("in_progress", None, event="schedule")
    run(world, services)
    assert world.dispatches == 0
    assert latest(api)["run_id"] == 1


def test_failed_workflow_is_reported(world, services, api, paused):
    run(world, services)
    run(world, services, 1)
    finish_run(world, "failure")
    run(world, services, 1)
    assert latest(api)["status"] == "FAILED"
    assert any(n["severity"] == "CRITICAL" and "could not be recovered" in n["title"] for n in api.get("/v1/notifications").json())


def test_success_is_not_claimed_while_the_site_still_fails(world, services, api, paused):
    run(world, services)
    run(world, services, 1)
    finish_run(world)
    for _ in range(3):
        run(world, services, 1)
    assert latest(api)["status"] == "VERIFYING"
    run(world, services, 20)
    assert latest(api)["status"] == "FAILED"


def test_success_is_not_claimed_while_the_page_looks_broken(world, services, api, paused):
    run(world, services)
    run(world, services, 1)
    finish_run(world)
    world.fix()
    world.inspection = "FAIL"
    run(world, services, 1)
    run(world, services, 1)
    assert latest(api)["status"] == "VERIFYING"


@pytest.mark.parametrize("change", [
    {"status": "ACTIVE_HEALTHY"}, {"status": "RESTORING"}])
def test_database_that_is_not_paused_is_left_alone(world, services, api, paused, change):
    world.database.update(change)
    run(world, services)
    assert (world.dispatches, latest(api)) == (0, None)


@pytest.mark.parametrize("change, code", [({"name": "other"}, 200), ({"ref": "zzz"}, 200), ({}, 401), ({}, 503)])
def test_unconfirmed_pause_always_asks_a_person(world, services, api, paused, change, code):
    world.database.update(change)
    world.supabase_code = code
    run(world, services)
    assert (world.dispatches, latest(api)["status"]) == (0, "PENDING_APPROVAL")


def test_partial_failure_does_not_trigger_recovery(world, services, api, paused):
    world.pages["/api/settings"] = (200, '{"open": true}')
    run(world, services)
    assert latest(api) is None


def test_level_1_waits_for_approval(world, services, api, paused):
    api.put(f"/v1/sites/{paused['id']}/recovery", json=POLICY | {"level": 1})
    run(world, services)
    recovery = latest(api)
    assert (recovery["status"], world.dispatches) == ("PENDING_APPROVAL", 0)
    assert api.post(f"/v1/recoveries/{recovery['id']}/approve").status_code == 204
    assert api.post(f"/v1/recoveries/{recovery['id']}/approve").status_code == 409
    run(world, services, 1)
    assert world.dispatches == 1


def test_rejected_request_never_runs(world, services, api, paused):
    api.put(f"/v1/sites/{paused['id']}/recovery", json=POLICY | {"level": 1})
    run(world, services)
    api.post(f"/v1/recoveries/{latest(api)['id']}/reject")
    for _ in range(3):
        run(world, services)
    assert (world.dispatches, latest(api)["status"]) == (0, "REJECTED")


def test_unanswered_request_expires_when_the_site_recovers(world, services, api, paused):
    api.put(f"/v1/sites/{paused['id']}/recovery", json=POLICY | {"level": 1})
    run(world, services)
    world.fix()
    run(world, services)
    assert latest(api)["status"] == "EXPIRED"


def test_emergency_stop_blocks_starts_and_approvals(world, services, api, paused):
    api.put(f"/v1/sites/{paused['id']}/recovery", json=POLICY | {"level": 1})
    run(world, services)
    api.put("/v1/emergency-stop", json={"on": True})
    assert api.post(f"/v1/recoveries/{latest(api)['id']}/approve").status_code == 409
    run(world, services)
    assert world.dispatches == 0


def test_cooldown_and_daily_limit(world, services, api, paused):
    def outage():
        world.break_backend()
        run(world, services)
        run(world, services)

    def recover():
        finish_run(world)
        world.fix()
        for _ in range(3):
            run(world, services)

    run(world, services)
    recover()
    outage()
    assert world.dispatches == 1  # cooling down
    run(world, services, 6 * 60)
    assert world.dispatches == 2
    recover()
    run(world, services, 6 * 60)
    outage()
    assert world.dispatches == 2  # two attempts in one day
    run(world, services, 13 * 60)
    assert world.dispatches == 3


def test_new_sites_have_recovery_off(world, services, api, site):
    world.break_backend()
    for _ in range(3):
        run(world, services)
    assert latest(api) is None


def test_every_step_is_audited(world, services, api, paused):
    run(world, services)
    actions = [a["action"] for a in api.get("/v1/audit").json()]
    assert {"recovery.settings", "recovery.starting", "recovery.started"} <= set(actions)


def test_one_scheduled_run_follows_a_whole_recovery(world, services, api, paused):
    def sleep(_seconds):
        world.now += 20
        if world.runs and world.runs[-1]["status"] != "completed" and world.now - started > 60:
            finish_run(world)
            world.fix()

    world.now += 16 * 60
    started = world.now
    assert services.monitor.run_once(sleep=sleep)
    assert latest(api)["status"] == "SUCCEEDED"
    assert world.now - started < 200
