"""Client for the visual inspector. Uses its screenshot API, or the MCP tool on servers that lack it."""

import base64
import json

import httpx

INCOMPLETE = {"state": "INCOMPLETE", "findings": [], "sha256": None, "png": None}


class InspectorClient:
    def __init__(self, base_url: str, token: str, client: httpx.Client | None = None):
        self._base = base_url.rstrip("/").removesuffix("/mcp")
        self._headers = {"Authorization": f"Bearer {token}"}
        self._client = client or httpx.Client(timeout=90)

    def inspect(self, url: str, profile: str, required_text: list[str], min_items: int = 0) -> dict:
        """Returns state, findings, sha256 and png (None when the server only offers a hash)."""
        body = {"url": url, "profile": profile, "required_text": required_text}
        if min_items:  # an inspector from before this check would refuse the unknown field
            body["min_items"] = min_items
        try:
            # The second path is for proxies that forward only /mcp.
            for path in ("/api/inspect", "/mcp/api/inspect"):
                response = self._client.post(self._base + path, json=body | {"include_screenshot": True}, headers=self._headers)
                if response.status_code not in (404, 405):
                    break
            else:
                return self._result(self._call_tool("inspect_website", body))
            if response.status_code != 200:
                return self._incomplete(f"Inspector answered HTTP {response.status_code}")
            return self._result(response.json())
        except (httpx.HTTPError, ValueError, KeyError, StopIteration):
            return self._incomplete("The inspector could not be reached")

    @staticmethod
    def _incomplete(detail: str) -> dict:
        return INCOMPLETE | {"findings": [{"component": "Inspector", "severity": "warning", "detail": detail}]}

    def _result(self, data: dict) -> dict:
        if data["state"] not in ("PASS", "FAIL"):
            return self._incomplete(str(data.get("error") or "Capture did not complete")[:200])
        image = data.get("screenshot_base64")
        return {"state": data["state"], "findings": data.get("findings", []), "sha256": data.get("screenshot_sha256"),
                "png": base64.b64decode(image) if image else None}

    def _call_tool(self, name: str, arguments: dict) -> dict:
        headers = self._headers | {"Accept": "application/json, text/event-stream"}

        def send(message: dict) -> httpx.Response:
            response = self._client.post(f"{self._base}/mcp", json={"jsonrpc": "2.0"} | message, headers=headers)
            response.raise_for_status()
            return response

        opened = send({"id": 1, "method": "initialize", "params": {
            "protocolVersion": "2025-03-26", "capabilities": {}, "clientInfo": {"name": "sitepulse-backend", "version": "1"}}})
        if session := opened.headers.get("mcp-session-id"):
            headers["Mcp-Session-Id"] = session
        send({"method": "notifications/initialized"})
        reply = send({"id": 2, "method": "tools/call", "params": {"name": name, "arguments": arguments}})
        if "text/event-stream" in reply.headers.get("content-type", ""):
            messages = (json.loads(line[5:]) for line in reply.text.splitlines() if line.startswith("data:") and line[5:].strip())
            message = next(m for m in messages if m.get("id") == 2)
        else:
            message = reply.json()
        return json.loads(message["result"]["content"][0]["text"])
