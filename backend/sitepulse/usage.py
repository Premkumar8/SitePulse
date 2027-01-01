"""How much of the free plans is used. Measured where possible, never estimated silently."""

from .providers import Http, ProviderError


class Usage:
    def __init__(self, db, neon_key: str, neon_project: str, client=None):
        self._db, self._neon, self._project = db, Http("https://console.neon.tech/api/v2", neon_key, client), neon_project

    def all(self) -> dict:
        items, errors = [], []
        if self._db.is_postgres:
            size = self._db.one("SELECT pg_database_size(current_database()) AS bytes")["bytes"]
            items.append({"id": "neon-storage", "used": round(size / 1_000_000, 1), "unit": "MB"})
        if not self._neon.configured or not self._project:
            errors.append("Neon compute: add NEON_API_KEY on the backend")
        else:
            try:
                project = self._neon.call("GET", f"/projects/{self._project}").json()["project"]
                items.append({"id": "neon", "used": round(project["compute_time_seconds"] / 3600, 2), "unit": "CU-hours"})
                items.append({"id": "neon-transfer", "used": round(project["data_transfer_bytes"] / 1_000_000_000, 3), "unit": "GB"})
            except ProviderError as error:
                errors.append(f"Neon compute: {error}")
            except (KeyError, TypeError, ValueError):
                errors.append("Neon compute: the answer had an unknown format")
        return {"items": items, "errors": errors}
