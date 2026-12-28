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
    # Read-only token, and the team id for accounts that belong to a team.
    vercel_token: str = field(default_factory=lambda: _env("VERCEL_READ_TOKEN"), repr=False)
    vercel_team: str = field(default_factory=lambda: _env("VERCEL_TEAM_ID"))
    # A Neon key can do more than read, so it is optional. The project id is filled in by the Vercel integration.
    neon_api_key: str = field(default_factory=lambda: _env("NEON_API_KEY"), repr=False)
    neon_project: str = field(default_factory=lambda: _env("NEON_PROJECT_ID"))
    # An Oracle user that may only inspect instances.
    oci_tenancy: str = field(default_factory=lambda: _env("OCI_TENANCY"))
    oci_user: str = field(default_factory=lambda: _env("OCI_USER"))
    oci_fingerprint: str = field(default_factory=lambda: _env("OCI_FINGERPRINT"))
    oci_key: str = field(default_factory=lambda: _env("OCI_PRIVATE_KEY"), repr=False)
    oci_region: str = field(default_factory=lambda: _env("OCI_REGION"))
    oci_compartment: str = field(default_factory=lambda: _env("OCI_COMPARTMENT"))
    # Social media. Without SOCIAL_PUBLISHING=on nothing is ever posted, whatever was approved.
    social_publishing: str = field(default_factory=lambda: _env("SOCIAL_PUBLISHING").lower())
    social_key: str = field(default_factory=lambda: _env("SOCIAL_KEY"), repr=False)
    public_url: str = field(default_factory=lambda: _env("PUBLIC_URL"))
    meta_id: str = field(default_factory=lambda: _env("META_APP_ID"))
    meta_secret: str = field(default_factory=lambda: _env("META_APP_SECRET"), repr=False)
    meta_version: str = field(default_factory=lambda: _env("META_API_VERSION") or "v27.0")
    linkedin_id: str = field(default_factory=lambda: _env("LINKEDIN_CLIENT_ID"))
    linkedin_secret: str = field(default_factory=lambda: _env("LINKEDIN_CLIENT_SECRET"), repr=False)
    linkedin_version: str = field(default_factory=lambda: _env("LINKEDIN_API_VERSION") or "202609")
    # Repositories shown in the app, and separately those the developer agent may prepare changes for.
    github_repos: str = field(default_factory=lambda: _env("GITHUB_REPOS"))
    developer_repos: str = field(default_factory=lambda: _env("DEVELOPER_REPOS"))
    ai_provider: str = field(default_factory=lambda: _env("AI_PROVIDER") or "openai")
    ai_base_url: str = field(default_factory=lambda: _env("AI_BASE_URL"))
    ai_key: str = field(default_factory=lambda: _env("AI_API_KEY"), repr=False)
    ai_model: str = field(default_factory=lambda: _env("AI_MODEL"))
    ai_daily_limit: int = field(default_factory=lambda: int(_env("AI_DAILY_LIMIT") or 100))
    fcm_credentials_file: str = field(default_factory=lambda: _env("FCM_CREDENTIALS_FILE"))
    # On Vercel there is no file to point to, so the same JSON can be pasted into this variable.
    fcm_credentials_json: str = field(default_factory=lambda: _env("FCM_CREDENTIALS_JSON"), repr=False)
    # Public identifiers of the Firebase project, sent to paired phones only.
    fcm_app_id: str = field(default_factory=lambda: _env("FCM_APP_ID"))
    fcm_api_key: str = field(default_factory=lambda: _env("FCM_API_KEY"))
    fcm_sender_id: str = field(default_factory=lambda: _env("FCM_SENDER_ID"))
    retention_days: int = field(default_factory=lambda: int(_env("RETENTION_DAYS") or 90))
    screenshots_per_view: int = field(default_factory=lambda: int(_env("SCREENSHOTS_PER_VIEW") or 8))
