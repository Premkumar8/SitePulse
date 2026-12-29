"""REST API for the Android app. Every route except /health and /v1/pair needs a paired device."""

import base64
import hashlib
import hmac
import json
import re
import secrets
import threading
import time
from contextlib import asynccontextmanager
from typing import Literal

from fastapi import Depends, FastAPI, Header, HTTPException, Response
from pydantic import BaseModel, Field, field_validator

from .ai import AiRouter, AiUnavailable
from .cloud import CloudAccounts, DeploymentGuardian, Vercel
from .config import Config
from .db import Database
from .developer import DeveloperAgent, Refused
from .doctor import Doctor, Profile
from .inspector import InspectorClient
from .monitor import Monitor
from .net import Blocked, Fetcher, check_url
from .notify import FirebasePush, Notifier
from .oracle import Oracle
from .providers import GitHub, ProviderError, Supabase
from .recovery import RecoveryAgent, RecoveryPolicy
from .social import NETWORKS, Social
from .social import Refused as SocialRefused
from .timeline import TimeMachine
from .usage import Usage
from .visual import VisualStore

CODE_LIFETIME = 600
PAIR_FAILURES = 5
PAIR_WINDOW = 900
MIN_KEY_LENGTH = 16


def _hash(value: str) -> str:
    return hashlib.sha256(value.encode()).hexdigest()


class Services:
    """Builds the parts once. Tests pass their own network clients and clock."""

    def __init__(self, config: Config, clock=time.time, fetcher=None, inspector=None, github=None, supabase=None, push=None, ai=None, vercel=None, social_client=None, sleep=time.sleep,
                 early_seconds: float = 0):
        self.config, self.clock = config, clock
        self.db = Database(config.database)
        if inspector is None and config.inspector_url and config.inspector_token:
            inspector = InspectorClient(config.inspector_url, config.inspector_token)
        if push is None and (config.fcm_credentials_json or config.fcm_credentials_file):
            push = FirebasePush(config.fcm_credentials_json or config.fcm_credentials_file)
        self.push_configured = push is not None
        self.push_project = getattr(push, "project_id", "")
        self.github = github or GitHub(config.github_token)
        self.supabase = supabase or Supabase(config.supabase_token)
        self.ai = ai or AiRouter(config.ai_provider, config.ai_base_url, config.ai_key, config.ai_model)
        self.notifier = Notifier(self.db, clock, push)
        self.visual = VisualStore(self.db, inspector, clock, config.screenshots_per_view)
        self.monitor = Monitor(self.db, Doctor(fetcher or Fetcher(), sleep), self.visual, self.notifier, clock,
                               config.retention_days, early_seconds)
        self.recovery = RecoveryAgent(self.db, self.github, self.supabase, self.notifier, self.monitor.verify, clock)
        self.monitor.recovery = self.recovery
        vercel = vercel or Vercel(config.vercel_token, config.vercel_team)
        self.repos = [r.strip() for r in config.github_repos.split(",") if r.strip()]
        self.cloud = CloudAccounts(vercel, self.supabase, self.github, Oracle(
            config.oci_tenancy, config.oci_user, config.oci_fingerprint, config.oci_key, config.oci_region, config.oci_compartment))
        self.usage = Usage(self.db, config.neon_api_key, config.neon_project)
        self.guardian = DeploymentGuardian(self.db, vercel, self.monitor, self.notifier, clock, self.github)
        self.monitor.guardian = self.guardian
        self.social = Social(self.db, self.notifier, clock, config, lambda: self.recovery.stopped, social_client)
        self.monitor.social = self.social
        self.time_machine = TimeMachine(self.db, self.guardian)
        self.developer = DeveloperAgent(self.db, self.github, self.ai, [r.strip() for r in config.developer_repos.split(",") if r.strip()], clock)

    def new_pairing_code(self) -> str:
        code = "".join(secrets.choice("ABCDEFGHJKLMNPQRSTUVWXYZ23456789") for _ in range(10))
        self.db.execute("INSERT INTO pairing_codes (code_hash, expires_at) VALUES (?, ?)", _hash(code), self.clock() + CODE_LIFETIME)
        return code


class PairBody(BaseModel):
    code: str = Field(max_length=200)
    name: str = Field(min_length=1, max_length=60)


class SiteBody(BaseModel):
    url: str = Field(max_length=300)
    name: str = Field(min_length=1, max_length=80)
    profile: Profile = Profile()
    interval_minutes: int = Field(default=15, ge=5, le=1440)
    visual_hours: int = Field(default=6, ge=0, le=168)
    maintenance_until: float = 0

    @field_validator("url")
    @classmethod
    def public_https(cls, value: str) -> str:
        try:
            check_url(value)
        except Blocked as error:
            raise ValueError("Enter a plain https address") from error
        return value


class SentenceBody(BaseModel):
    text: str = Field(min_length=1, max_length=300)
    sites: list[str] = Field(default_factory=list, max_length=50)


class InspectBody(BaseModel):
    view: Literal["oneplus7", "mobile_390", "tablet_768", "desktop_1440"] = "oneplus7"


class QuietHours(BaseModel):
    start: int = Field(ge=0, le=23, alias="from")
    end: int = Field(ge=0, le=23, alias="to")


class StopBody(BaseModel):
    on: bool


class DeployLinkBody(BaseModel):
    project: str = Field(default="", max_length=140, pattern=r"^[\w.-]*(/[\w.-]+)?$")


class TaskBody(BaseModel):
    repo: str = Field(max_length=140, pattern=r"^[\w.-]+/[\w.-]+$")
    request: str = Field(min_length=5, max_length=2000)
    paths: list[str] = Field(min_length=1, max_length=6)


class PostBody(BaseModel):
    id: int | None = None
    text: str = Field(max_length=60_000)
    accounts: list[str] = Field(default_factory=list, max_length=20)
    publish_at: float = Field(ge=0)
    image: str | None = Field(default=None, max_length=6_000_000)  # base64 JPG
    keep_image: bool = False


class ApproveBody(BaseModel):
    fingerprint: str = Field(min_length=64, max_length=64)


class PushBody(BaseModel):
    token: str = Field(min_length=10, max_length=4096)


def create_app(services: Services, run_scheduler: bool = True) -> FastAPI:
    db, monitor, visual, recovery = services.db, services.monitor, services.visual, services.recovery

    @asynccontextmanager
    async def lifespan(_app):
        stop = threading.Event()
        worker = threading.Thread(target=monitor.run_forever, args=(stop,), daemon=True)
        if run_scheduler:
            worker.start()
        yield
        stop.set()

    app = FastAPI(title="Site Pulse backend", version="1.0.0", lifespan=lifespan, docs_url=None, redoc_url=None, openapi_url=None)

    def device(authorization: str = Header(default="")) -> dict:
        row = db.one("SELECT * FROM devices WHERE token_hash = ?", _hash(authorization.removeprefix("Bearer ")))
        if row is None:
            raise HTTPException(401, "This device is not paired")
        db.execute("UPDATE devices SET last_seen_at = ? WHERE id = ?", services.clock(), row["id"])
        return row

    def site_or_404(site_id: int) -> dict:
        return db.one("SELECT * FROM sites WHERE id = ?", site_id) or _missing()

    def _missing():
        raise HTTPException(404, "Not found")

    def audit(who: dict, action: str, detail: str = "") -> None:
        db.audit(services.clock(), f"device:{who['name']}", action, detail)

    def show_site(row: dict) -> dict:
        now = services.clock()
        uptime = {}
        for days in (1, 7, 30):
            total = db.one("SELECT COUNT(*) n, SUM(ok) ok FROM checks WHERE site_id = ? AND at > ?", row["id"], now - days * 86400)
            uptime[str(days)] = round(total["ok"] * 100 / total["n"], 2) if total["n"] >= 5 else None
        return row | {"profile": json.loads(row["profile"]), "recovery": RecoveryPolicy.model_validate_json(row["recovery"]).model_dump(),
                      "report": json.loads(row["report"] or "null"), "uptime": uptime}

    def show_inspection(row: dict) -> dict:
        baseline = visual.baseline(row["site_id"], row["profile"])
        return {k: v for k, v in row.items() if k not in ("image", "diff_image")} | {
            "findings": json.loads(row["findings"]), "has_image": bool(row["image"]), "has_diff": bool(row["diff_image"]),
            "is_baseline": bool(baseline and baseline["inspection_id"] == row["id"]), "has_baseline": bool(baseline)}

    @app.get("/health")
    def health() -> dict:
        """For an outside uptime monitor. Fails when the scheduler has stopped."""
        beat = db.setting("heartbeat", 0)
        if beat and services.clock() - beat > 3600:
            raise HTTPException(503, "The scheduler has stopped")
        return {"status": "ok"}

    @app.get("/internal/tick")
    def scheduled_run(authorization: str = Header(default="")) -> dict:
        """Called by the hosting platform's scheduler. Runs only what is due, one run at a time."""
        secret = services.config.cron_secret
        if secret and not hmac.compare_digest(authorization.encode(), f"Bearer {secret}".encode()):
            raise HTTPException(401, "Unauthorized")
        return {"ran": monitor.run_once()}

    @app.post("/v1/pair")
    def pair(body: PairBody) -> dict:
        now = services.clock()
        # Counted in the database, because serverless instances do not share memory.
        failures = [t for t in db.setting("pair_failures", []) if t > now - PAIR_WINDOW]
        if len(failures) >= PAIR_FAILURES:
            raise HTTPException(429, "Too many wrong codes. Try again later.")
        code, key = body.code.strip(), services.config.pairing_key
        by_key = len(key) >= MIN_KEY_LENGTH and hmac.compare_digest(code.encode(), key.encode())
        # Deleting the one-time code is the check, so one code can never pair two devices.
        if not by_key and not db.execute("DELETE FROM pairing_codes WHERE code_hash = ? AND expires_at > ?", _hash(code.upper()), now):
            db.set_setting("pair_failures", failures + [now])
            raise HTTPException(401, "The code is wrong or expired")
        token = secrets.token_urlsafe(32)
        db.execute("INSERT INTO devices (name, token_hash, created_at) VALUES (?, ?, ?)", body.name, _hash(token), now)
        db.audit(now, f"device:{body.name}", "device.paired")
        return {"token": token}

    @app.get("/v1/devices")
    def devices(who: dict = Depends(device)) -> list[dict]:
        return [d | {"current": d["id"] == who["id"]} for d in db.all("SELECT id, name, created_at, last_seen_at FROM devices")]

    @app.delete("/v1/devices/{device_id}", status_code=204)
    def revoke(device_id: int, who: dict = Depends(device)) -> None:
        if not db.execute("DELETE FROM devices WHERE id = ?", device_id):
            _missing()
        audit(who, "device.revoked", str(device_id))

    @app.put("/v1/push-token", status_code=204)
    def push_token(body: PushBody, who: dict = Depends(device)) -> None:
        db.execute("UPDATE devices SET push_token = ? WHERE id = ?", body.token, who["id"])

    @app.get("/v1/push-config")
    def push_config(_who: dict = Depends(device)) -> dict:
        """Public settings that the app needs to receive push messages."""
        c = services.config
        if not (services.push_project and c.fcm_app_id and c.fcm_api_key and c.fcm_sender_id):
            raise HTTPException(404, "Push is not set up")
        return {"project_id": services.push_project, "app_id": c.fcm_app_id, "api_key": c.fcm_api_key, "sender_id": c.fcm_sender_id}

    @app.get("/v1/status")
    def status(_who: dict = Depends(device)) -> dict:
        return {
            "heartbeat": db.setting("heartbeat"), "emergency_stop": recovery.stopped, "quiet_hours": db.setting("quiet_hours"),
            "pending_approvals": db.one("SELECT COUNT(*) n FROM recoveries WHERE status = 'PENDING_APPROVAL'")["n"],
            "open_incidents": db.one("SELECT COUNT(*) n FROM incidents WHERE status != 'RESOLVED'")["n"],
            "configured": {"inspector": visual.configured, "github": services.github.http.configured,
                           "supabase": services.supabase.http.configured, "push": services.push_configured, "ai": services.ai.configured,
                           "vercel": services.cloud.vercel.http.configured, "developer": services.developer.configured,
                           "social": {n: services.social.ready(n) for n in NETWORKS}, "social_live": services.social.live}}

    @app.get("/v1/sites")
    def sites(_who: dict = Depends(device)) -> list[dict]:
        return [show_site(r) for r in db.all("SELECT * FROM sites ORDER BY name")]

    @app.put("/v1/sites")
    def save_site(body: SiteBody, who: dict = Depends(device)) -> dict:
        """Adds or updates a site by address. Recovery settings are separate, so a sync cannot change them."""
        db.execute(
            "INSERT INTO sites (url, name, profile, interval_minutes, visual_hours, maintenance_until) VALUES (?, ?, ?, ?, ?, ?) "
            "ON CONFLICT(url) DO UPDATE SET name = excluded.name, profile = excluded.profile, interval_minutes = excluded.interval_minutes, "
            "visual_hours = excluded.visual_hours, maintenance_until = excluded.maintenance_until",
            body.url, body.name, body.profile.model_dump_json(), body.interval_minutes, body.visual_hours, body.maintenance_until)
        audit(who, "site.saved", body.url)
        return show_site(db.one("SELECT * FROM sites WHERE url = ?", body.url))

    @app.delete("/v1/sites/{site_id}", status_code=204)
    def delete_site(site_id: int, who: dict = Depends(device)) -> None:
        site = site_or_404(site_id)
        visual.delete_site_files(site_id)
        db.execute("DELETE FROM sites WHERE id = ?", site_id)
        audit(who, "site.removed", site["url"])

    @app.post("/v1/sites/{site_id}/check")
    def check_now(site_id: int, _who: dict = Depends(device)) -> dict:
        monitor.check(site_or_404(site_id))
        return show_site(site_or_404(site_id))

    @app.put("/v1/sites/{site_id}/recovery")
    def save_recovery(site_id: int, body: RecoveryPolicy, who: dict = Depends(device)) -> dict:
        site = site_or_404(site_id)
        if body.level > 0 and not body.complete:
            raise HTTPException(422, "Fill in the workflow and the Supabase project first")
        db.execute("UPDATE sites SET recovery = ? WHERE id = ?", body.model_dump_json(), site_id)
        audit(who, "recovery.settings", f"{site['name']}: level {body.level}")
        return show_site(site_or_404(site_id))

    @app.get("/v1/sites/{site_id}/provider-status")
    def provider_status(site_id: int, _who: dict = Depends(device)) -> dict:
        """Live, read-only state of the database project and the recovery workflow."""
        policy = RecoveryPolicy.model_validate_json(site_or_404(site_id)["recovery"])
        result = {"database": None, "database_error": None, "runs": [], "runs_error": None}
        if not policy.complete:
            raise HTTPException(409, "The recovery settings are incomplete")
        try:
            result["database"] = services.supabase.status(policy.supabase_ref, policy.supabase_name)
        except ProviderError as error:
            result["database_error"] = str(error)
        try:
            result["runs"] = services.github.runs(policy.repo, policy.workflow)
        except ProviderError as error:
            result["runs_error"] = str(error)
        return result

    @app.post("/v1/sites/{site_id}/inspect")
    def inspect(site_id: int, body: InspectBody, _who: dict = Depends(device)) -> dict:
        if not visual.configured:
            raise HTTPException(409, "The visual inspector is not connected to the backend")
        return show_inspection(monitor.inspect(site_or_404(site_id), body.view, "manual"))

    @app.get("/v1/sites/{site_id}/inspections")
    def inspections(site_id: int, _who: dict = Depends(device)) -> list[dict]:
        site_or_404(site_id)
        return [show_inspection(r) for r in db.all("SELECT * FROM inspections WHERE site_id = ? ORDER BY id DESC LIMIT 100", site_id)]

    @app.get("/v1/inspections/{inspection_id}/{kind}.png")
    def screenshot(inspection_id: int, kind: Literal["current", "diff", "baseline"], _who: dict = Depends(device)) -> Response:
        row = visual.get(inspection_id) or _missing()
        if kind == "baseline":
            name = (visual.baseline(row["site_id"], row["profile"]) or {}).get("image")
        else:
            name = row["image" if kind == "current" else "diff_image"]
        if not name:
            _missing()
        return Response(visual.read(name), media_type="image/png", headers={"Cache-Control": "private, no-store"})

    @app.post("/v1/inspections/{inspection_id}/approve-baseline", status_code=204)
    def approve_baseline(inspection_id: int, who: dict = Depends(device)) -> None:
        if not visual.approve_baseline(inspection_id):
            raise HTTPException(409, "Only a passing inspection with a screenshot can be the baseline")
        audit(who, "baseline.approved", f"inspection {inspection_id}")

    @app.get("/v1/incidents")
    def incidents(_who: dict = Depends(device)) -> list[dict]:
        rows = db.all("SELECT i.*, s.name site_name, s.url site_url FROM incidents i JOIN sites s ON s.id = i.site_id ORDER BY i.id DESC LIMIT 100")
        return [r | {"timeline": json.loads(r["timeline"]), "report": json.loads(r["report"] or "null")} for r in rows]

    @app.get("/v1/recoveries")
    def recoveries(_who: dict = Depends(device)) -> list[dict]:
        return db.all("SELECT r.*, s.name site_name FROM recoveries r JOIN sites s ON s.id = r.site_id ORDER BY r.id DESC LIMIT 100")

    @app.post("/v1/recoveries/{recovery_id}/{answer}", status_code=204)
    def answer_recovery(recovery_id: int, answer: Literal["approve", "reject"], who: dict = Depends(device)) -> None:
        actor = f"device:{who['name']}"
        done = recovery.approve(recovery_id, actor) if answer == "approve" else recovery.reject(recovery_id, actor)
        if not done:
            raise HTTPException(409, "Emergency stop is on" if recovery.stopped else "This request is no longer waiting for an answer")

    @app.put("/v1/emergency-stop", status_code=204)
    def emergency_stop(body: StopBody, who: dict = Depends(device)) -> None:
        db.set_setting("emergency_stop", body.on)
        audit(who, "emergency_stop." + ("on" if body.on else "off"))

    @app.post("/v1/assistant/route")
    def route_sentence(body: SentenceBody, _who: dict = Depends(device)) -> dict:
        """Picks a tool name for a sentence. Runs nothing."""
        if not services.ai.configured:
            raise HTTPException(409, "No AI provider is set up on the backend")
        day = int(services.clock() // 86400)
        with db.transaction():
            used = db.setting("ai_usage", {"day": day, "count": 0})
            count = used["count"] if used["day"] == day else 0
            if count >= services.config.ai_daily_limit:
                raise HTTPException(429, "Today's limit for AI requests is reached")
            db.set_setting("ai_usage", {"day": day, "count": count + 1})
        try:
            return services.ai.route(body.text, body.sites)
        except AiUnavailable as error:
            raise HTTPException(502, str(error)) from error

    @app.get("/v1/notifications")
    def notifications(after: int = 0, _who: dict = Depends(device)) -> list[dict]:
        return db.all("SELECT id, at, kind, severity, title, body, link FROM notifications WHERE id > ? ORDER BY id DESC LIMIT 100", after)

    @app.post("/v1/notifications/test", status_code=204)
    def test_notification(who: dict = Depends(device)) -> None:
        services.notifier.add("test", "INFO", "Site Pulse backend test", f"Requested by {who['name']}", dedupe=f"test:{services.clock()}")
        services.notifier.deliver()

    @app.put("/v1/quiet-hours", status_code=204)
    def quiet_hours(body: QuietHours, _who: dict = Depends(device)) -> None:
        db.set_setting("quiet_hours", {"from": body.start, "to": body.end})

    @app.get("/v1/cloud")
    def cloud(_who: dict = Depends(device)) -> dict:
        return services.cloud.overview(services.repos)

    def social_or_409(function, *args):
        try:
            return function(*args)
        except (SocialRefused, ProviderError) as error:
            raise HTTPException(409, str(error)) from error

    @app.get("/v1/social")
    def social(_who: dict = Depends(device)) -> dict:
        s = services.social
        return {"live": s.live, "ready": {n: s.ready(n) for n in NETWORKS}, "accounts": s.accounts(), "posts": [s.show(p) for p in s.posts()]}

    @app.post("/v1/social/connect/{network}")
    def social_connect(network: Literal["facebook", "instagram", "linkedin"], who: dict = Depends(device)) -> dict:
        audit(who, "social.connecting", network)
        return {"url": social_or_409(services.social.connect_url, network)}

    @app.get("/social/callback/{network}")
    def social_callback(network: Literal["facebook", "instagram", "linkedin"], code: str = "", state: str = "") -> Response:
        """Opened by the network in the owner's browser. Shows plain text and no data of the network."""
        try:
            names = services.social.finish(network, code, state) if code else None
            text = "The connection was cancelled." if names is None else f"Connected: {', '.join(names)}. You can go back to Site Pulse."
        except (SocialRefused, ProviderError) as error:
            text = str(error)
        except (KeyError, ValueError, TypeError):
            text = "The network answered in an unknown format. Nothing was connected."
        return Response(text, media_type="text/plain; charset=utf-8", headers={"Cache-Control": "no-store", "Referrer-Policy": "no-referrer"})

    @app.get("/social/media/{name}")
    def social_media(name: str) -> Response:
        return Response(services.social.public_image(name) or _missing(), media_type="image/jpeg", headers={"Cache-Control": "no-store"})

    @app.delete("/v1/social/accounts/{account_id}", status_code=204)
    def social_disconnect(account_id: str, who: dict = Depends(device)) -> None:
        if not services.social.disconnect(account_id):
            _missing()
        audit(who, "social.disconnected", account_id)

    @app.put("/v1/social/posts")
    def social_write(body: PostBody, who: dict = Depends(device)) -> dict:
        try:
            image = base64.b64decode(body.image, validate=True) if body.image else None
        except ValueError as error:
            raise HTTPException(422, "The picture could not be read") from error
        post = social_or_409(services.social.write, body.id, body.text, body.accounts, body.publish_at, image, body.keep_image)
        audit(who, "social.draft", f"post {post['id']}")
        return services.social.show(post)

    @app.post("/v1/social/posts/{post_id}/approve")
    def social_approve(post_id: int, body: ApproveBody, who: dict = Depends(device)) -> dict:
        post = social_or_409(services.social.approve, post_id, body.fingerprint)
        audit(who, "social.approved", f"post {post_id}")
        return services.social.show(post) | {"waiting_for": services.social.may_send(post)}

    @app.post("/v1/social/posts/{post_id}/{action}")
    def social_action(post_id: int, action: Literal["withdraw", "by-hand"], who: dict = Depends(device)) -> dict:
        post = social_or_409(services.social.withdraw if action == "withdraw" else services.social.mark_by_hand, post_id)
        audit(who, "social." + action, f"post {post_id}")
        return services.social.show(post)

    @app.get("/v1/social/posts/{post_id}/image")
    def social_image(post_id: int, _who: dict = Depends(device)) -> Response:
        """The picture in the preview, so that the owner approves exactly what is sent."""
        return Response(services.social.image(post_id) or _missing(), media_type="image/jpeg", headers={"Cache-Control": "no-store"})

    @app.delete("/v1/social/posts/{post_id}", status_code=204)
    def social_delete(post_id: int, _who: dict = Depends(device)) -> None:
        social_or_409(services.social.delete, post_id)

    @app.post("/v1/social/stats")
    def social_stats(_who: dict = Depends(device)) -> dict:
        return {"gaps": social_or_409(services.social.refresh_stats)}

    @app.get("/v1/time-machine")
    def time_machine(at: float, _who: dict = Depends(device)) -> dict:
        return services.time_machine.at(at)

    @app.get("/v1/correlations")
    def correlations(_who: dict = Depends(device)) -> list[dict]:
        return services.time_machine.correlate()

    @app.get("/v1/cloud/vercel/projects")
    def vercel_projects(_who: dict = Depends(device)) -> list[dict]:
        return social_or_409(services.cloud.vercel.projects)

    @app.get("/v1/cloud/vercel/projects/{project}/domains")
    def vercel_domains(project: str, _who: dict = Depends(device)) -> list[dict]:
        if not re.fullmatch(r"[\w.-]{1,100}", project):
            _missing()
        return social_or_409(services.cloud.vercel.domains, project)

    @app.get("/v1/cloud/vercel/deployments/{deployment}/log")
    def vercel_log(deployment: str, _who: dict = Depends(device)) -> list[str]:
        if not re.fullmatch(r"[\w-]{1,100}", deployment):
            _missing()
        return social_or_409(services.cloud.vercel.build_log, deployment)

    @app.get("/v1/cloud/github/{owner}/{name}")
    def github_repository(owner: str, name: str, _who: dict = Depends(device)) -> dict:
        if f"{owner}/{name}" not in services.repos:
            _missing()
        return services.cloud.repository(f"{owner}/{name}")

    @app.get("/v1/developer/files/{owner}/{name}")
    def developer_files(owner: str, name: str, _who: dict = Depends(device)) -> list[str]:
        try:
            return services.developer.files(f"{owner}/{name}")
        except (Refused, ProviderError) as error:
            raise HTTPException(409, str(error)) from error

    @app.get("/v1/developer/{task_id}/checks")
    def developer_checks(task_id: int, _who: dict = Depends(device)) -> dict:
        try:
            return services.developer.checks(task_id)
        except (Refused, ProviderError) as error:
            raise HTTPException(409, str(error)) from error

    @app.get("/v1/usage")
    def usage(_who: dict = Depends(device)) -> dict:
        return services.usage.all()

    @app.put("/v1/sites/{site_id}/deployments", status_code=204)
    def link_deployments(site_id: int, body: DeployLinkBody, who: dict = Depends(device)) -> None:
        services.guardian.link(site_or_404(site_id)["id"], body.project)
        audit(who, "deployments.linked", body.project or "off")

    @app.get("/v1/deployments")
    def deployments(_who: dict = Depends(device)) -> dict:
        return {"links": services.guardian.links(), "results": services.guardian.results()}

    @app.get("/v1/developer")
    def developer_tasks(_who: dict = Depends(device)) -> dict:
        return {"repos": services.developer.repos, "tasks": services.developer.tasks()}

    @app.post("/v1/developer")
    def plan_change(body: TaskBody, who: dict = Depends(device)) -> dict:
        if not services.developer.configured:
            raise HTTPException(409, "The developer agent needs an AI provider, GitHub access and DEVELOPER_REPOS on the backend")
        try:
            task = services.developer.plan(body.repo, body.request, body.paths)
        except (Refused, ProviderError, AiUnavailable) as error:
            raise HTTPException(422, str(error)) from error
        audit(who, "developer.planned", f"{body.repo}: suggestion {task['id']}")
        return task

    @app.post("/v1/developer/{task_id}/{answer}")
    def answer_change(task_id: int, answer: Literal["approve", "reject"], who: dict = Depends(device)) -> dict:
        try:
            if answer == "reject":
                if not services.developer.reject(task_id):
                    raise Refused("This suggestion is no longer waiting for an answer")
                task = {"status": "REJECTED"}
            else:
                if recovery.stopped:
                    raise Refused("Emergency stop is on")
                task = services.developer.approve(task_id)
        except (Refused, ProviderError) as error:
            raise HTTPException(409, str(error)) from error
        audit(who, "developer." + answer, f"suggestion {task_id}")
        return task

    @app.get("/v1/audit")
    def audit_log(_who: dict = Depends(device)) -> list[dict]:
        return db.all("SELECT at, actor, action, detail FROM audit ORDER BY id DESC LIMIT 200")

    return app
