# Development status

Updated 2026-12-28. Branch `feature/reliable-alerts` (build 58, pre-release), based on `feature/milestones-core`, which is based on `main` + `feature/visual-inspector` + `docs/milestone-plan`.

## Audit of the starting point
- Newest release was build 24. `main`, not the default branch `phase-1`, had the newest merged code.
- Worked: website list, homepage checks, restaurant API checks, encrypted login vault, hourly job registration.
- Broken: a phone without signal marked every website as down. A slow menu was reported as "menu unavailable". The dashboard counted a website as up or down only by its last result, however old. Release tags all pointed to one old commit.
- Missing: incidents, score, diagnosis, uptime, editable checks, alerts, any backend.
- Placeholder: AI Agents. It says "Not connected" and is not counted as a feature.

## Waiting for you
1. Closed-app test on the OnePlus 7 (TESTING.md).
2. The backend was updated on 28 December 2026 with his approval: Vercel production runs commit `d9f477d` (deployment `dpl_APtDrJAJe4HZjqQ4HDmuBNutTb1q`). To go back, use `dpl_6yA7YpsjBFH5stTXzpRhw6RddMfE` (commit `4a5ea1a`); the database structure is the same. Cloud accounts, deployment checks, AI developer and push wait for the settings below.
3. Optional and free: Firebase project (docs/PUSH_SETUP.md).
4. Optional: read-only tokens for Vercel, Supabase and private GitHub repositories, and an AI provider, entered in Vercel.
5. Optional: approval to update the visual inspector on the VM, for the product check.
6. Meta and LinkedIn developer accounts and reviews, for posting.
7. Postponed by you: the watchdog interval.
8. Merge into `main`.
