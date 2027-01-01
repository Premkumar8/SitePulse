"""MCP connector for the visual inspector. Lets Claude request checks, and nothing more.

Exposes two tools: inspect_website and inspector_status. Every request needs the
bearer token, and every URL goes through the same allowlist and privacy rules as the REST API.
"""

import asyncio
import hashlib
import hmac
import os
from urllib.parse import urlsplit

from mcp.server.fastmcp import FastMCP
from pydantic import ValidationError

from .api import app as rest_app
from .api import InspectRequest, _allowed_hosts, analyse
from .capture import capture, is_public_host
from .profiles import PROFILES, get_profile

CAPTURE_TIMEOUT_SECONDS = 75

mcp = FastMCP("site-pulse-visual-inspector")


@mcp.tool()
async def inspect_website(url: str, profile: str = "oneplus7", required_text: list[str] | None = None, min_items: int = 0) -> dict:
    """Open an allowlisted HTTPS page in an isolated browser and report deterministic findings.

    Returns state PASS, FAIL or INCOMPLETE, plus findings. Never returns the page content.
    """
    try:
        request = InspectRequest(url=url, profile=profile, required_text=required_text or [], min_items=min_items)
    except ValidationError as exc:
        return {"state": "INCOMPLETE", "error": "Invalid request", "details": exc.errors(include_url=False)[0]["msg"]}

    host = (urlsplit(request.url).hostname or "").lower()
    if host not in _allowed_hosts() or not is_public_host(host):
        return {"state": "INCOMPLETE", "error": "Host is not in the monitoring allowlist"}

    viewport = get_profile(request.profile)
    try:
        result = await asyncio.wait_for(capture(request.url, viewport, min_cards=request.min_items), timeout=CAPTURE_TIMEOUT_SECONDS)
    except Exception:
        return {"state": "INCOMPLETE", "error": "Capture did not complete"}

    findings = analyse(result, request.required_text)
    state = "FAIL" if any(f.severity == "critical" for f in findings) else "PASS"
    return {
        "state": state,
        "profile": viewport.name,
        "findings": [f.model_dump() for f in findings],
        "screenshot_sha256": hashlib.sha256(result.png).hexdigest(),
    }


@mcp.tool()
async def inspector_status() -> dict:
    """List the monitoring allowlist names and the available viewport profiles."""
    return {"allowed_hosts": sorted(_allowed_hosts()), "profiles": sorted(PROFILES)}


class BearerAuth:
    """ASGI middleware: rejects any request without the shared token, before MCP sees it."""

    def __init__(self, app, token: str):
        self.app = app
        self.token = token

    async def __call__(self, scope, receive, send):
        if scope["type"] == "http":
            headers = dict(scope.get("headers", []))
            supplied = headers.get(b"authorization", b"").decode()
            supplied = supplied.removeprefix("Bearer ")
            if not self.token or not hmac.compare_digest(supplied, self.token):
                await send({"type": "http.response.start", "status": 401,
                            "headers": [(b"content-type", b"application/json")]})
                await send({"type": "http.response.body", "body": b'{"error":"unauthorized"}'})
                return
        await self.app(scope, receive, send)


class RestUnderApi:
    """Serves the screenshot API at /api and everything else, including startup, from the MCP app.

    /mcp/api works too, for proxies that forward only /mcp.
    """

    def __init__(self, mcp_app):
        self.mcp_app = mcp_app

    async def __call__(self, scope, receive, send):
        path = scope.get("path", "").removeprefix("/mcp")
        if scope["type"] == "http" and path.startswith("/api/"):
            await rest_app(scope | {"path": path[4:], "raw_path": path[4:].encode()}, receive, send)
        else:
            await self.mcp_app(scope, receive, send)


def build_app():
    app = RestUnderApi(mcp.streamable_http_app())
    return BearerAuth(app, os.environ.get("INSPECTOR_TOKEN", ""))


app = build_app()
