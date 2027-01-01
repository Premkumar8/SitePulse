"""Persistent scheduler. Due times live in the database, so restarts neither lose nor repeat work."""

import json
import logging
import threading
import time
from concurrent.futures import ThreadPoolExecutor

from .doctor import Doctor, Profile, Report

log = logging.getLogger("sitepulse")
SEVERITY = {"DOWN": "CRITICAL", "DEGRADED": "HIGH", "AUTH_REQUIRED": "WARNING"}
DEFAULT_VIEW = "oneplus7"
PARALLEL_CHECKS = 4
TICK_LEASE = 290  # the longest a serverless run may take


class Monitor:
    def __init__(self, db, doctor: Doctor, visual, notifier, clock=time.time, retention_days: int = 90, early_seconds: float = 0):
        self._db, self._doctor, self.visual, self._notifier, self._clock = db, doctor, visual, notifier, clock
        self._retention = retention_days
        # Scheduled runs come a few minutes early or late, so a site that is almost due counts as due.
        self._early = early_seconds
        self.guardian = None
        self.social = None
        self.recovery = None  # set after construction, because recovery verifies through this monitor
        # One browser inspection at a time: the inspector runs on a very small server.
        self._visual_lock = threading.Lock()

    def tick(self) -> None:
        due = self._db.all("SELECT * FROM sites WHERE next_check_at <= ? ORDER BY next_check_at", self._clock() + self._early)
        with ThreadPoolExecutor(PARALLEL_CHECKS) as pool:
            list(pool.map(lambda site: self._guard("check", self.check, site), due))
        if self.visual.configured:
            for site in self._db.all("SELECT * FROM sites WHERE visual_hours > 0 AND next_visual_at <= ?", self._clock()):
                incident = self.active_incident(site["id"])
                self._guard("inspection", self.inspect, site, DEFAULT_VIEW, "incident" if incident else "schedule")
        if self.guardian:
            self._guard("deployments", self.guardian.run)
        if self.social:
            self._guard("social", self.social.run)
        self._guard("recovery", self.recovery.advance)
        self._guard("notifications", self._notifier.deliver)
        self._guard("cleanup", self._cleanup)
        self._db.set_setting("heartbeat", self._clock())

    @staticmethod
    def _guard(name, function, *args) -> None:
        try:
            function(*args)
        except Exception:  # one failing job must not stop the others
            log.exception("%s failed", name)

    def active_incident(self, site_id: int) -> dict | None:
        return self._db.one("SELECT * FROM incidents WHERE site_id = ? AND status != 'RESOLVED'", site_id)

    def check(self, site: dict) -> Report:
        self._db.execute("UPDATE sites SET next_check_at = ? WHERE id = ?", self._clock() + site["interval_minutes"] * 60, site["id"])
        profile = Profile.model_validate_json(site["profile"])
        report = self._doctor.diagnose(site["url"], profile)
        incident = self._record(site, report)
        if incident and incident["status"] == "RECOVERING":
            report = self._doctor.diagnose(site["url"], profile)
            incident = self._record(site, report)
        if incident and incident["status"] == "OPEN":
            self.recovery.consider(site, incident, report.backend_down(profile))
        return report

    def _record(self, site: dict, report: Report) -> dict | None:
        now, maintenance = self._clock(), site["maintenance_until"] > self._clock()
        with self._db.transaction():
            incident = self.active_incident(site["id"])
            incident = self._update_incident(site, report, incident, now, maintenance)
            state = "MAINTENANCE" if maintenance else "RECOVERING" if incident and incident["status"] == "RECOVERING" else report.state
            self._db.execute("UPDATE sites SET state = ?, report = ? WHERE id = ?", state,
                             json.dumps(report.model_dump() | {"at": now}), site["id"])
            if not maintenance:
                self._db.execute("INSERT INTO checks (site_id, at, state, ok, response_ms, score) VALUES (?, ?, ?, ?, ?, ?)",
                                 site["id"], now, state, int(report.usable), report.response_ms, report.score)
        return incident

    def _update_incident(self, site, report, incident, now, maintenance) -> dict | None:
        def save(status, event, failed=0):
            timeline = json.loads(incident["timeline"]) + ([{"at": now, "text": event}] if event else [])
            self._db.execute(
                "UPDATE incidents SET status = ?, title = ?, failed_checks = failed_checks + ?, timeline = ?, report = ?, resolved_at = ? WHERE id = ?",
                status, report.headline if failed else incident["title"], failed, json.dumps(timeline[-40:]),
                report.model_dump_json(), now if status == "RESOLVED" else None, incident["id"])
            return self._db.one("SELECT * FROM incidents WHERE id = ?", incident["id"])

        if not report.usable:
            if incident:
                changed = incident["status"] == "RECOVERING" or incident["title"] != report.headline
                return save("OPEN", f"Still failing: {report.headline}" if changed else None, failed=1)
            if maintenance:
                return None
            timeline = json.dumps([{"at": now, "text": f"Failure confirmed by {report.attempts} attempts: {report.headline}"}])
            new_id = self._db.insert(
                "INSERT INTO incidents (site_id, title, severity, status, opened_at, report, timeline) VALUES (?, ?, ?, 'OPEN', ?, ?, ?)",
                site["id"], report.headline, SEVERITY.get(report.state, "HIGH"), now, report.model_dump_json(), timeline)
            self._db.execute("UPDATE sites SET next_visual_at = ? WHERE id = ? AND visual_hours > 0", now, site["id"])
            failed = ", ".join(f"{f.component}: {f.detail}" for f in report.findings if f.failed)
            self._notifier.add("outage", SEVERITY.get(report.state, "HIGH"), f"{site['name']}: {report.headline}", failed,
                               f"sitepulse://incidents/{new_id}", f"incident:{new_id}")
            return self._db.one("SELECT * FROM incidents WHERE id = ?", new_id)
        if incident is None:
            return None
        if incident["status"] == "OPEN":
            return save("RECOVERING", "Checks pass again. Verifying.")
        resolved = save("RESOLVED", "Recovery verified by a second passing check")
        self._db.execute("UPDATE sites SET next_visual_at = ? WHERE id = ? AND visual_hours > 0", now, site["id"])
        self._notifier.add("resolved", "INFO", f"{site['name']} is working again", "Verified by two passing checks.",
                           f"sitepulse://incidents/{incident['id']}", f"resolved:{incident['id']}")
        return resolved

    def inspect(self, site: dict, view: str, reason: str) -> dict:
        with self._visual_lock:
            if view == DEFAULT_VIEW:
                self._db.execute("UPDATE sites SET next_visual_at = ? WHERE id = ?", self._clock() + max(site["visual_hours"], 1) * 3600, site["id"])
            result = self.visual.inspect(site, view, reason)
        if result["state"] == "FAIL" and not self.active_incident(site["id"]) and site["maintenance_until"] <= self._clock():
            detail = "; ".join(f["detail"] for f in json.loads(result["findings"]) if f["severity"] == "critical")
            self._notifier.add("visual", "HIGH", f"{site['name']} looks broken", detail, f"sitepulse://inspections/{result['id']}",
                               f"visual:{site['id']}")
        return result

    def verify(self, site: dict) -> tuple[bool, str]:
        """Used after a recovery: customers can use the site only if both the APIs and the page work."""
        report = self.check(site)
        if not report.usable:
            return False, f"The recovery ran, but the website still fails: {report.headline}"
        if not self.visual.configured:
            return True, "All API checks pass. No visual inspection is configured."
        result = self.inspect(site, DEFAULT_VIEW, "recovery")
        if result["state"] == "FAIL":
            return False, "All API checks pass, but the page still looks broken."
        if result["state"] == "INCOMPLETE":
            return True, "All API checks pass. The visual inspection could not finish."
        return True, "All API checks and the visual inspection pass."

    def _cleanup(self) -> None:
        now = self._clock()
        if now - self._db.setting("last_cleanup", 0) < 86400:
            return
        limit = now - self._retention * 86400
        self._db.execute("DELETE FROM checks WHERE at < ?", limit)
        self._db.execute("DELETE FROM notifications WHERE at < ?", limit)
        self._db.execute("DELETE FROM pairing_codes WHERE expires_at < ?", now)
        # Recovery and audit records explain what was done to production, so they are kept for a year.
        self._db.execute("DELETE FROM audit WHERE at < ?", now - 365 * 86400)
        self._db.set_setting("last_cleanup", now)

    def run_once(self, seconds: float = 200, sleep=time.sleep) -> bool:
        """One scheduled run on serverless hosting. False when another run is still busy.

        An active recovery is followed for a while, because the next scheduled run is 15 minutes away.
        """
        if not self._db.claim("tick", self._clock(), TICK_LEASE):
            return False
        try:
            stop_at = self._clock() + seconds
            self.tick()
            while self.recovery.active and self._clock() < stop_at:
                sleep(20)
                self._guard("recovery", self.recovery.advance)
            self._guard("notifications", self._notifier.deliver)
        finally:
            self._db.release("tick")
        return True

    def run_forever(self, stop: threading.Event, seconds: float = 15) -> None:
        while not stop.wait(seconds):
            self._guard("tick", self.tick)
