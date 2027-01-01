"""HTTP API for the visual inspector. Every request needs the shared token and an allowlisted host."""

import asyncio
import base64
import hashlib
import hmac
import io
import os
from typing import Literal
from urllib.parse import urlsplit

from fastapi import FastAPI, Header, HTTPException
from PIL import Image
from pydantic import BaseModel, Field, field_validator

from .analysis import blank_reason, missing_text
from .capture import CaptureResult, capture, is_public_host
from .profiles import get_profile

app = FastAPI(title="Site Pulse Visual Inspector", version="0.1.0")
CAPTURE_TIMEOUT_SECONDS = 75  # includes waiting for another inspection to finish


class InspectRequest(BaseModel):
    url: str = Field(max_length=500)
    profile: str = "oneplus7"
    required_text: list[str] = Field(default_factory=list, max_length=10)
    min_items: int = Field(default=0, ge=0, le=100)  # products or dishes that must be visible
    include_screenshot: bool = False

    @field_validator("url")
    @classmethod
    def https_only(cls, value: str) -> str:
        parts = urlsplit(value)
        if parts.scheme != "https" or not parts.hostname:
            raise ValueError("URL must be https with a host name")
        return value


class Finding(BaseModel):
    component: str
    severity: Literal["critical", "warning"]
    detail: str


class InspectResponse(BaseModel):
    state: Literal["PASS", "FAIL", "INCOMPLETE"]
    findings: list[Finding]
    screenshot_sha256: str | None = None
    screenshot_base64: str | None = None


def _require_token(authorization: str | None) -> None:
    expected = os.environ.get("INSPECTOR_TOKEN", "")
    if not expected:
        raise HTTPException(status_code=503, detail="Inspector token is not configured")
    supplied = (authorization or "").removeprefix("Bearer ")
    if not hmac.compare_digest(supplied, expected):
        raise HTTPException(status_code=401, detail="Unauthorized")


def _allowed_hosts() -> set[str]:
    raw = os.environ.get("INSPECTOR_ALLOWED_HOSTS", "")
    return {h.strip().lower() for h in raw.split(",") if h.strip()}


def analyse(result: CaptureResult, required_text: list[str]) -> list[Finding]:
    findings: list[Finding] = []
    if result.http_status is not None and result.http_status >= 400:
        findings.append(Finding(component="Homepage", severity="critical", detail=f"HTTP {result.http_status}"))

    image = Image.open(io.BytesIO(result.png))
    reason = blank_reason(image)
    if reason:
        findings.append(Finding(component="Visual", severity="critical", detail=reason))

    missing = missing_text(result.page_text, required_text)
    if missing:
        findings.append(Finding(
            component="Content",
            severity="critical",
            detail=f"{len(missing)} required item(s) not visible on the page",
        ))

    findings += [Finding(component=c, severity=s, detail=d) for c, s, d in result.page_problems]

    if result.console_errors:
        findings.append(Finding(
            component="Browser console",
            severity="warning",
            detail=f"{len(result.console_errors)} error(s) logged",
        ))
    if result.failed_requests:
        findings.append(Finding(
            component="Network",
            severity="warning",
            detail=f"{len(result.failed_requests)} request(s) failed or returned an error",
        ))
    if result.blocked_requests:
        findings.append(Finding(
            component="Network",
            severity="warning",
            detail=f"{len(result.blocked_requests)} non-public request(s) blocked",
        ))
    return findings


@app.get("/health")
async def health() -> dict[str, str]:
    return {"status": "ok"}


@app.post("/inspect", response_model=InspectResponse)
async def inspect(body: InspectRequest, authorization: str | None = Header(default=None)) -> InspectResponse:
    _require_token(authorization)

    host = (urlsplit(body.url).hostname or "").lower()
    if host not in _allowed_hosts():
        raise HTTPException(status_code=403, detail="Host is not in the monitoring allowlist")
    if not is_public_host(host):
        raise HTTPException(status_code=403, detail="Host is not a public address")

    try:
        viewport = get_profile(body.profile)
    except ValueError as exc:
        raise HTTPException(status_code=400, detail=str(exc)) from exc

    try:
        result = await asyncio.wait_for(capture(body.url, viewport, min_cards=body.min_items), timeout=CAPTURE_TIMEOUT_SECONDS)
    except Exception:
        # Monitoring could not complete. This is not evidence the website is broken.
        return InspectResponse(
            state="INCOMPLETE",
            findings=[Finding(component="Browser", severity="warning", detail="Capture did not complete")],
        )

    findings = analyse(result, body.required_text)
    state = "FAIL" if any(f.severity == "critical" for f in findings) else "PASS"
    return InspectResponse(
        state=state,
        findings=findings,
        screenshot_sha256=hashlib.sha256(result.png).hexdigest(),
        screenshot_base64=base64.b64encode(result.png).decode() if body.include_screenshot else None,
    )
