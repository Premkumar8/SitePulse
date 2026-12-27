# Milestones

`[x]` implemented and verified, `[~]` in progress, `[!]` blocked by something outside the code, `[ ]` pending.
"Verified" names the proof. Nothing is ticked because a screen exists.

| # | Milestone | Status |
|---|---|---|
| 1 | Website Doctor | [x] |
| 2 | Visual inspector | [~] code tested, server update needed for images |
| 3 | Self-healing recovery | [!] code tested, needs a deployed backend and tokens |
| 4 | Cloud backend | [!] deployed on Vercel, needs its database and keys |
| 5 | Push notifications | [~] local alerts and backend polling work, Firebase project needed |
| 6–20 | AI agents, cloud providers, developer agent, guardians, BI, marketing, social, CRM, voice, premium, quality | [ ] |

## 1. Website Doctor
- [x] HTTP, HTTPS, DNS, redirect, expected text, error page, login page and response time checks (unit tests)
- [x] API checks: status, JSON, minimum records, required fields, speed (unit tests)
- [x] Acceptance: homepage 200 with backend 500 gives DEGRADED and opens an incident (`MonitoringFlowTest`)
- [x] Automatic retry. A phone without internet is not reported as an outage (unit tests)
- [x] Health score with a reason for each lost point. API weights are editable
- [x] Diagnosis that separates confirmed facts from possible causes
- [x] Incidents with a timeline. They close only after two passing checks
- [x] Uptime for 1, 7, 30 and 90 days, hidden until there are enough checks
- [x] All health states, including recovering, maintenance, stale data and monitoring unavailable
- [x] Checks editable per website, with a restaurant preset
- [x] Certificate expiry warning from 14 days before
- [x] Update from build 24, main screens, and a background check run by WorkManager on an Android 12 emulator (build 31)
- [~] Hourly timing on a real OnePlus 7 still needs watching, because OxygenOS limits background work
- [ ] Domain registration expiry (moved to milestone 10)

## 2. Visual inspector
- [x] Live inspection of amuthasurabirestaurant.in through the connector: PASS on `oneplus7`, 2026-12-27
- [x] App screens: start, screen sizes, history, findings, before/after slider, changes image, baseline approval (compiled, client tested; not yet used against a deployed backend)
- [x] Backend stores screenshots, baselines and change images, and keeps the newest 20 per view (backend tests)
- [x] Inspector: broken images, stuck loading, layout wider than the screen, error pages, blank screens (tested in Chromium)
- [x] Personal data masked before the screenshot (tested in Chromium)
- [x] Inspections after incidents, resolved incidents and recoveries, one at a time (backend tests)
- [!] Seeing images in the app: run visual-inspector/update-server.sh on the Oracle VM (tested against a simulated server) and connect the backend
- [ ] Inspection after a deployment (needs milestone 7)
- [ ] Missing product cards as a visual check. Today covered by the menu API checks and required text

## 3. Self-healing recovery
- [x] Uses the existing `ams-watch.yml`. No second workflow was created
- [x] Confirms the exact paused project, or asks you. Cooldown, daily limit, one attempt per incident, no duplicate runs, emergency stop, approvals, audit log, verification by API and page (backend tests with simulated Supabase and GitHub)
- [!] Real run: needs the backend deployed with `GITHUB_TOKEN` and `SUPABASE_TOKEN`. Production is never paused for a test, so use a separate test project

Note: `ams-watch.yml` already runs hourly by itself. The backend's value is reacting within minutes, asking for approval, and verifying the page.

## 4. Cloud backend
- [x] FastAPI service, persistent scheduler, incidents, retention, pairing, audit, quiet hours (66 tests, plus a real process started and paired locally)
- [x] Docker files and setup guide (the image itself has not been built: no Docker in the development environment)
- [x] Runs on Vercel with PostgreSQL and a 15-minute schedule (66 tests on both databases). Deployed: sitepulse-backend-alpha.vercel.app
- [!] First real run: needs a database connected in Vercel, `PAIRING_KEY` and `INSPECTOR_TOKEN`

## 5. Push notifications
- [x] Phone alerts for its own incidents, with a link to the incident, and a test button
- [x] Backend queue with severity, duplicate suppression and quiet hours. The phone collects it with each background check
- [x] Firebase sender on the backend (signature and message tested against a simulated Google server)
- [!] Real push: needs a Firebase project, `google-services.json` in the app build, and a test on your phone
- [ ] Notification centre and settings per website in the app

## Next task
Milestone 5: notification centre screen and per-website notification settings. Then milestone 6, starting with the rule-based assistant
that answers from real check results, before any AI provider is added.
