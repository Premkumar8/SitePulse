# Milestones

`[x]` implemented and verified, `[~]` in progress, `[!]` blocked by something outside the code, `[ ]` pending.
"Verified" names the proof. Nothing is ticked because a screen exists. 21 of 30 are ticked.

| # | Milestone | Status |
|---|---|---|
| 1 | Website Doctor | [x] |
| 2 | Visual inspector | [~] live. A check with a required word passed on the live server on 29 December 2026. The count of products is proven in a separate container with 1 GB of memory, asked by the real backend code on real pages (30 December 2026), but not on the server yet. The update itself was practised on a throwaway machine with a simulated restaurant (31 December 2026): it refuses to start if something is wrong, and goes back to exactly the old files if something fails. [!] The server also hosts a restaurant, so the update needs the owner's separate approval |
| 3 | Self-healing recovery | [x] through `ams-watch.yml`. Direct recovery by the backend stays off on purpose |
| 4 | Cloud backend | [x] live on Vercel with Neon, phone paired (reported by the owner, 2026-12-27) |
| 5 | Notifications | [x] closed-app alerts proven on an Android 12 emulator, last with the published APK of build 85 (31 of 31, 30 December 2026). Firebase is configured on production (owner's report, 28 December 2026: validate-only 200, paired config 200, unpaired 401). **Real push on a OnePlus 7 with Android 12**, reported by the owner on 31 December 2026, 13:33 CET: published build 85 (checksum compared), app closed, phone locked. The app recorded "Arrived by itself (instant push)", less than a minute after the backend sent it |
| 6 | AI agent control center | [x] every sentence of the plan is understood, answers can be read aloud. The AI provider is optional. Local Qwen passed two router checks (owner's report), no cloud AI is configured |
| 7 | Cloud provider management | [~] Vercel with domains and build logs, GitHub with pull requests, releases and package alerts, Supabase, Oracle. GitHub also tested against the real GitHub, read-only (30 December 2026). The phone watches the public repository of this app every 3 hours without a token. Needs read-only tokens for the other providers |
| 8 | AI developer agent | [x] works without a key: an open model on GitHub suggested a real change, the tests ran, a wrong approval was refused, the right one created the branch, and the owner opened pull request #2 (29 December 2026). GitHub does not let the workflow open it, so that click stays with the owner. The way through the backend for other repositories is optional and needs a provider and a GitHub token |
| 9 | Performance and deployment guardians | [~] page speed, Google Lighthouse on request, problems shortly after an update. The deployment guardian accepts a Vercel project or a GitHub repository, so a read-only GitHub token is enough (deployed on 30 December 2026). Tried read-only on real deployment records of a public repository that belongs to somebody else, with a practice page: it judged each deployment once and reported only the bad page. Not yet used for an own project. [!] Needs that token and a repository whose host registers its deployments on GitHub. This one has none |
| 10 | Security, backup and cost guardians | [~] certificates, domains, app backup, security check, free limits. Reminders before the backend's GitHub token ends (simulated, deployed on 30 December 2026). Neon is measured, the others are entered by hand. Spending is not read by the app. Looked up on 31 December 2026: the connected Vercel account is on the free Hobby plan and has no billing records for December; this public repository uses free build machines |
| 11 | Business intelligence | [x] leads, sales, open invoices and stock from CSV files, a sales export at a web address, and the Eagle Distribution app. The owner connected its real database on the OnePlus 7 on 29 December 2026 and saw his open invoices. |
| 12 | Marketing studio | [x] catalogue, campaigns, designer, calendar, leads and campaign analytics. Social accounts are milestone 14 |
| 13 | Advertisement generator | [x] pictures, PDF and silent video |
| 14 | Social media | [~] accounts, drafts, preview, approval one post at a time, scheduling, sending and numbers are written and tested with simulated networks. Posts can be written from one sentence with your own AI account. A separate private build with a scheduling service runs in production and is not in this repository. It was merged with this code and deployed on 30 December 2026. Stopping a queued post and "published" only after confirmation are tested with a simulated service, not yet with a real post. [!] Meta: no access |
| 15 | One-tap campaign | [x] English, Tamil, Tanglish, Hindi and Italian |
| 16 | Leads and quotations | [x] |
| 17 | Business opportunity agent | [x] ideas compared with your software, your leads and counts of businesses, each reason marked as measured, own data or estimate |
| 18 | Voice and briefing | [~] English and Tamil commands, reading aloud, briefing with archive and PDF. On a real OnePlus 7 with build 85 (31 December 2026) the owner confirmed that English and Tamil speech is recognised, and the English answer to "what is my profit" was seen on the screen. With a simulated speech app both microphones ask for the right language, wait for a tap before anything runs, and accept a cancelled recording (emulator, build 85). Open: hearing an answer read aloud, and the exact Tamil answer |
| 19 | Premium features | [x] all 15 features exist, including time machine, dependency map and demo recording. Before and after pictures were not tried with real pictures |
| 20 | Production quality | [~] texts in Tamil and Italian reviewed on 29 December 2026, wrong words corrected, not by a native speaker. Merged into `main` on 29 December 2026 after 74 passed checks on an Android emulator (build 70, updated from build 24). Builds of `main` are stable releases. Android part of My business merged on 30 December 2026 (build 85, all three emulator runs green: 74, 56 and 31 checks). Each build checks that the oldest supported Android knows every function. On the OnePlus 7 build 85 starts and kept its pairing and websites (owner, 31 December 2026). About 160 texts of My business were added in Tamil and Italian after build 85 (next version, not checked by a native speaker). Open: the rest of the phone session in TESTING.md and a native speaker |
| 21 | My Company | [x] editable profile with checks of GSTIN, PAN, IFSC and UPI, empty fields are never printed or invented (unit tests). Logo and signature chosen in Android's own picker and printed in the PDF (emulator). The owner enters the real details |
| 22 | Clients | [x] leads become clients without losing the enquiry, timeline, contacts, software, websites, balances (unit tests). A document chosen in Android's file picker, shared, and stored encrypted (emulator) |
| 23 | Invoices and receipts | [x] accepted quotation to numbered PDF invoice and receipt, discounts, optional GST, due dates, sharing, frozen and sealed when issued (3000 random invoices, drawn pages, emulator) |
| 24 | Payments | [~] UPI code read back by a decoder, part payments, advances, refunds, references, no automatic "paid" (400 random bookings, emulator without a UPI app). On the OnePlus 7 Android finds an app for UPI links (31 December 2026). A simulated UPI app received the exact amount, UPI ID and invoice number, and its false claim of success booked nothing (emulator, build 85). Open: a real UPI app reading the code |
| 25 | Recurring bills | [x] drafts and reminders without duplicates (unit tests). On an emulator with its date moved to January and February: a reminder with the app closed, one draft for each month |
| 26 | Projects | [x] projects, tasks, deadlines, delivery, progress (unit tests, emulator) |
| 27 | Support | [x] tickets with client, site, priority and history (unit tests, emulator) |
| 28 | Business dashboard | [x] revenue, open money, expenses and profit for each period and currency, CSV exports (unit tests, emulator) |
| 29 | Business helpers | [x] seven helpers write drafts from the records without internet. Drafting with the owner's AI is off by default, shows the exact text first and falls back to the phone's text (unit tests, emulator). A real open model, Gemma 4 12B, improved 15 of 15 drafts for invented customers in three languages and kept every fact (30 December 2026). Gemini itself was not asked |
| 30 | One workflow | [~] from enquiry to support on one page and by written sentences, each step confirmed (emulator, 41 checks). With a simulated speech app a spoken enquiry, invoice and payment only prepared pages (emulator, build 85). Open: a spoken enquiry on a real phone |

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
- [x] The live server returns real screenshots, with Tamil and emoji (owner's report). The font fix is now in the Dockerfile too, so a rebuild keeps it
- [ ] Inspection after a deployment (needs milestone 7)
- [~] Missing product cards: tested in Chromium. Works after the inspector on the VM is updated

## 3. Self-healing recovery
- [x] Uses the existing `ams-watch.yml`. No second workflow was created
- [x] Confirms the exact paused project, or asks you. Cooldown, daily limit, one attempt per incident, no duplicate runs, emergency stop, approvals, audit log, verification by API and page (backend tests with simulated Supabase and GitHub)
- [x] Decision: `ams-watch.yml` is the only automatic recovery. The backend's own recovery stays off, so nothing is resumed twice

Known limit: `ams-watch.yml` is planned hourly, but GitHub really started it every 4 to 8 hours (8 scheduled runs, 26 and 27 December). A paused database can
stay paused that long. Every one of those runs succeeded.

## 4. Cloud backend
- [x] FastAPI service, persistent scheduler, incidents, retention, pairing, audit, quiet hours (66 tests, plus a real process started and paired locally)
- [x] Docker files and setup guide (the image itself has not been built: no Docker in the development environment)
- [x] Runs on Vercel with PostgreSQL and a 15-minute schedule (66 tests on both databases). Deployed: sitepulse-backend-alpha.vercel.app
- [x] Live with Neon, pairing and 13 websites (owner's report)
- [x] Vercel's own schedule fires: production logs show runs at 14:03 and 14:18 on 28 December 2026, 15 minutes apart
- [x] The AI endpoint of milestone 6 is deployed. It is needed only with an AI provider

## 5. Push notifications
- [x] Phone alerts for its own incidents, with a link to the incident, and a test button
- [x] Backend queue with severity, duplicate suppression and quiet hours. The phone collects it with each background check
- [x] Firebase sender on the backend (signature and message tested against a simulated Google server)
- [~] Real push: Firebase works on production (owner's report). No file is needed in the app, it gets the public settings after pairing. The test on the phone is deferred
- [x] Notification centre: history with read state, quiet hours, settings per website, one sound when phone and backend report the same outage (unit tests, emulator)

## 6. AI agent control center
- [x] Assistant that understands the requested English and Tamil commands without any AI provider, and answers from real checks (unit tests, emulator)
- [x] It can only choose from 16 fixed tools, and names the tool it ran. Unknown sentences do nothing
- [x] Seven agents with switch, status, last and next run, success count, permissions, activity log and a pause for all
- [x] Optional AI provider on the backend: OpenAI-compatible (OpenAI, Gemini, Groq, Ollama) or Anthropic. It gets the sentence and website names only, with a daily limit (backend tests with simulated providers)
- [!] Ollama on the laptop cannot be reached from Vercel. It works only with a backend that runs where it can reach the laptop privately

## 7. Cloud providers
- [x] GitHub: runs, commits, releases, app update check, for public repositories and without a token (tests with real answers downloaded in CI)
- [!] Private repositories, Vercel, Supabase and Oracle data: need read-only tokens on the backend, see below

## 12, 13 and 15. Marketing
- [x] Software catalogue. Campaigns state only features you confirmed
- [x] "Market this software": strategy, personas, 25 dated posts, 3 video scripts, brochure text, landing page, pitch, follow-ups, WhatsApp and UTM links. Edit, approve, reject, another version, share (unit tests, emulator)
- [x] Ad designer: 15 templates on 8 backgrounds, 5 sizes, colours, fonts, logo, picture, price, QR code, PNG, JPG and PDF. Free and offline (drawn with Android's graphics code in CI and looked at, QR code read back)
- [ ] Languages: Italian, Hindi and Tanglish. The Tamil texts should be read by a native speaker before use
- [ ] Finished posters and brochure as part of the campaign, device mockups, carousels, video export, campaign analytics

## 16. Leads and quotations
- [x] Pipeline, notes, score with reasons, follow-up reminders, demo in the calendar, won and lost numbers, success rate only after 5 closed leads (unit tests)
- [x] PDF quotations in INR, EUR, USD and GBP with 7 types, exact sums, several pages (unit tests, pages looked at)
- [x] Backup under More > Backup. The morning briefing reminds you when leads have no backup from the last two weeks

## Build 42: parts of 9, 10, 17, 19 and 20
- [x] Domain expiry from the public registry (RDAP), checked once a day, or a date entered by hand. Tested with the real .in registry
- [x] Reminders for domains (30, 14, 7, 3, 1 day) and certificates (14, 7, 3, 1 day). Tested in code, no real reminder has been due yet
- [x] Page speed measured in the phone's own browser: history, comparison with earlier tests, advice
- [~] The time of the main content (LCP): reported in one of four emulator runs. The app says so when it is missing
- [x] Backup and restore of all app data in one file, with optional password. Logins and the backend token are left out on purpose. Restore is tested with Android's storage classes; choosing a file by hand has not been tried
- [x] Home screen widget with results and "Check now". Android lists it and it is drawn correctly; not yet placed on a real home screen
- [~] Business ideas: eight fixed ideas with estimates. There is no agent that researches the market

## Build 44: part of 20
- [x] Light mode, dark mode, or like the phone. Text contrast of both looks is tested against WCAG AA (4.5 to 1)
- [x] History can be limited to 1 year, 90 or 30 days. Off by default, asks first, never touches leads, quotations or campaigns
- [x] Screen reader: headings, buttons, switches, choices, check history and colours are named. Not yet tried with TalkBack
- [x] Text at 1.6 times the normal size looked at on three screens
- [ ] App language: all texts are still written in the code, in English

## Build 46: parts of 11, 12, 15 and 19
- [x] Demo for customers: invented `.example` websites in memory, checked by the real engine. It cannot read or change real data
- [x] Business health: websites, renewals, sales, marketing and backup side by side, with what to do first. No total score on purpose
- [x] Similar past incidents: how often, how long it usually lasted, and your own notes about what solved it
- [x] Campaigns also in Italian, Hindi and Tanglish. Not yet read by a native speaker
- [ ] Of 19: journey testing, comparison slider for customers, portfolio, presentations, case studies, release announcements

## Build 49: parts of 12, 13 and 19
- [x] Portfolio and case studies as PDF. A customer is named only after you confirm their permission, and a hidden name left in a text blocks saving
- [x] Case studies can print uptime and speed, only as measured by Site Pulse
- [x] Presentation as PDF and carousel as pictures, from the software catalogue. Sharing the PDF opens Android's share sheet on the emulator; posting a carousel has not been tried
- [x] Screenshots inside a drawn phone in the advertisement designer
- [ ] Of 19: journey testing, before and after slider for customers, demo recording
- [ ] Of 13: video

## Build 52: parts of 12, 17 and 19
- [x] Company details of Eagle Innovations, taken from its public website, on ads, slides, quotations and the portfolio
- [x] Features of every product, read in the source code on 28 December 2026. The applications were read, not run. Simulated parts are not listed
- [x] Planned features per product. A test makes sure that they never reach a text for customers
- [x] Marketing recommendations, each with the number it comes from
- [x] Announcements of new versions from GitHub commits. The user chooses and rewords the lines
- [ ] GitHub was unreachable from the emulator in 2 of the last 5 runs. The cause is not known. The device check now records where the connection fails

## Branch feature/reliable-alerts, 28 December 2026
### Alerts with the app closed (5)
- [x] The phone wakes itself about a minute after each backend check, also in deep sleep. WorkManager stays as the fallback
- [x] Every cloud alert records how it arrived: timer, background check or by hand, app open or closed, phone locked, asleep, delay
- [x] Closed-app test, longest gap, phone settings that delay alerts, and a notice after a force stop
- [x] Optional live watch with a permanent notification. Compiled and its switch is shown; not yet run for hours
- [x] Build 58, same test: outage 70 s and recovery 68 s, 17 of 17 checks passed
- [x] Build 56, Android 12 emulator, app swiped away, process ended, phone locked, deep sleep (IDLE): outage alert 67 s and recovery alert 65 s after the backend reported them. 17 of 17 checks passed. Build 57 differs only in the order of entries under Marketing
- [x] Force stop: nothing arrives, the missed alert appears after opening. Restart: the timer returns after the first unlock
- [x] Live watch keeps running after the app is swiped away
- [~] OnePlus 7: only the owner can test it there
- [~] Instant push: configured on production on 28 December 2026 (owner's report). A push on a real phone was not tested yet

### Other milestones
- [x] Video from slides, made on the phone. The file was read back outside the app: H.264, 720 x 1280, 30 s, 450 frames
- [x] Security check of one page: headers, unencrypted parts, published keys and passwords (unit tests, emulator)
- [x] Visitor tests: a test was created and passed on the emulator
- [x] Free limits with warnings at 50, 75, 90 and 100%, also in the morning briefing. Numbers are entered by hand
- [x] Sales totals from CSV files in English, Indian and Italian notation (unit tests). Customers are never stored
- [x] Market research: a real count for Bari ran on the emulator. At most 600 entries are counted, and the screen says so
- [x] Campaign results per channel. No conclusion before the numbers allow one (unit tests)
- [~] Before and after slider for customers: compiled, not tried with real pictures
- [~] Own AI provider on the phone, key encrypted: tested with a simulated provider
- [~] Deployment guardian, cloud accounts and AI developer: tested with simulated services. Live on the backend since 28 December 2026, waiting for tokens

### Build 58
- [x] Walkthrough 55 of 55, including Tamil and Italian. Upgrade from build 24, same certificate
- [x] Sales export from a web address: read-only, the key is encrypted and never follows a redirect, customers are dropped (tests with a simulated server)
- [~] Oracle: signed requests verified against the public key in a test, never sent to Oracle
- [~] Neon usage: tested with simulated answers

## Audit against the original plan, 28 December 2026
The plan was read line by line and every item was searched in the code, not in this tracker. These items had no code at all, and were built:

| Milestone | Was missing | Proof now |
|---|---|---|
| 5 | Separate channel for marketing alerts | compiled |
| 6, 18 | Commands for campaigns, advertisements, leads and business reports. "Why is LeadAI down?" was almost answered with leads, a test caught it | unit tests, emulator |
| 7 | Build logs, domains, pull requests, releases, package alerts | backend tests, simulated providers |
| 8 | File list, test results of a draft | backend tests, simulated provider |
| 9 | Lighthouse, incidents compared with updates | unit and backend tests. Google itself was not asked |
| 11 | Open invoices, stock | unit tests |
| 12 | Campaign analytics, source of a lead | unit tests, emulator |
| 14 | Everything except sharing by hand | backend tests, emulator against a simulated Facebook |
| 15 | Country and platforms of a campaign | compiled |
| 17 | Research and scoring | unit tests, emulator |
| 18 | Report history and PDF, approvals, campaigns and ideas in the briefing | unit tests, emulator |
| 19 | Time machine, dependency map, demo recording | unit tests, emulator |
| 20 | App version, refresh by pulling, charts, about 170 untranslated texts | unit tests |

### Demo recording
- [x] Consent in the app, then Android's own dialog. Refusing records nothing
- [x] Only while the demo with invented data is open. Leaving it, Stop, the notification or 3 minutes end it
- [x] Guided tour that breaks and repairs the sample restaurant by itself. No sound
- [x] Share, save or delete. The file is read back before it is offered

### Social media, not live
- [x] Posts from one sentence: planned, written, checked and saved as drafts on the phone (build 67: unit tests, and the whole way on the emulator with a simulated AI). In the last content round none of 14 texts was refused at the end. The content was judged with the open model Gemma 4 12B on GitHub, not with Gemini, because no key exists yet
- [x] `SOCIAL_PUBLISHING` is off by default. Without it nothing is sent, whatever was approved
- [x] An approval belongs to exactly one text, picture, set of accounts and time. A test changes a stored post and proves that it is not sent
- [x] Sent once, also when two schedulers run at the same moment or the owner stops it at the last second (tested on SQLite and PostgreSQL). Never repeated after a failure. Emergency stop and a limit of one day for late posts
- [x] Tokens encrypted on the backend, never sent to the phone. Setup: docs/SOCIAL_SETUP.md
- [x] Backend part deployed on 28 December 2026 with publishing off, Firebase settings unchanged

### Build 61, 28 December 2026
- [x] Walkthrough on Android 12 with upgrade from build 24: 73 of 73. OpenStreetMap did not answer in this run; the city research was not run on the emulator
- [x] Closed-app test: 25 of 25, outage alert 68 s and recovery alert 66 s after the backend reported them, phone in deep sleep
- [x] Demo recording: 22 seconds, H.264, 908 x 1920, watched frame by frame. How smooth it is on a real phone is not known
- [x] Same certificate as build 24, no secret in the APK
- [ ] Small: if the sample restaurant was broken by hand before, the guided tour starts with it broken

### AI developer without a key, 29 December 2026
- [x] Suggestion by Qwen 2.5 Coder 7B in 3 minutes, tests on a machine without secrets, exact fingerprint needed to open
- [x] Wrong fingerprint refused in a real run. Changed suggestion, failed tests and foreign runs refused in unit tests
- [x] Drafts never reach the signing key and never become a release
- [!] GitHub does not let workflows open pull requests in this repository, a setting only the owner should change. The run shows a link instead. The first draft waits for the owner to open it
- [!] The button "Run workflow" needs `developer.yml` on the default branch. Until then the request file starts it

## Next task
Tokens, developer apps, and the test on the OnePlus 7.
