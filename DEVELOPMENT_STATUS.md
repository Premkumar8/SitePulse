# Development status

Updated 2026-12-27. Branch `feature/milestones-core`, based on `main` + `feature/visual-inspector` + `docs/milestone-plan`.

## Audit of the starting point
- Newest release was build 24. `main`, not the default branch `phase-1`, had the newest merged code.
- Worked: website list, homepage checks, restaurant API checks, encrypted login vault, hourly job registration.
- Broken: a phone without signal marked every website as down. A slow menu was reported as "menu unavailable". The dashboard counted a website as up or down only by its last result, however old. Release tags all pointed to one old commit.
- Missing: incidents, score, diagnosis, uptime, editable checks, alerts, any backend.
- Placeholder: AI Agents. It says "Not connected" and is not counted as a feature.

## Waiting for you
1. Vercel project `sitepulse-backend`: connect a database, add `PAIRING_KEY` and `INSPECTOR_TOKEN`, redeploy (backend/README.md).
2. Oracle VM: run visual-inspector/update-server.sh (visual-inspector/README.md).
3. App: More > Cloud backend, connect with the `PAIRING_KEY`.
4. Later: `GITHUB_TOKEN` and `SUPABASE_TOKEN` for recovery, and a Firebase project for instant push.
5. Merge `feature/milestones-core` into `main`.
