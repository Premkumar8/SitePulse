# Development status

Updated 2026-12-27. Branch `feature/milestones-core`, based on `main` + `feature/visual-inspector` + `docs/milestone-plan`.

## Audit of the starting point
- Newest release was build 24. `main`, not the default branch `phase-1`, had the newest merged code.
- Worked: website list, homepage checks, restaurant API checks, encrypted login vault, hourly job registration.
- Broken: a phone without signal marked every website as down. A slow menu was reported as "menu unavailable". The dashboard counted a website as up or down only by its last result, however old. Release tags all pointed to one old commit.
- Missing: incidents, score, diagnosis, uptime, editable checks, alerts, any backend.
- Placeholder: AI Agents. It says "Not connected" and is not counted as a feature.

## Waiting for you
1. Merge `feature/milestones-core` into `main` after trying the APK.
2. Choose a server for the backend (backend/README.md). A different machine than the restaurant's is better.
3. Create the tokens listed in `backend/.env.example`, directly on that server.
4. Approve the inspector update on the Oracle VM (visual-inspector/README.md), which makes screenshots visible.
5. Create a Firebase project for instant push.
