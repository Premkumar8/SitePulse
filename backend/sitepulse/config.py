"""Settings come from the environment only. Nothing secret is stored in the repository or the APK."""

import os
from dataclasses import dataclass, field


def _env(name: str) -> str:
    return os.environ.get(name, "").strip()


@dataclass(frozen=True)
class Config:
    # A connected Vercel database sets DATABASE_URL or POSTGRES_URL by itself.
    database: str = field(default_factory=lambda: _env("DATABASE_URL") or _env("POSTGRES_URL") or _env("SITEPULSE_DB") or "sitepulse.db", repr=False)
    pairing_key: str = field(default_factory=lambda: _env("PAIRING_KEY"), repr=False)
    cron_secret: str = field(default_factory=lambda: _env("CRON_SECRET"), repr=False)
    inspector_url: str = field(default_factory=lambda: _env("INSPECTOR_URL"))
    inspector_token: str = field(default_factory=lambda: _env("INSPECTOR_TOKEN"), repr=False)
    supabase_token: str = field(default_factory=lambda: _env("SUPABASE_TOKEN"), repr=False)
    github_token: str = field(default_factory=lambda: _env("GITHUB_TOKEN"), repr=False)
    ai_provider: str = field(default_factory=lambda: _env("AI_PROVIDER") or "openai")
    ai_base_url: str = field(default_factory=lambda: _env("AI_BASE_URL"))
    ai_key: str = field(default_factory=lambda: _env("AI_API_KEY"), repr=False)
    ai_model: str = field(default_factory=lambda: _env("AI_MODEL"))
    ai_daily_limit: int = field(default_factory=lambda: int(_env("AI_DAILY_LIMIT") or 100))
    fcm_credentials_file: str = field(default_factory=lambda: _env("FCM_CREDENTIALS_FILE"))
    retention_days: int = field(default_factory=lambda: int(_env("RETENTION_DAYS") or 90))
    screenshots_per_view: int = field(default_factory=lambda: int(_env("SCREENSHOTS_PER_VIEW") or 8))
