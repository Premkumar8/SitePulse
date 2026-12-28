"""Stores inspections and compares screenshots with an approved baseline. Images live in the database,
because serverless hosting has no disk that lasts."""

import io
import json
import secrets
import time

from PIL import Image, ImageChops, ImageFilter

PIXEL_THRESHOLD = 24
CHANGE_WARNING = 0.20


def compare(baseline: bytes, current: bytes) -> tuple[float, bytes]:
    """Share of changed pixels, and the current page with the changes marked in red."""
    before = Image.open(io.BytesIO(baseline)).convert("RGB")
    after = Image.open(io.BytesIO(current)).convert("RGB")
    if before.size != after.size:
        before = before.resize(after.size)
    mask = ImageChops.difference(before, after).convert("L").point(lambda p: 255 if p > PIXEL_THRESHOLD else 0)
    changed = mask.histogram()[255] / (mask.width * mask.height)
    # Grow and soften the marks, so that small changes can be seen on a phone.
    heat = mask.filter(ImageFilter.MaxFilter(9)).filter(ImageFilter.GaussianBlur(4)).point(lambda p: int(p * 0.65))
    faded = Image.blend(after, Image.new("RGB", after.size, "white"), 0.35)
    faded.paste(Image.new("RGB", after.size, (230, 40, 40)), mask=heat)
    out = io.BytesIO()
    faded.save(out, "PNG")
    return changed, out.getvalue()


class VisualStore:
    def __init__(self, db, inspector, clock=time.time, keep: int = 8):
        self._db, self._inspector, self._clock, self._keep = db, inspector, clock, keep

    @property
    def configured(self) -> bool:
        return self._inspector is not None

    def _save(self, data: bytes) -> str:
        name = secrets.token_hex(16) + ".png"
        self._db.execute("INSERT INTO files (name, data) VALUES (?, ?)", name, data)
        return name

    def read(self, name: str) -> bytes:
        return bytes(self._db.one("SELECT data FROM files WHERE name = ?", name)["data"])

    def inspect(self, site: dict, view: str, reason: str) -> dict:
        profile = json.loads(site["profile"])
        expected = profile.get("expected_text")
        result = self._inspector.inspect(site["url"], view, [expected] if expected else [], profile.get("min_products", 0))
        findings, image, diff, changed = list(result["findings"]), None, None, None
        if result["png"]:
            image = self._save(result["png"])
            baseline = self.baseline(site["id"], view)
            if baseline:
                changed, heatmap = compare(self.read(baseline["image"]), result["png"])
                diff = self._save(heatmap)
                if changed > CHANGE_WARNING:
                    findings.append({"component": "Layout", "severity": "warning",
                                     "detail": f"{changed:.0%} of the page differs from the approved screenshot"})
        new_id = self._db.insert(
            "INSERT INTO inspections (site_id, at, profile, reason, state, findings, sha256, image, diff_image, changed) "
            "VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?)",
            site["id"], self._clock(), view, reason, result["state"], json.dumps(findings), result["sha256"], image, diff, changed)
        self._trim(site["id"], view)
        return self.get(new_id)

    def get(self, inspection_id: int) -> dict | None:
        return self._db.one("SELECT * FROM inspections WHERE id = ?", inspection_id)

    def baseline(self, site_id: int, view: str) -> dict | None:
        return self._db.one("SELECT * FROM baselines WHERE site_id = ? AND profile = ?", site_id, view)

    def approve_baseline(self, inspection_id: int) -> bool:
        """Only a complete, passing inspection with a stored screenshot can become the baseline."""
        row = self.get(inspection_id)
        if not row or row["state"] != "PASS" or not row["image"]:
            return False
        with self._db.transaction():
            old = self.baseline(row["site_id"], row["profile"])
            image = self._save(self.read(row["image"]))
            self._db.execute("DELETE FROM baselines WHERE site_id = ? AND profile = ?", row["site_id"], row["profile"])
            self._db.execute("INSERT INTO baselines (site_id, profile, inspection_id, image, approved_at) VALUES (?, ?, ?, ?, ?)",
                             row["site_id"], row["profile"], inspection_id, image, self._clock())
            if old:
                self._delete(old["image"])
        return True

    def _delete(self, *names: str | None) -> None:
        for name in filter(None, names):
            self._db.execute("DELETE FROM files WHERE name = ?", name)

    def _trim(self, site_id: int, view: str) -> None:
        for row in self._db.all("SELECT id, image, diff_image FROM inspections WHERE site_id = ? AND profile = ? ORDER BY id DESC LIMIT -1 OFFSET ?",
                                site_id, view, self._keep):
            self._delete(row["image"], row["diff_image"])
            self._db.execute("DELETE FROM inspections WHERE id = ?", row["id"])

    def delete_site_files(self, site_id: int) -> None:
        for row in self._db.all("SELECT image, diff_image FROM inspections WHERE site_id = ?", site_id):
            self._delete(row["image"], row["diff_image"])
        for row in self._db.all("SELECT image FROM baselines WHERE site_id = ?", site_id):
            self._delete(row["image"])
