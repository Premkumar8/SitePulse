# Development status

Updated 2026-12-28. Branch `feature/milestones-core`, based on `main` + `feature/visual-inspector` + `docs/milestone-plan`.

## Audit of the starting point
- Newest release was build 24. `main`, not the default branch `phase-1`, had the newest merged code.
- Worked: website list, homepage checks, restaurant API checks, encrypted login vault, hourly job registration.
- Broken: a phone without signal marked every website as down. A slow menu was reported as "menu unavailable". The dashboard counted a website as up or down only by its last result, however old. Release tags all pointed to one old commit.
- Missing: incidents, score, diagnosis, uptime, editable checks, alerts, any backend.
- Placeholder: AI Agents. It says "Not connected" and is not counted as a feature.

## Waiting for you
1. Postponed by you: the watchdog. it runs every 4 to 8 hours instead of hourly (MILESTONES.md, milestone 3).
2. Marketing: enter your business name and phone, and the real features of the Jewellery CRM, ERP and AI products.
3. Firebase project, for instant push.
4. Optional: an AI provider key, and read-only tokens for Vercel, Supabase and private GitHub repositories, entered in Vercel.
5. Merge `feature/milestones-core` into `main`.
