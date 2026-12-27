"""Settings come from the environment only. Nothing secret is stored in the repository or the APK."""

import os
from dataclasses import dataclass, field


def _env(name: str) -> str:
    return os.environ.get(name, "").strip()


@dataclass(frozen=True)
class Config:
    db_path: str = field(default_factory=lambda: _env("SITEPULSE_DB") or "sitepulse.db")
    data_dir: str = field(default_factory=lambda: _env("SITEPULSE_DATA") or "data")
    inspector_url: str = field(default_factory=lambda: _env("INSPECTOR_URL"))
    inspector_token: str = field(default_factory=lambda: _env("INSPECTOR_TOKEN"), repr=False)
    supabase_token: str = field(default_factory=lambda: _env("SUPABASE_TOKEN"), repr=False)
    github_token: str = field(default_factory=lambda: _env("GITHUB_TOKEN"), repr=False)
    fcm_credentials_file: str = field(default_factory=lambda: _env("FCM_CREDENTIALS_FILE"))
    retention_days: int = field(default_factory=lambda: int(_env("RETENTION_DAYS") or 90))
    screenshots_per_view: int = field(default_factory=lambda: int(_env("SCREENSHOTS_PER_VIEW") or 20))
