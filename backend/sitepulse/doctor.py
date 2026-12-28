"""Website checks. The rules and weights match the Android app's WebsiteDoctor."""

import json
import re
import time
from urllib.parse import urlsplit

from pydantic import BaseModel, Field

from .net import Fetcher, Page

HIDDEN = re.compile(r"<(script|style)\b[^>]*>.*?</\1>", re.I | re.S)
ERROR_MARKERS = ("application error", "internal server error", "database connection")
LOGIN_PATHS = ("/login", "/signin", "/sign-in")
FAILURE_TEXT = {
    "DNS": "domain name not found", "TLS": "secure connection failed", "TIMEOUT": "timed out",
    "BLOCKED": "address not allowed", "REDIRECT_LOOP": "too many redirects",
}


class Api(BaseModel):
    path: str = Field(pattern=r"^/[^\s?#]*$", max_length=200)
    label: str = Field(min_length=1, max_length=60)
    failure_summary: str = Field(default="", max_length=120)
    is_list: bool = True
    min_records: int = Field(default=1, ge=0)
    required_fields: list[str] = Field(default_factory=list, max_length=20)
    max_ms: int = Field(default=3000, gt=0)
    weight: int = Field(default=30, ge=0, le=100)


class Profile(BaseModel):
    expected_text: str = Field(default="", max_length=120)
    slow_ms: int = Field(default=4000, gt=0)
    login_expected: bool = False
    min_products: int = Field(default=0, ge=0, le=100)  # used by the visual inspection only
    apis: list[Api] = Field(default_factory=list, max_length=20)


class Finding(BaseModel):
    component: str
    healthy: bool
    detail: str
    summary: str = ""
    warning: bool = False
    cause: str = ""
    points: int = 0

    @property
    def failed(self) -> bool:
        return not self.healthy and not self.warning


class Report(BaseModel):
    state: str
    score: int
    headline: str
    findings: list[Finding]
    response_ms: int
    http_code: int | None
    attempts: int = 1

    @property
    def usable(self) -> bool:
        return self.state in ("HEALTHY", "SLOW")

    def backend_down(self, profile: Profile) -> bool:
        """Homepage loads, but every configured API fails with a server error."""
        labels = {a.label for a in profile.apis}
        failed = [f for f in self.findings if f.failed]
        return bool(labels) and {f.component for f in failed} == labels and all(f.cause == "SERVER_ERROR" for f in failed)


class Doctor:
    def __init__(self, fetcher: Fetcher, sleep=time.sleep, retry_seconds: float = 5):
        self._fetcher, self._sleep, self._retry = fetcher, sleep, retry_seconds

    def diagnose(self, url: str, profile: Profile) -> Report:
        """A failure counts only after a second attempt."""
        report = self._once(url, profile)
        if not report.usable:
            self._sleep(self._retry)
            report = self._once(url, profile).model_copy(update={"attempts": 2})
        return report

    def _once(self, url: str, profile: Profile) -> Report:
        page = self._fetcher.get(url)
        state, finding = _homepage(url, page, profile)
        findings = [finding]
        if page.failure is None:
            findings += [_api(a, self._fetcher.get(url.rstrip("/") + a.path)) for a in profile.apis]
        if state not in ("DOWN", "AUTH_REQUIRED"):
            if any(f.failed for f in findings):
                state = "DEGRADED"
            elif any(f.warning for f in findings):
                state = "SLOW"
        score = 0 if state == "DOWN" else max(0, 100 - sum(f.points for f in findings if not f.healthy))
        problem = next((f.summary for f in findings if f.failed), None) or next((f.summary for f in findings if f.warning), None)
        return Report(state=state, score=score, headline=problem or "All checks passed", findings=findings,
                      response_ms=page.ms, http_code=page.code)


def _homepage(url: str, page: Page, profile: Profile) -> tuple[str, Finding]:
    def bad(state, detail, summary, cause, points=40, warning=False):
        return state, Finding(component="Homepage", healthy=False, detail=detail, summary=summary, cause=cause, points=points, warning=warning)

    if page.failure:
        return bad("DOWN", f"Unreachable ({FAILURE_TEXT.get(page.failure, 'connection failed')})", "Website unavailable", page.failure, 100)
    path = urlsplit(page.final_url).path
    login = path.startswith(LOGIN_PATHS) or path.endswith(LOGIN_PATHS)
    if page.code in (401, 403) or (login and not profile.login_expected):
        return bad("AUTH_REQUIRED", f"HTTP {page.code}, login or access page", "Login page returned", "LOGIN", 50)
    if not 200 <= page.code < 300:
        return bad("DOWN", f"HTTP {page.code}", "Website unavailable", "SERVER_ERROR" if page.code >= 500 else "CLIENT_ERROR", 100)
    if not page.body.strip():
        return bad("DEGRADED", "Empty response body", "Website returned an empty page", "EMPTY")
    if any(m in HIDDEN.sub(" ", page.body).lower() for m in ERROR_MARKERS):
        return bad("DEGRADED", "Error page content detected", "Website showing an error page", "ERROR_PAGE")
    if profile.expected_text and profile.expected_text.lower() not in page.body.lower():
        return bad("DEGRADED", "Expected text not found", "Expected homepage content missing", "MISSING_TEXT")
    if page.ms > profile.slow_ms:
        return bad("SLOW", f"Responded in {page.ms} ms", "Homepage is slow", "SLOW", 10, True)
    return "HEALTHY", Finding(component="Homepage", healthy=True, detail=f"HTTP {page.code} in {page.ms} ms")


def _api(api: Api, page: Page) -> Finding:
    def bad(detail, cause):
        return Finding(component=api.label, healthy=False, detail=detail, summary=api.failure_summary or f"{api.label} unavailable",
                       cause=cause, points=api.weight)

    if page.failure:
        return bad(f"Unreachable ({FAILURE_TEXT.get(page.failure, 'connection failed')})", page.failure)
    if page.code != 200:
        return bad(f"HTTP {page.code}", "SERVER_ERROR" if page.code >= 500 else "CLIENT_ERROR")
    if page.body.lstrip().startswith("<"):
        return bad("Returned HTML instead of JSON", "NOT_JSON")
    try:
        data = json.loads(page.body)
    except ValueError:
        return bad("Invalid JSON", "INVALID_JSON")
    if not isinstance(data, list if api.is_list else dict):
        return bad("Unexpected JSON structure", "INVALID_JSON")
    if len(data) < api.min_records:
        return bad(f"Returned {len(data)} records, expected at least {api.min_records}", "EMPTY_DATA")
    records = data if api.is_list else [data]
    if any(not isinstance(r, dict) or any(r.get(f) is None or not str(r[f]).strip() for f in api.required_fields) for r in records):
        return bad("Required fields are missing", "MISSING_FIELDS")
    detail = f"{len(data)} {'records' if api.is_list else 'fields'} in {page.ms} ms"
    if page.ms > api.max_ms:
        return Finding(component=api.label, healthy=False, detail=detail, summary=f"{api.label} API is slow", warning=True, cause="SLOW", points=5)
    return Finding(component=api.label, healthy=True, detail=detail)
