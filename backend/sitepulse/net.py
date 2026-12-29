"""Outgoing requests to monitored sites. HTTPS only, and never to a private address."""

import ipaddress
import socket
import time
from dataclasses import dataclass
from urllib.parse import urljoin, urlsplit

import httpx

MAX_BODY = 5 * 1024 * 1024
MAX_REDIRECTS = 5


class Blocked(Exception):
    """The address is not one the backend may contact."""


@dataclass
class Page:
    code: int | None
    final_url: str
    body: str
    ms: int
    failure: str | None = None


def resolve_public(host: str) -> list[str]:
    """Addresses of a public host. Raises Blocked if any of them is private."""
    for attempt in range(3):
        try:
            found = socket.getaddrinfo(host, 443, type=socket.SOCK_STREAM)
            break
        except socket.gaierror:
            raise
        except OSError:  # "Device or resource busy" on the server itself says nothing about the website
            if attempt == 2:
                raise
            time.sleep(0.3)
    addresses = sorted({info[4][0] for info in found})
    if not addresses or any(not ipaddress.ip_address(a.split("%")[0]).is_global for a in addresses):
        raise Blocked(host)
    return addresses


def check_url(url: str) -> str:
    """Validates a site address and returns its host."""
    parts = urlsplit(url)
    if parts.scheme != "https" or not parts.hostname or parts.username or parts.port not in (None, 443):
        raise Blocked("Only plain https addresses are allowed")
    return parts.hostname


class Fetcher:
    def __init__(self, transport: httpx.BaseTransport | None = None, resolver=resolve_public):
        self._client = httpx.Client(transport=transport, timeout=httpx.Timeout(15, connect=10), follow_redirects=False)
        self._resolver = resolver

    def get(self, url: str) -> Page:
        started = time.monotonic()

        def done(code, body="", failure=None):
            return Page(code, url, body, int((time.monotonic() - started) * 1000), failure)

        try:
            # Each redirect is checked again, so a public page cannot lead to a private address.
            for _ in range(MAX_REDIRECTS + 1):
                self._resolver(check_url(url))
                with self._client.stream("GET", url, headers={"User-Agent": "SitePulse-Backend/1.0"}) as response:
                    if response.is_redirect:
                        url = urljoin(url, response.headers["location"])
                        continue
                    body = bytearray()
                    for chunk in response.iter_bytes():
                        body += chunk
                        if len(body) > MAX_BODY:
                            break
                    return done(response.status_code, bytes(body[:MAX_BODY]).decode(response.encoding or "utf-8", "replace"))
            return done(None, failure="REDIRECT_LOOP")
        except socket.gaierror:
            return done(None, failure="DNS")
        except Blocked:
            return done(None, failure="BLOCKED")
        except httpx.TimeoutException:
            return done(None, failure="TIMEOUT")
        except httpx.HTTPError as error:
            return done(None, failure="TLS" if "SSL" in str(error).upper() or "CERTIFICATE" in str(error).upper() else "CONNECTION")
