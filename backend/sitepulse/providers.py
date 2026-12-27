"""Read access to Supabase, and read plus one approved action (start a workflow) on GitHub."""

from datetime import datetime

import httpx


class ProviderError(Exception):
    """Safe to show: never contains a token or a raw response."""


class Http:
    def __init__(self, base: str, token: str, client: httpx.Client | None = None):
        self._base, self._token, self._client = base, token, client or httpx.Client(timeout=20)

    @property
    def configured(self) -> bool:
        return bool(self._token)

    def call(self, method: str, path: str, **kwargs) -> httpx.Response:
        if not self._token:
            raise ProviderError("No access token is configured")
        try:
            response = self._client.request(method, self._base + path, headers={"Authorization": f"Bearer {self._token}"}, **kwargs)
        except httpx.HTTPError as error:
            raise ProviderError("The provider could not be reached") from error
        if response.status_code in (401, 403):
            raise ProviderError("The access token is expired or lacks permission")
        if response.status_code >= 400:
            raise ProviderError(f"The provider answered HTTP {response.status_code}")
        return response


class Supabase:
    def __init__(self, token: str, client: httpx.Client | None = None):
        self.http = Http("https://api.supabase.com/v1", token, client)

    def status(self, ref: str, expected_name: str) -> str:
        """Project status, only if the project is exactly the one expected."""
        project = self.http.call("GET", f"/projects/{ref}").json()
        if (project.get("ref") or project.get("id")) != ref or project.get("name") != expected_name:
            raise ProviderError("The project does not match the configured name and reference")
        return project["status"]


class GitHub:
    def __init__(self, token: str, client: httpx.Client | None = None):
        self.http = Http("https://api.github.com", token, client)

    @staticmethod
    def _run(run: dict) -> dict:
        created = datetime.fromisoformat(run["created_at"].replace("Z", "+00:00")).timestamp()
        return {"id": run["id"], "status": run["status"], "conclusion": run.get("conclusion"), "event": run.get("event"),
                "created_at": created, "url": run.get("html_url")}

    def runs(self, repo: str, workflow: str, limit: int = 20) -> list[dict]:
        data = self.http.call("GET", f"/repos/{repo}/actions/workflows/{workflow}/runs", params={"per_page": limit}).json()
        return [self._run(r) for r in data["workflow_runs"]]

    def run(self, repo: str, run_id: int) -> dict:
        return self._run(self.http.call("GET", f"/repos/{repo}/actions/runs/{run_id}").json())

    def start(self, repo: str, workflow: str, ref: str) -> None:
        self.http.call("POST", f"/repos/{repo}/actions/workflows/{workflow}/dispatches", json={"ref": ref})
