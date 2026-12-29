# Development status

Updated 2026-12-28. Branch `feature/reliable-alerts` (pre-releases), based on `feature/milestones-core`, which is based on `main` + `feature/visual-inspector` + `docs/milestone-plan`.

## Audit of the starting point
- Newest release was build 24. `main`, not the default branch `phase-1`, had the newest merged code.
- Worked: website list, homepage checks, restaurant API checks, encrypted login vault, hourly job registration.
- Broken: a phone without signal marked every website as down. A slow menu was reported as "menu unavailable". The dashboard counted a website as up or down only by its last result, however old. Release tags all pointed to one old commit.
- Missing: incidents, score, diagnosis, uptime, editable checks, alerts, any backend.
- Placeholder: AI Agents. It says "Not connected" and is not counted as a feature.

## Production backend
- Runs commit `f5f945b` (`dpl_24X3gDiaotinbw3GwUsGRx3ngqik`) since 28 December 2026, 23:23. Approved by the owner. No setting was changed, Firebase stays as the owner configured it.
- Version before: `dpl_7JrmLrQr9qov1Y7ni2wb5RWxzaLp` (`810eb2e`, deployed outside this work at 19:16). It has the Firebase settings, so it is the one to go back to. An older post record is carried over, a return to the old version would not show posts written since.
- Social publishing is off: `SOCIAL_PUBLISHING` and the network settings do not exist on Vercel.
- **Look at what production runs before every deployment.** More than one tool deploys there.

## Waiting for you
1. Read-only tokens for Vercel, Supabase and private GitHub repositories, an AI provider, all optional and entered in Vercel.
2. Meta and LinkedIn developer apps (docs/SOCIAL_SETUP.md). Your own accounts need no review by Meta.
3. Approval to update the visual inspector on the VM, for the product check.
4. A login for the Eagle Distribution app (SECURITY_SETUP.md there, steps 2 to 4), for milestone 11.
5. Deferred by you: test on the OnePlus 7, watchdog interval.
