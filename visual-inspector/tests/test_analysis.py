from PIL import Image, ImageDraw

from inspector.analysis import blank_reason, changed_fraction, changed_region, missing_text


def solid(colour, size=(200, 200)):
    return Image.new("RGB", size, colour)


def test_white_screen_is_reported_blank():
    assert blank_reason(solid((255, 255, 255))) == "Blank white screen"


def test_black_screen_is_reported_blank():
    assert blank_reason(solid((0, 0, 0))) == "Blank black screen"


def test_page_with_content_is_not_blank():
    img = solid((255, 255, 255))
    ImageDraw.Draw(img).rectangle([20, 20, 120, 120], fill=(200, 30, 30))
    assert blank_reason(img) is None


def test_identical_images_have_no_change():
    a = solid((10, 120, 200))
    assert changed_fraction(a, solid((10, 120, 200))) == 0.0
    assert changed_region(a, solid((10, 120, 200))) is None


def test_changed_region_is_located():
    base = solid((255, 255, 255))
    current = base.copy()
    ImageDraw.Draw(current).rectangle([50, 60, 90, 100], fill=(0, 0, 0))
    left, top, right, bottom = changed_region(base, current)
    assert (left, top) == (50, 60)
    assert (right, bottom) == (91, 101)
    assert 0 < changed_fraction(base, current) < 1


def test_small_noise_below_threshold_is_ignored():
    base = solid((100, 100, 100))
    noisy = solid((105, 105, 105))
    assert changed_fraction(base, noisy) == 0.0


def test_missing_text_is_case_insensitive():
    page = "Amutha Surabi — Menu, Tiffin, Meals"
    assert missing_text(page, ["amutha surabi", "tiffin"]) == []
    assert missing_text(page, ["Biryani"]) == ["Biryani"]
