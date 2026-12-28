"""Runs the page checks in a real browser. Skipped where Chromium is not installed."""

import asyncio
import io
import os

import pytest
from PIL import Image, ImageChops
from playwright.async_api import async_playwright

from inspector.capture import read_page

BROWSER = os.environ.get("TEST_CHROMIUM") or None


def read(html: str, min_cards: int = 0):
    async def run():
        async with async_playwright() as p:
            try:
                browser = await p.chromium.launch(executable_path=BROWSER, args=["--no-sandbox"] if os.geteuid() == 0 else [])
            except Exception as error:
                pytest.skip(f"Chromium is not available: {str(error)[:80]}")
            page = await browser.new_page(viewport={"width": 412, "height": 915})
            await page.set_content(html)
            result = await read_page(page, min_cards)
            values = await page.evaluate("() => document.body.innerText + [...document.querySelectorAll('input')].map(i => i.value).join()")
            await browser.close()
            return *result, values
    return asyncio.run(run())


def names(found):
    return {(component, severity) for component, severity, _ in found}


def test_normal_page_has_no_problems():
    text, found, png, _ = read("<h1>Amutha Surabi</h1><p>Idli 40, Dosa 60</p>")
    assert found == []
    assert "Dosa" in text
    assert Image.open(io.BytesIO(png)).size == (412, 915)


def test_broken_images():
    broken = "<img src='data:image/png;base64,AAAA' width=80 height=80>"
    assert names(read(broken)[1]) == {("Images", "warning")}
    assert names(read(broken * 3)[1]) == {("Images", "critical")}


def test_layout_wider_than_the_phone():
    assert names(read("<div style='width:900px;height:20px;background:red'></div>")[1]) == {("Layout", "warning")}


def test_stuck_loading_indicator():
    assert names(read("<div class='spinner' style='width:40px;height:40px'></div>")[1]) == {("Loading", "warning")}
    assert read("<div class='spinner' style='display:none'></div>")[1] == []


def test_error_page():
    assert names(read("<h2>Application error: a client-side exception has occurred</h2>")[1]) == {("Error page", "critical")}


def test_personal_data_is_masked_before_the_screenshot():
    page = "<p>Call +91 98765 43210 or mail ravi.k@example.com</p><p>Table 12, bill 1450</p><input value='Ravi Kumar'><b data-private>Order for Ravi</b>"
    _, _, png, after = read(page)
    for secret in ("98765", "ravi.k@", "Ravi"):
        assert secret not in after
    assert "Table 12, bill 1450" in after
    # Different customers must give the same picture, which proves the image itself holds no personal data.
    other = read(page.replace("98765 43210", "91234 56789").replace("Ravi Kumar", "Anbu"))[2]
    assert ImageChops.difference(Image.open(io.BytesIO(png)).convert("RGB"), Image.open(io.BytesIO(other)).convert("RGB")).getbbox() is None


CARD = "<div class='card' style='height:120px'><h3>Dish {0}</h3><p>\u20b9{0}0</p></div>"


def test_missing_products_are_found_only_when_products_are_expected():
    full = "<main>" + "".join(CARD.format(n) for n in range(1, 7)) + "</main>"
    empty = "<main><h1>Our menu</h1><p>Welcome to our restaurant</p><p>Open every day</p></main>"
    assert ("Product list", "critical") not in names(read(full, 6)[1])
    assert ("Product list", "critical") in names(read(full, 7)[1])
    assert ("Product list", "critical") in names(read(empty, 1)[1])
    assert ("Product list", "critical") not in names(read(empty)[1])


def test_navigation_links_do_not_count_as_products():
    menu = "<nav>" + "".join(f"<a href='#' style='display:block;height:40px'>Page {n}</a>" for n in range(8)) + "</nav>"
    assert ("Product list", "critical") in names(read(menu, 2)[1])
