> Earlier plan, kept for its detailed requirements. Current status is in [MILESTONES.md](../MILESTONES.md), which uses the newer 20-milestone numbering.

# Site Pulse — milestone plan and requirements

Status as of 2026-12-27. Source: the Site Pulse specification (Sections 1–34) and the milestone list in its Section 26.

Status key: **Done** (merged, tested in CI) · **Partial** (merged, some requirements open) · **Not started** · **Blocked** (needs your account, approval or a host).

## Overview

| # | Milestone | Status |
|---|---|---|
| 1 | Website Doctor | Partial |
| 2 | Visual Website Inspector | Blocked (needs a server host and approval) |
| 3 | Self-Healing Cloud Agent | Not started |
| 4 | Cloud backend and notifications | Blocked (needs Oracle/host, Firebase account) |
| 5 | AI assistant | Not started |
| 6 | Advanced agents | Not started |
| 7 | Premium experience | Not started |
| — | AI marketing and business growth (Sections 29–34) | Not scheduled by the spec; proposed as Track M below |

Ground rules for every milestone (from Sections 1, 24, 27, 28):
- Work on feature branches; merge to `main` through a pull request, only after your confirmation.
- No secrets in the repo, the APK or chat. Credentials are entered by you, on the server or in GitHub secrets.
- Preserve the vault, biometric lock, saved websites, dashboard and existing workflows.
- Preserve the package name and signing key. Version code increases with every release.
- Every release: tests pass in CI, signed APK built, release notes, download verified.
- No production changes (sites, databases, workflows, DNS, billing) without explicit approval.

---

## Milestone 1 — Website Doctor

**Goal:** a site is only "healthy" when its real functionality works, not when the homepage returns HTTP 200.

Requirements:
- [x] Structured HTTP checks: status, redirect validation, response time, content type, empty responses, expected text, error pages, login redirects (4.1)
- [x] API checks: method, expected status, JSON structure, required fields, minimum record count, timeout (4.2)
- [x] Never show raw backend errors, tokens or database passwords in notifications (4.2)
- [x] Restaurant profile for Amutha Surabi; homepage OK + menu APIs failing = DEGRADED (4.3)
- [x] Health states: HEALTHY, DEGRADED, DOWN, SLOW, AUTH_REQUIRED (4.5). Not yet: CHECKING, RECOVERING, MAINTENANCE, MONITORING UNAVAILABLE, STALE DATA
- [ ] Health score 0–100 with reasons for every deduction, configurable weights, unconfigured components not counted as healthy (4.6)
- [ ] Diagnosis engine that separates confirmed from suspected causes and records incident title, severity, time detected and status (4.4)
- [x] Hourly background checks scheduled with WorkManager, no duplicate jobs (Section 1, 5.5)
- [~] Website Doctor card on the site screen (done). Dashboard snapshot still shows plain HTTP results (Section 12)
- [ ] Per-site profiles editable in the app; Amutha profile is currently hard-coded (Section 3)
- [x] Automated tests: restaurant scenarios, empty menu, HTML instead of JSON, invalid JSON, missing fields, 500 homepage, login redirect (Section 25, items 2–5)
- [ ] Automated tests: DNS failure, TLS error, timeout, expired token (items 6–8)
- [ ] Phone test: install the signed APK and check on device (Section 26 deliverables)

Acceptance test: the Amutha Surabi scenario must show `DEGRADED — Restaurant menu unavailable`. **Passed in unit tests.** Not yet verified on a phone.

Open items: health score; diagnosis engine; state label on the list ("Offline" shows for DEGRADED); dashboard headline; configurable profiles.

---

## Milestone 2 — Visual Website Inspector

**Goal:** detect when a page looks broken even though the server responds.

Requirements:
- Cloud browser worker using Playwright and Chromium, separate from the phone app (5)
- Desktop, tablet and mobile profiles: 390×844, 768×1024, 1440×900, OnePlus 7 viewport; configurable (5)
- Per-check steps: clean browser context, wait for content, screenshot, console errors, failed first-party API and critical resource requests, required elements, baseline comparison, report (5.1)
- Storage of sanitised screenshots with retention limits; redaction of personal data (5.1, 5.6)
- Visual error detection: blank screens, missing product cards or menu, missing images, broken navigation, unexpected login pages, stuck spinners, overlapping text, off-screen content, broken mobile layout, invisible buttons, server error messages, crashed pages, failed critical JavaScript, missing sections, branding changes (5.2)
- Deterministic checks first; image comparison (OpenCV or pixel comparison) next; vision AI only for ambiguous cases and never with private screenshots without permission (5.2, 5.6)
- Ignored dynamic regions, user-defined ignore regions, manual baseline approval; a failed or incomplete page can never become the baseline (5.3)
- Restaurant visual inspection: name visible, categories, item cards, language selector, no error text, usable on mobile. No orders or customer data submitted (5.4)
- Schedule: visual check every 6 hours, plus after incidents, deployments and recoveries (5.5)
- Android screens: current, previous and baseline screenshots, difference image, side-by-side, before/after slider, changed-region highlights, history (5.1)
- Tests: blank screenshot, missing critical content, legitimate redesign, screenshot privacy filtering (Section 25, items 20–22, 28)

Blockers: a server to run the worker (Oracle Cloud or another host) and your approval for it.

---

## Milestone 3 — Self-Healing Cloud Agent

**Goal:** when the restaurant database is paused, recover it safely, then verify the menu works.

Requirements:
- Integrate with the existing `ams-watch.yml` workflow in `eaglegroupit-lgtm/AM`. No competing workflow (6.1)
- Use the existing `AMS_SUPABASE_TOKEN` secret through GitHub's approved execution path. Never read secret values (6.1)
- Confirm project status through Supabase's management API. A connection error or HTTP 500 alone never means "paused" (4.4)
- Confirm the exact project reference and name before any action (6.2 step 6)
- The 20-step recovery sequence in Section 6.2: failure recorded, retry, network check, cloud confirmation, status check, recovery lock, one trigger of the approved workflow, status RECOVERING, bounded polling, API verification, visual check, customer-visible menu check, resolve, release lock, notify
- Safety: idempotent actions, recovery lock, cooldowns, retry limits, per-site permissions, max two automatic attempts per project per day, one resume request per incident, duplicate suppression, escalation, audit trail, emergency disable switch, manual approval queue (6.3)
- Automation levels 0–3; new sites default to Level 0, monitoring only (6.4)
- Always require approval: delete or reset databases, restore backups, change schemas, delete data or cloud resources, rotate production credentials, change production variables or DNS, change firewall or security settings, deploy unreviewed code, permanent infrastructure changes (6.5)
- Approval queue, recovery history and audit logs in the app (Section 6, Milestone 3)
- Tests: paused project, healthy project with broken app, wrong project reference, missing or expired token, insufficient permissions, successful and failed recovery, duplicate prevention, cooldown (Section 25, items 10–19). Use mocks and a staging project; never pause production to test (Section 25)

Blockers: the rotated Supabase credentials (see Pending actions), and your approval of the automation level for the restaurant project.

---

## Milestone 4 — Cloud backend and notifications

**Goal:** monitoring and recovery keep running when the laptop, phone or the monitored database is off.

Requirements:
- Separate backend, independent of the restaurant's database: FastAPI (or a justified alternative), PostgreSQL or SQLite, persistent scheduler, workers, REST API, real-time updates, Docker and Docker Compose (10)
- Structure: app/api, agents, providers (supabase, github, vercel, oracle, ollama, cloud_ai), monitoring, notifications, recovery, security, storage, scheduler, models, services, tests (10)
- Persistent storage for users, websites, profiles, checks, results, incidents, recovery actions, agent configs, screenshots, baselines, notifications, deployments, audit logs, approvals, schedules (10)
- Migrations, retention rules, backup procedure (10)
- Duplicate jobs prevented after restart (10)
- Heartbeat endpoint and an independent fallback that detects the backend being offline (10)
- Oracle Cloud preferred if it has resources, with approval (10)
- Firebase Cloud Messaging: notifications generated by the backend and delivered to the phone (11)
- Notification types: website down/recovered, API unavailable, database paused, recovery started/succeeded/failed, visual problem, deployment failed, SSL and credential expiry, quota warning, backup failed, approval required (11)
- Severity levels: Critical, High, Warning, Informational, Resolved (11)
- Preferences, quiet hours, duplicate suppression, per-site settings, test button, deep links to incidents, no sensitive text on the lock screen (11)
- WorkManager checks continue as a supplementary feature (11)
- Do not claim push works until delivery is tested on a registered device (11)
- Security: HTTPS only, rate limiting, input validation, SSRF protection, redirect validation, least-privilege provider auth, revocable devices, secure deep links, audit records, redacted logs (24)

Blockers: a host (Oracle Cloud), a Firebase project (you create it, and I'll never see the server key), and a device to test push.

---

## Milestone 5 — AI assistant

**Goal:** ask questions in plain language, with answers based on real checks.

Requirements:
- Provider gateway: local Ollama via a private connection (Tailscale or an authenticated gateway, never a public port), a configurable cloud provider (Gemini, OpenAI, Anthropic or compatible), and a deterministic rule-based mode (9)
- Ollama models on the laptop: qwen3:4b-instruct, qwen2.5:3b, qwen2.5-coder:3b, qwen2.5-coder:1.5b (9)
- Provider limits: request limits, token reporting, monthly spending cap, timeouts, graceful failure, redaction (9)
- No paid AI activated automatically. Monitoring keeps working when every AI provider is down (9)
- Chat with history, suggested prompts, quick actions, streaming where supported, result cards, clickable incidents, confirmation dialogs, cancel button (8)
- Structured tool calls with schema validation, auth, authorisation, scope checks, timeouts and audit logs: list_websites, check_website, check_all_websites, inspect_api, get_database_status, get_workflow_status, get_deployment_history, capture_screenshot, compare_screenshots, diagnose_incident, request_recovery, approve_recovery, verify_recovery, generate_daily_report, get_agent_activity (8)
- The model never runs arbitrary shell commands or cloud API calls. Website content, logs and screenshots are untrusted and cannot authorise actions (8, 24)
- The assistant explains which real checks it ran, and never claims a fix without verification (8)
- Agent Control Center: agent cards with status, last run, next run, success rate, incidents, permission level, enable/disable, "Not configured" states, emergency stop (7)
- Voice assistant in English and Tamil, with confirmation before sensitive commands and no continuous microphone recording (18)
- Tests: AI provider unavailable, prompt injection from page content, unauthorised action (Section 25, items 26–27)

Blockers: an Ollama host reachable through Tailscale, and a cloud AI key stored only on the backend, if you want one.

---

## Milestone 6 — Advanced agents

Requirements:
- **AI Developer (14):** a GitHub App where possible; validate access, inspect files, plan, branch, change, run tests and build, preview, before and after screenshots, pull request, wait for approval. Never modify production directly. Mobile review: diff, test results, explanation, preview, approve, reject, request changes
- **Business Intelligence (15):** read-only, aggregated metrics for Amutha Surabi, LeadAI / Swamy Jewellery, Eagle Distribution, Kovai ERP, Renovate AI India. Only metrics backed by real authorised data. No customer records sent to an AI provider without permission
- **Cloud Cost Guardian (16):** official usage APIs for Oracle, Supabase, Vercel, GitHub Actions, AI providers. Alerts at 50/75/90/100%. Recommendations only. Never buys, upgrades, deletes or downgrades. Unavailable metrics shown honestly
- **Security and Backup Guardian (17):** SSL and domain expiry, backup age and status, token expiry, Dependabot alerts, unexpected production deployments. Reminders at 30, 14, 7, 3 and 1 day before expiry. Backup verification, never overwrite or restore production data
- **Deployment Guardian (20):** GitHub and Vercel deployment tracking, build failures, previous healthy version. Post-deploy checks: homepage, APIs, mobile screenshots, comparison, journeys, performance. Recommends rollback; never rolls back without an approved policy
- **Performance Agent (21):** Lighthouse or PageSpeed where available. LCP, CLS, INP, TTFB, FCP, bundle size, image weight, API time. Lab data kept separate from real-user data. Before/after comparisons, honest impact estimates
- **Customer Journey Testing (22):** configurable Playwright journeys (restaurant, jewellery, ERP read-only). No orders, enquiries, payments or messages submitted. Dedicated test accounts only. Recorded steps, screenshots, failure evidence, history
- **Morning Briefing (19):** 8:00 AM local default, configurable. Totals, outages, recoveries, failed deployments, database status, slowest sites, SSL and cloud warnings, pending approvals, backups, business summary. Weekly and monthly reports, PDF export. Deterministic summary when AI is unavailable

Tests: Section 25 items 27–30 and the journey and report tests.

---

## Milestone 7 — Premium experience

Requirements:
- Website digital twin: dependency map of website, frontend, backend, database, hosting, GitHub, external services; grouped incidents (23.1)
- Incident Time Machine: status, screenshot, deployment, API, database, changes and recovery at any chosen time (23.2)
- AI Incident Memory: store verified causes and fixes; show similar incidents; never apply an old fix without checking the current situation matches (23.3)
- Smart maintenance mode: collect data, suppress expected outages, remind if still down after the window (23.4)
- Android home-screen widget: totals, healthy and failed counts, last check, active incidents, refresh; small and large sizes (23.5)
- "Check Everything" one-tap diagnosis, without sensitive changes (23.6)
- Performance optimisation, accessibility improvements (Section 26)
- Final security review, complete documentation, stable production release (26)
- Dashboard redesign per Section 12 and website details screen per Section 13 (tabs: Overview, Performance, APIs, Visual, Infrastructure, Incidents, AI Diagnosis, Settings). Uptime shown only from real data. "Insufficient history" when data is short (13)
- Agent Control Center and AI Chat UI (7, 8) finished here if not earlier

---

## Track M — AI marketing and business growth (Sections 29–34)

The specification does not place these in the seven milestones. Proposed scope, to be approved before work starts:
- Business profiles for the eleven businesses in Section 30, each with its own data and social accounts, never mixed
- Social account connections through official OAuth only: Facebook Pages, Instagram, LinkedIn first (31). Other platforms follow their API approval status
- Where direct publishing is unavailable: generate content, download media, copy caption and hashtags, share sheet, mark as manually published (31)
- Content generation for the platforms in Section 33, with three variations (professional, creative, short), per-platform adaptation, and accessibility text
- Multilingual output: English, Tamil, Tanglish, Hindi, Italian (34)
- Marketing agents 13–28 (Sections 29, 32): AI Marketing Manager, Social Media Manager, Ads Creator (no spending without approval), Content Writer, Graphic Design, Video and Reels, SEO, App Marketing, Customer Engagement, Lead Generation, Analytics, Competitor Research, Campaign Automation, Festivals and Seasons, Brand Identity, Local Business

Blockers: Facebook, Instagram and LinkedIn developer app registration, business verification and API review. These can take weeks and are outside my control.

---

## Pending actions (yours)

1. Rotate the Supabase database password, JWT secret, service-role and secret keys, and publishable keys that were pasted in chat. Update any Vercel environment variables that use them.
2. Decide on the Vercel plan: Pro, or keep deploying from your PC.
3. Firebase rules for the Eagle Distribution dashboard: require sign-in and remove the public-read setting. Replace the logins in `web-dashboard/README.md`.
4. Choose a host for the Visual Inspector and backend (Oracle Cloud or another), and approve it.
5. Create the Firebase project and tell me when it's ready. Don't paste its server key in chat.
6. Confirm whether `main` should keep publishing a prerelease on every push.

## Test coverage map (Section 25)

| Scenario | Milestone | Status |
|---|---|---|
| Healthy website | 1 | Done |
| Homepage 200, backend 500 | 1 | Done |
| Homepage 200, empty menu | 1 | Done |
| Unexpected HTML from API | 1 | Done |
| Invalid JSON | 1 | Done |
| DNS failure, TLS error, timeout | 1 | Open |
| Local mobile internet failure | 4 | Open |
| Paused Supabase project | 3 | Open |
| Healthy project, broken app | 3 | Open |
| Wrong project reference | 3 | Open |
| Missing, expired or under-scoped token | 3 | Open |
| Successful and failed recovery | 3 | Open |
| Duplicate recovery prevention, cooldown | 3 | Open |
| Blank screenshot, missing content | 2 | Open |
| Legitimate redesign | 2 | Open |
| Notification duplicate suppression | 4 | Open |
| Background scheduling | 1 | Partial (scheduling built, not tested on device) |
| Backend restart and persistence | 4 | Open |
| AI provider unavailable | 5 | Open |
| Unauthorised cloud action | 3 | Open |
| Screenshot privacy filtering | 2 | Open |
| Migration of existing user data | 1 | Open |
| Upgrade from the current signed APK | 1 | Open (test on device) |
