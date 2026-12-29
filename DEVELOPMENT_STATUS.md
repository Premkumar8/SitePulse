# Development status

Updated 2026-12-29. `main` holds the first stable release (build 75). Branch `feature/reliable-alerts` (pre-releases), based on `feature/milestones-core`, which is based on `main` + `feature/visual-inspector` + `docs/milestone-plan`.

## Audit of the starting point
- Newest release was build 24. `main`, not the default branch `phase-1`, had the newest merged code.
- Worked: website list, homepage checks, restaurant API checks, encrypted login vault, hourly job registration.
- Broken: a phone without signal marked every website as down. A slow menu was reported as "menu unavailable". The dashboard counted a website as up or down only by its last result, however old. Release tags all pointed to one old commit.
- Missing: incidents, score, diagnosis, uptime, editable checks, alerts, any backend.
- Placeholder: AI Agents. It says "Not connected" and is not counted as a feature.

## Production backend
- **Do not deploy from this repository.** Since 29 December 2026, 20:23, production runs a private build (`dpl_EgiDqytUzMPWoS1ZeVKmKaz3GHcZ`) that this repository does not contain.
- Compared by file fingerprints: it equals commit `f5f945b` except for `api.py`, `social.py`, `pyproject.toml` and added private files. Changes made here since then are in other files, apart from two lines in `api.py`. The private build has to be merged and tested outside this public repository first.
- Firebase, database and monitoring settings are unchanged. 13 of 13 websites answered at the check of 21:03.
- **Look at what production runs before every deployment.** More than one tool deploys there.

## Waiting for you
1. Approval to deploy the backend. The private build was merged and tested outside this repository (122 passed, simulated scheduling service).
2. Read-only GitHub token (Actions, Contents, Dependabot alerts, Deployments, Pull requests) and a Supabase token with "Project settings: Read". No Vercel token is needed.
3. Settings > Actions > General > "Allow GitHub Actions to create and approve pull requests".
4. Separate approvals: backend deployment, visual inspector on the shared server, merge into `main`.
5. One phone session (TESTING.md) and the language review (docs/LANGUAGE_REVIEW.md).
6. Meta: blocked, no access at present.
