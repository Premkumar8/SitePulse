"""Safe recovery. It can do exactly one thing: start the site's existing, approved GitHub workflow.

That workflow confirms the paused project again before it resumes anything. This module never
resets, deletes, restores backups, or changes billing, DNS or credentials.
"""

import time

from pydantic import BaseModel, Field

from .providers import GitHub, ProviderError, Supabase

COOLDOWN = 6 * 3600
MAX_PER_DAY = 2
MIN_FAILED_CHECKS = 2
RUN_START_LIMIT = 5 * 60
RUN_LIMIT = 30 * 60
VERIFY_LIMIT = 15 * 60
APPROVAL_LIMIT = 24 * 3600


class RecoveryPolicy(BaseModel):
    """level 0: monitor only. 1: ask for approval. 2: start automatically when the pause is confirmed."""

    level: int = Field(default=0, ge=0, le=2)
    repo: str = Field(default="", pattern=r"^$|^[\w.-]+/[\w.-]+$")
    workflow: str = Field(default="", pattern=r"^$|^[\w.-]+\.ya?ml$")
    ref: str = Field(default="main", pattern=r"^[\w./-]+$")
    supabase_ref: str = Field(default="", pattern=r"^[a-z0-9]*$")
    supabase_name: str = Field(default="", max_length=80)

    @property
    def complete(self) -> bool:
        return bool(self.repo and self.workflow and self.supabase_ref and self.supabase_name)


class Decision(BaseModel):
    action: str  # NONE, ASK or START
    reason: str


class RecoveryAgent:
    def __init__(self, db, github: GitHub, supabase: Supabase, notifier, verify, clock=time.time):
        """verify(site) -> (passed, detail) runs the API and visual checks."""
        self._db, self._github, self._supabase = db, github, supabase
        self._notifier, self._verify, self._clock = notifier, verify, clock

    @property
    def stopped(self) -> bool:
        return bool(self._db.setting("emergency_stop", False))

    @property
    def active(self) -> bool:
        return bool(self._db.one("SELECT id FROM recoveries WHERE status IN ('STARTING', 'RUNNING', 'VERIFYING')"))

    def decide(self, site: dict, incident: dict, backend_down: bool) -> Decision:
        policy = RecoveryPolicy.model_validate_json(site["recovery"])
        now = self._clock()

        def no(reason):
            return Decision(action="NONE", reason=reason)

        if self.stopped:
            return no("Emergency stop is on")
        if policy.level == 0:
            return no("Recovery is off for this website")
        if not policy.complete:
            return no("The recovery settings are incomplete")
        if not self._github.http.configured:
            return no("GitHub access is not configured")
        if site["maintenance_until"] > now:
            return no("The website is in maintenance")
        if incident["failed_checks"] < MIN_FAILED_CHECKS:
            return no("Waiting for another failed check")
        if not backend_down:
            return no("The failure does not look like a stopped backend")
        if self._db.one("SELECT id FROM recoveries WHERE incident_id = ?", incident["id"]):
            return no("Recovery was already tried for this incident")
        started = self._db.all("SELECT started_at FROM recoveries WHERE site_id = ? AND started_at > ?", site["id"], now - 86400)
        if len(started) >= MAX_PER_DAY:
            return no("The daily limit of recovery attempts is reached")
        if any(r["started_at"] > now - COOLDOWN for r in started):
            return no("Cooling down after the last recovery attempt")
        try:
            status = self._supabase.status(policy.supabase_ref, policy.supabase_name)
        except ProviderError as error:
            # Without proof of a pause, a person decides. The workflow still confirms it before resuming.
            return Decision(action="ASK", reason=f"The database status is not confirmed: {error}")
        if status != "INACTIVE":
            return no(f"The database is not paused (status {status})")
        if policy.level == 1:
            return Decision(action="ASK", reason="The database is confirmed paused")
        return Decision(action="START", reason="The database is confirmed paused")

    def consider(self, site: dict, incident: dict, backend_down: bool) -> Decision:
        decision = self.decide(site, incident, backend_down)
        if decision.action == "NONE":
            return decision
        status = "PENDING_APPROVAL" if decision.action == "ASK" else "STARTING"
        self._db.execute("INSERT INTO recoveries (site_id, incident_id, status, reason, created_at) VALUES (?, ?, ?, ?, ?)",
                         site["id"], incident["id"], status, decision.reason, self._clock())
        self._db.audit(self._clock(), "recovery-agent", "recovery." + status.lower(), f"{site['name']}: {decision.reason}")
        if decision.action == "ASK":
            self._notifier.add("approval", "HIGH", f"Approve recovery of {site['name']}?", decision.reason, "sitepulse://recoveries",
                               f"approval:{incident['id']}")
        return decision

    def approve(self, recovery_id: int, actor: str) -> bool:
        return self._answer(recovery_id, "STARTING", actor)

    def reject(self, recovery_id: int, actor: str) -> bool:
        return self._answer(recovery_id, "REJECTED", actor)

    def _answer(self, recovery_id: int, status: str, actor: str) -> bool:
        if status == "STARTING" and self.stopped:
            return False
        done = self._db.execute("UPDATE recoveries SET status = ? WHERE id = ? AND status = 'PENDING_APPROVAL'", status, recovery_id)
        if done:
            self._db.audit(self._clock(), actor, "recovery." + ("approved" if status == "STARTING" else "rejected"), f"recovery {recovery_id}")
        return bool(done)

    def advance(self) -> None:
        """Moves each recovery one step. State is in the database, so a restart continues where it stopped."""
        self._expire_old_requests()
        for row in self._db.all("SELECT * FROM recoveries WHERE status IN ('STARTING', 'RUNNING', 'VERIFYING')"):
            site = self._db.one("SELECT * FROM sites WHERE id = ?", row["site_id"])
            policy = RecoveryPolicy.model_validate_json(site["recovery"])
            try:
                getattr(self, "_" + row["status"].lower())(row, site, policy)
            except ProviderError as error:
                if row["status"] == "STARTING" or self._clock() - (row["started_at"] or row["created_at"]) > RUN_LIMIT:
                    self._finish(row, site, False, str(error))

    def _expire_old_requests(self) -> None:
        """A request nobody answered must not start a recovery days later, or block the next incident."""
        self._db.execute(
            "UPDATE recoveries SET status = 'EXPIRED', finished_at = ? WHERE status = 'PENDING_APPROVAL' AND (created_at < ? OR "
            "incident_id IN (SELECT id FROM incidents WHERE status = 'RESOLVED'))", self._clock(), self._clock() - APPROVAL_LIMIT)

    def _starting(self, row, site, policy) -> None:
        if self.stopped:
            return self._finish(row, site, False, "Emergency stop is on")
        now = self._clock()
        incident = self._db.one("SELECT status FROM incidents WHERE id = ?", row["incident_id"])
        if incident is None or incident["status"] == "RESOLVED":
            return self._finish(row, site, True, "The website recovered before anything was started")
        active = [r for r in self._github.runs(policy.repo, policy.workflow) if r["status"] != "completed"]
        # Saved before the request: after a crash the run is looked up, never started twice.
        self._db.execute("UPDATE recoveries SET status = 'RUNNING', started_at = ?, run_id = ? WHERE id = ?",
                         now, active[0]["id"] if active else None, row["id"])
        if not active:
            self._github.start(policy.repo, policy.workflow, policy.ref)
        self._db.audit(now, "recovery-agent", "recovery.started", f"{site['name']}: {policy.repo}/{policy.workflow}")
        self._notifier.add("recovery", "INFO", f"Recovering {site['name']}", row["reason"], "sitepulse://recoveries", f"started:{row['id']}")

    def _running(self, row, site, policy) -> None:
        now = self._clock()
        if row["run_id"] is None:
            runs = [r for r in self._github.runs(policy.repo, policy.workflow)
                    if r["event"] == "workflow_dispatch" and r["created_at"] >= row["started_at"] - 30]
            if runs:
                self._db.execute("UPDATE recoveries SET run_id = ? WHERE id = ?", min(runs, key=lambda r: r["created_at"])["id"], row["id"])
            elif now - row["started_at"] > RUN_START_LIMIT:
                self._finish(row, site, False, "GitHub did not start the workflow")
            return
        run = self._github.run(policy.repo, row["run_id"])
        if run["status"] == "completed":
            if run["conclusion"] == "success":
                self._db.execute("UPDATE recoveries SET status = 'VERIFYING', detail = ? WHERE id = ?", str(now), row["id"])
            else:
                self._finish(row, site, False, f"The recovery workflow ended with: {run['conclusion']}")
        elif now - row["started_at"] > RUN_LIMIT:
            self._finish(row, site, False, "The recovery workflow took too long")

    def _verifying(self, row, site, policy) -> None:
        passed, detail = self._verify(site)
        if passed or self._clock() - float(row["detail"]) > VERIFY_LIMIT:
            self._finish(row, site, passed, detail)

    def _finish(self, row, site, success: bool, detail: str) -> None:
        now = self._clock()
        self._db.execute("UPDATE recoveries SET status = ?, finished_at = ?, detail = ? WHERE id = ?",
                         "SUCCEEDED" if success else "FAILED", now, detail, row["id"])
        self._db.audit(now, "recovery-agent", "recovery." + ("succeeded" if success else "failed"), f"{site['name']}: {detail}")
        self._notifier.add("recovery", "INFO" if success else "CRITICAL",
                           f"{site['name']} {'recovered' if success else 'could not be recovered'}", detail,
                           "sitepulse://recoveries", f"finished:{row['id']}")
