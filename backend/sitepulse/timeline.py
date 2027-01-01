"""What was true at a chosen moment, and which changes came shortly before an incident."""

import json

BEFORE = 3600


class TimeMachine:
    def __init__(self, db, guardian):
        self._db, self._guardian = db, guardian

    def at(self, moment: float) -> dict:
        sites = []
        for site in self._db.all("SELECT id, name, url FROM sites ORDER BY name"):
            check = self._db.one("SELECT at, state, score, response_ms FROM checks WHERE site_id = ? AND at <= ? ORDER BY at DESC LIMIT 1", site["id"], moment)
            look = self._db.one("SELECT id, at, state, image IS NOT NULL AS has_image FROM inspections WHERE site_id = ? AND at <= ? ORDER BY at DESC LIMIT 1", site["id"], moment)
            # A check from long before says nothing about this moment.
            fresh = check if check and moment - check["at"] <= 2 * 3600 else None
            sites.append({"name": site["name"], "url": site["url"], "check": fresh, "inspection": look and look | {"has_image": bool(look["has_image"])}})
        incidents = self._db.all("SELECT i.id, i.title, i.severity, i.opened_at, i.resolved_at, s.name site_name FROM incidents i JOIN sites s ON s.id = i.site_id "
                                 "WHERE i.opened_at <= ? AND (i.resolved_at IS NULL OR i.resolved_at > ?) ORDER BY i.opened_at", moment, moment)
        recoveries = self._db.all("SELECT r.status, r.reason, r.created_at, s.name site_name FROM recoveries r JOIN sites s ON s.id = r.site_id "
                                  "WHERE r.created_at <= ? AND (r.finished_at IS NULL OR r.finished_at > ?)", moment, moment)
        first = self._db.one("SELECT MIN(at) AS at FROM checks")["at"]
        return {"at": moment, "first": first, "sites": sites, "incidents": incidents, "recoveries": recoveries,
                "changes": [d for d in self._guardian.results() if moment - 86400 <= d["at"] <= moment]}

    def correlate(self) -> list[dict]:
        """Closeness in time is a hint and not a proof, and the app says so."""
        found = []
        for incident in self._db.all("SELECT i.id, i.title, i.opened_at, s.name site_name FROM incidents i JOIN sites s ON s.id = i.site_id ORDER BY i.id DESC LIMIT 50"):
            near = [d for d in self._guardian.results() if d["site"] == incident["site_name"] and 0 <= incident["opened_at"] - d["at"] <= BEFORE]
            if near:
                found.append(incident | {"change": near[0], "minutes": round((incident["opened_at"] - near[0]["at"]) / 60)})
        return found
