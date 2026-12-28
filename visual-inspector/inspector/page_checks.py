"""Checks and privacy redaction that run inside the loaded page, before the screenshot is taken."""

CHECKS = r"""
() => {
  const visible = e => {
    const r = e.getBoundingClientRect(), s = getComputedStyle(e);
    return r.width > 8 && r.height > 8 && s.visibility !== 'hidden' && s.display !== 'none' && Number(s.opacity) > 0.05;
  };
  const inView = e => { const r = e.getBoundingClientRect(); return r.bottom > 0 && r.top < innerHeight; };
  const images = [...document.images].filter(i => i.currentSrc || i.getAttribute('src')).filter(visible).filter(i => i.complete);
  const waiting = '[aria-busy="true"],[role="progressbar"],[class*="spinner" i],[class*="skeleton" i],[class*="loading" i],[class*="loader" i]';
  // The largest group of neighbours with the same shape that show a picture or a price: a menu or product list.
  const groups = new Map();
  document.querySelectorAll('article,li,a,div').forEach(e => {
    if (!e.parentElement || !visible(e)) return;
    const text = (e.innerText || '').trim();
    if (text.length < 3 || text.length > 600) return;
    if (!e.querySelector('img,picture') && !/[\u20B9$\u20AC\u00A3]\s?\d|\d\s?(?:\u20AC|EUR|INR)|Rs\.?\s?\d/.test(text)) return;
    const key = e.tagName + '|' + e.className;
    const inside = groups.get(e.parentElement) || new Map();
    inside.set(key, (inside.get(key) || 0) + 1);
    groups.set(e.parentElement, inside);
  });
  let cards = 0;
  groups.forEach(g => g.forEach(n => { if (n > cards) cards = n; }));
  return {
    cards: cards < 2 ? 0 : cards,
    images: images.length,
    broken: images.filter(i => i.naturalWidth === 0).length,
    overflow: Math.max(0, document.documentElement.scrollWidth - innerWidth),
    waiting: [...document.querySelectorAll(waiting)].filter(e => visible(e) && inView(e)).length,
    text: (document.body ? document.body.innerText : '').slice(0, 200000),
  };
}
"""

# Hides typed values, e-mail addresses, phone and card numbers, and anything marked data-private.
REDACT = r"""
() => {
  const sensitive = /[\w.+-]+@[\w-]+\.[\w.-]+|\+?\d(?:[\s().-]?\d){9,18}/g;
  const mask = t => t.replace(sensitive, m => '\u2022'.repeat(Math.min(m.length, 12)));
  document.querySelectorAll('input:not([type=button]):not([type=submit]):not([type=checkbox]):not([type=radio]),textarea').forEach(e => {
    if (e.value) e.value = '\u2022\u2022\u2022\u2022';
  });
  document.querySelectorAll('[data-private]').forEach(e => { e.textContent = '\u2022\u2022\u2022\u2022'; });
  const walker = document.createTreeWalker(document.body, NodeFilter.SHOW_TEXT);
  while (walker.nextNode()) {
    const n = walker.currentNode, masked = mask(n.nodeValue);
    if (masked !== n.nodeValue) n.nodeValue = masked;
  }
}
"""

ERROR_TEXT = ("application error", "internal server error", "502 bad gateway", "503 service unavailable",
              "504 gateway", "this page could not be found", "deployment_not_found")


def missing_cards(facts: dict, wanted: int) -> list[tuple[str, str, str]]:
    """Only for pages where the owner expects a list. A page without one is normal otherwise."""
    if wanted and facts["cards"] < wanted:
        return [("Product list", "critical", f"{facts['cards']} products visible, at least {wanted} expected")]
    return []


def problems(facts: dict) -> list[tuple[str, str, str]]:
    """Turns measured facts into (component, severity, detail)."""
    found = []
    text = facts["text"].lower()
    if any(marker in text for marker in ERROR_TEXT):
        found.append(("Error page", "critical", "The page shows an error message"))
    if facts["broken"]:
        serious = facts["broken"] >= 3 and facts["broken"] * 2 >= facts["images"]
        found.append(("Images", "critical" if serious else "warning", f"{facts['broken']} of {facts['images']} images did not load"))
    if facts["overflow"] > 4:
        found.append(("Layout", "warning", f"The page is {facts['overflow']} px wider than the screen"))
    if facts["waiting"]:
        found.append(("Loading", "warning", "A loading indicator is still showing"))
    return found
