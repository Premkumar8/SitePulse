"""Opens a page in an isolated Chromium context and records what the browser saw."""

import asyncio
import ipaddress
from dataclasses import dataclass, field
from urllib.parse import urlsplit, urlunsplit

from playwright.async_api import Request, Route, async_playwright

from .page_checks import CHECKS, REDACT, missing_cards, problems
from .profiles import Viewport

PRIVATE_SUFFIXES = (".localhost", ".local", ".internal", ".lan")


@dataclass
class CaptureResult:
    final_url: str
    http_status: int | None
    page_text: str
    png: bytes
    console_errors: list[str] = field(default_factory=list)
    failed_requests: list[str] = field(default_factory=list)
    blocked_requests: list[str] = field(default_factory=list)
    page_problems: list[tuple[str, str, str]] = field(default_factory=list)


# The server has 1 GB of memory, so only one browser may run at a time.
_one_browser = asyncio.Semaphore(1)


async def read_page(page, min_cards: int = 0) -> tuple[str, list[tuple[str, str, str]], bytes]:
    """Checks the page, hides personal data, and only then takes the screenshot."""
    facts = await page.evaluate(CHECKS)
    await page.evaluate(REDACT)
    return facts["text"], problems(facts) + missing_cards(facts, min_cards), await page.screenshot(type="png", full_page=False)


def redact_url(url: str) -> str:
    """Drop query strings and fragments, which often carry tokens or customer data."""
    parts = urlsplit(url)
    return urlunsplit((parts.scheme, parts.netloc, parts.path, "", ""))


def is_public_host(hostname: str | None) -> bool:
    """True only for public names and IP addresses. Blocks private networks and localhost."""
    if not hostname:
        return False
    name = hostname.lower()
    if name == "localhost" or name.endswith(PRIVATE_SUFFIXES):
        return False
    try:
        return ipaddress.ip_address(name).is_global
    except ValueError:
        return True  # a DNS name; resolution is additionally restricted by network policy


async def capture(url: str, viewport: Viewport, timeout_ms: int = 30_000, min_cards: int = 0) -> CaptureResult:
    async with _one_browser:
        return await _capture(url, viewport, timeout_ms, min_cards)


async def _capture(url: str, viewport: Viewport, timeout_ms: int, min_cards: int) -> CaptureResult:
    console_errors: list[str] = []
    failed: list[str] = []
    blocked: list[str] = []

    async with async_playwright() as p:
        browser = await p.chromium.launch(args=["--disable-dev-shm-usage"])
        try:
            context = await browser.new_context(
                viewport={"width": viewport.width, "height": viewport.height},
                is_mobile=viewport.mobile,
                has_touch=viewport.mobile,
                service_workers="block",
                accept_downloads=False,
            )

            async def guard(route: Route, request: Request) -> None:
                parts = urlsplit(request.url)
                if parts.scheme not in ("http", "https") or not is_public_host(parts.hostname):
                    blocked.append(redact_url(request.url))
                    await route.abort()
                else:
                    await route.continue_()

            await context.route("**/*", guard)
            page = await context.new_page()
            page.on("console", lambda m: console_errors.append(m.text[:200]) if m.type == "error" else None)
            page.on("requestfailed", lambda r: failed.append(redact_url(r.url)))
            page.on("response", lambda r: failed.append(f"HTTP {r.status} {redact_url(r.url)}") if r.status >= 400 else None)

            response = await page.goto(url, wait_until="load", timeout=timeout_ms)
            await page.wait_for_timeout(1500)  # allow client-side rendering to finish

            text, page_problems, png = await read_page(page, min_cards)

            return CaptureResult(
                final_url=redact_url(page.url),
                http_status=response.status if response else None,
                page_text=text,
                png=png,
                console_errors=console_errors[:20],
                failed_requests=failed[:20],
                blocked_requests=blocked[:20],
                page_problems=page_problems,
            )
        finally:
            await browser.close()
