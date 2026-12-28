# Development status

Updated 2026-12-28. Branch `feature/reliable-alerts` (pre-releases), based on `feature/milestones-core`, which is based on `main` + `feature/visual-inspector` + `docs/milestone-plan`.

## Audit of the starting point
- Newest release was build 24. `main`, not the default branch `phase-1`, had the newest merged code.
- Worked: website list, homepage checks, restaurant API checks, encrypted login vault, hourly job registration.
- Broken: a phone without signal marked every website as down. A slow menu was reported as "menu unavailable". The dashboard counted a website as up or down only by its last result, however old. Release tags all pointed to one old commit.
- Missing: incidents, score, diagnosis, uptime, editable checks, alerts, any backend.
- Placeholder: AI Agents. It says "Not connected" and is not counted as a feature.

## Production backend
- Vercel production was deployed with commit `cc01dfd` (`dpl_5CNJYkgMDfgxkzuuFUzaWBPdujPH`) on 28 December 2026. Later that day the owner configured Firebase there. **Do not replace those settings.**
- Older versions to go back to: `dpl_APtDrJAJe4HZjqQ4HDmuBNutTb1q` (`d9f477d`), `dpl_6yA7YpsjBFH5stTXzpRhw6RddMfE` (`4a5ea1a`). Both do not know the Firebase settings that were added later.
- Not deployed: social media, time machine and update comparison on the backend, build logs, domains, repository details, file list. The app says that the backend is older. The time machine uses the phone's own checks until then.

## Waiting for you
1. Agreement to deploy the new backend part. It adds no setting that is required, and publishing stays off.
2. Read-only tokens for Vercel, Supabase and private GitHub repositories, an AI provider, all optional and entered in Vercel.
3. Meta and LinkedIn developer apps (docs/SOCIAL_SETUP.md), and reviews by Meta for other people's view of the posts.
4. Approval to update the visual inspector on the VM, for the product check.
5. Merge into `main`.
6. Deferred by you: test on the OnePlus 7, language review, watchdog interval.
