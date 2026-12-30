# Development status

Updated 2026-12-30. `main` holds the stable release build 85 (Android part only, backend files there are older). Branch `feature/reliable-alerts` (pre-releases), based on `feature/milestones-core`, which is based on `main` + `feature/visual-inspector` + `docs/milestone-plan`.

## Audit of the starting point
- Newest release was build 24. `main`, not the default branch `phase-1`, had the newest merged code.
- Worked: website list, homepage checks, restaurant API checks, encrypted login vault, hourly job registration.
- Broken: a phone without signal marked every website as down. A slow menu was reported as "menu unavailable". The dashboard counted a website as up or down only by its last result, however old. Release tags all pointed to one old commit.
- Missing: incidents, score, diagnosis, uptime, editable checks, alerts, any backend.
- Placeholder: AI Agents. It says "Not connected" and is not counted as a feature.

## Production backend
- **Do not deploy from this repository.** Production runs a private build that this repository does not contain.
- Since 30 December 2026, 00:25 UTC: `dpl_43pvGjwF6PsyF7mSpURzb2tfYHH9`, the private build merged with commit `0b5d5c3`. Every file was compared by fingerprint with the tested version. The first scheduled run reached 13 of 13 websites without an error, and the settings are unchanged.
- To go back: `dpl_EgiDqytUzMPWoS1ZeVKmKaz3GHcZ`.
- **Look at what production runs before every deployment.** More than one tool deploys there.

## Waiting for you
1. After the first approved post: check that it shows as queued, and as published only after its time.
2. Read-only GitHub token (Actions, Contents, Dependabot alerts, Deployments, Pull requests) and a Supabase token with "Project settings: Read". No Vercel token is needed.
3. Settings > Actions > General > "Allow GitHub Actions to create and approve pull requests".
4. Separate approval: visual inspector on the shared server.
5. One phone session (TESTING.md) and the language review (docs/LANGUAGE_REVIEW.md).
6. Meta: blocked, no access at present.
