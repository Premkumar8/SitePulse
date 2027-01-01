# Architecture

    Android app ── own checks ──────────────> websites
        │ HTTPS, device token
        v
    Backend (FastAPI, Vercel) ── checks ────> websites
        ├── inspector token ──> Visual inspector (Chromium, Oracle VM)
        ├── read only ────────> Supabase project status
        └── start one workflow ─> GitHub Actions: ams-watch.yml ──> resumes the paused project

- **The app works alone.** Without a backend it checks websites, keeps incidents and alerts. The backend adds monitoring while the phone is off, screenshots and recovery.
- **No provider secret is in the APK.** The phone holds one revocable device token, encrypted with the Android keystore.
- **The backend cannot change a database.** Its only action is starting a workflow that checks everything again itself.
- **The rules exist twice**, in `WebsiteDoctor.kt` and `backend/sitepulse/doctor.py`. Change both, with their tests.

| Folder | Content |
|---|---|
| `app/.../data` | Checks, incidents, uptime, storage, backend client. No Compose code |
| `app/.../creative` | Ad and PDF drawing, sharing |
| `app/.../ui` | Compose screens |
| `app/.../work` | WorkManager and notifications |
| `backend/sitepulse` | `monitor` (scheduler), `recovery` (policy), `visual`, `notify`, `api` |
| `visual-inspector` | Browser service with the MCP connector and the screenshot API |

Saved data keeps the keys of earlier builds: sites, history, reports and the vault survive an update.
