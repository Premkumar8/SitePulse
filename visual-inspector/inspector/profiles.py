from dataclasses import dataclass


@dataclass(frozen=True)
class Viewport:
    name: str
    width: int
    height: int
    mobile: bool


# Default viewports from the specification (Section 5). Configurable per site later.
PROFILES: dict[str, Viewport] = {
    "oneplus7": Viewport("oneplus7", 412, 915, mobile=True),
    "mobile_390": Viewport("mobile_390", 390, 844, mobile=True),
    "tablet_768": Viewport("tablet_768", 768, 1024, mobile=False),
    "desktop_1440": Viewport("desktop_1440", 1440, 900, mobile=False),
}


def get_profile(name: str) -> Viewport:
    try:
        return PROFILES[name]
    except KeyError as exc:
        raise ValueError(f"Unknown viewport profile: {name}") from exc
