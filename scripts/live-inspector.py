"""The new visual inspector in its own container, asked by the backend's own code. No production server is involved.

Needs INSPECTOR_URL and INSPECTOR_TOKEN of the test container. Reads example.com and books.toscrape.com, a shop made for practice.
"""
import os
import sys
import tempfile
import time

sys.path.insert(0, "backend")
from sitepulse.db import Database  # noqa: E402
from sitepulse.inspector import InspectorClient  # noqa: E402
from sitepulse.visual import VisualStore  # noqa: E402

url, token, failed = os.environ["INSPECTOR_URL"], os.environ["INSPECTOR_TOKEN"], False


def check(name, good, detail=""):
    global failed
    failed |= not good
    print(("PASS " if good else "FAIL ") + name + (f" ({detail})" if detail else ""), flush=True)


def ask(address, words=(), items=0, view="oneplus7", key=token):
    return InspectorClient(url, key).inspect(address, view, list(words), items)


def why(result):
    return result["state"] + ": " + ("; ".join(f["detail"] for f in result["findings"]) or "no findings")


SHOP, PAGE = "https://books.toscrape.com/", "https://example.com/"
r = ask(SHOP, ["Books to Scrape"])
check("a page with the required word passes, with a picture", r["state"] == "PASS" and r["png"][:4] == b"\x89PNG", why(r))
print("INFO an almost empty page:", why(ask(PAGE, ["Example Domain"])))
r = ask(PAGE, ["Wordthatisnotthere"])
check("a missing word fails", r["state"] == "FAIL", "; ".join(f["detail"] for f in r["findings"]))
r = ask(SHOP, items=20)
check("20 products are counted on a real shop page", r["state"] == "PASS", "; ".join(f["detail"] for f in r["findings"]) or r["state"])
r = ask(SHOP, items=90)
detail = "; ".join(f["detail"] for f in r["findings"])
check("too few products fail, with the real number", r["state"] == "FAIL" and "20 products visible" in detail, detail)
r = ask(PAGE, items=3)
check("a page without products fails if products are expected", r["state"] == "FAIL", "; ".join(f["detail"] for f in r["findings"]))
check("a website outside the list is refused", ask("https://example.org/")["state"] == "INCOMPLETE")
check("a wrong token is refused", ask(PAGE, key="wrong-token")["state"] == "INCOMPLETE")
for view in ("mobile_390", "tablet_768", "desktop_1440"):
    r = ask(SHOP, ["Books to Scrape"], view=view)
    check(f"view {view}", r["state"] == "PASS", why(r))

db = Database(tempfile.mkdtemp() + "/test.db")
site_id = db.insert("INSERT INTO sites (url, name, profile) VALUES (?, ?, ?)", SHOP, "Practice shop", '{"min_products": 20}')
store, site = VisualStore(db, InspectorClient(url, token), time.time), db.one("SELECT * FROM sites WHERE id = ?", site_id)
first = store.inspect(site, "oneplus7", "manual")
check("the backend stores the result and accepts it as the approved picture", first["state"] == "PASS" and store.approve_baseline(first["id"]))
again = store.inspect(site, "oneplus7", "manual")
check("the same page is compared with the approved picture", again["changed"] is not None and again["changed"] < 0.05, f"{again['changed']:.1%} changed")
sys.exit(failed)
