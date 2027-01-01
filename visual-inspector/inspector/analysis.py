"""Deterministic checks on screenshots and page text. No generative AI is used here."""

from PIL import Image, ImageChops, ImageStat

DIFF_THRESHOLD = 24  # per-channel difference (0-255) treated as a changed pixel


def blank_reason(img: Image.Image) -> str | None:
    """Return a reason if the screenshot is effectively a single flat colour."""
    gray = img.convert("L")
    stat = ImageStat.Stat(gray)
    mean = stat.mean[0]
    stddev = stat.stddev[0]
    if stddev < 3:
        if mean > 245:
            return "Blank white screen"
        if mean < 10:
            return "Blank black screen"
        return "Uniform screen with no content"
    return None


def changed_fraction(baseline: Image.Image, current: Image.Image) -> float:
    """Share of pixels that differ between two screenshots (0.0 to 1.0)."""
    current = _match_size(current, baseline)
    diff = ImageChops.difference(baseline.convert("RGB"), current.convert("RGB")).convert("L")
    changed = diff.point(lambda p: 255 if p > DIFF_THRESHOLD else 0)
    total = changed.size[0] * changed.size[1]
    if total == 0:
        return 0.0
    count = sum(changed.histogram()[255:256])
    return count / total


def changed_region(baseline: Image.Image, current: Image.Image) -> tuple[int, int, int, int] | None:
    """Bounding box (left, top, right, bottom) of the changed area, or None if identical."""
    current = _match_size(current, baseline)
    diff = ImageChops.difference(baseline.convert("RGB"), current.convert("RGB")).convert("L")
    mask = diff.point(lambda p: 255 if p > DIFF_THRESHOLD else 0)
    return mask.getbbox()


def missing_text(page_text: str, required: list[str]) -> list[str]:
    """Required phrases that do not appear in the rendered page text (case-insensitive)."""
    haystack = page_text.lower()
    return [phrase for phrase in required if phrase.lower() not in haystack]


def _match_size(img: Image.Image, reference: Image.Image) -> Image.Image:
    if img.size == reference.size:
        return img
    return img.resize(reference.size)
