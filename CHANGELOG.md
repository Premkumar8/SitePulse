# Changelog

## Unreleased (feature/milestones-core)
### Fixed
- Inspector update: going back leaves no new files behind
- Documents could not be attached to a client on Android 9 to 12
- Build: the download of the test libraries could wait without end
- A post that waits at a scheduling service is shown as not published yet. Unknown states are no longer called a failure, which could have led to a second post
- An account of an unknown network no longer stops the social page
- The backend asks a busy name service again instead of skipping a check
- Tamil: wrong words for screenshot, quotation, exact alarm and assistant. Italian: unclear buttons
### Changed
- My business in Tamil and Italian. Clearer words: unpaid instead of open invoices, unsolved instead of open tickets
- Leads and quotations are now encrypted on the phone. A backup with business data needs a password of at least 8 characters
- Several drafts are approved one at a time, each with its full text and picture
### Added
- Automatic watch of the public repository without a token: failed and repaired builds, changes that wait for review, new stable versions
- My business (docs/OFFICE.md): company details, clients, invoices, receipts, payments, UPI code, recurring drafts, projects, support, reports, helpers, one page from enquiry to support
- Optional drafting with your own AI. Off by default, exact preview, no names, amounts or numbers leave the phone, never sends
- Deployment guardian with a read-only GitHub token, reminders before that token ends
- Better warning about an unprotected database in the distribution connection
- Eagle Distribution as a source of sales, open invoices and stock, with your own login. Reads only, stores totals only, and warns when that database is open to everyone
- Posts from one sentence: your own AI account writes different texts for LinkedIn, Facebook and Instagram with a picture. Invented numbers, promises, experiences and missing features are refused. Saved as drafts, posted only after approval
- AI developer without a key: an open model on GitHub, tests before the draft, approval by fingerprint
- Demo recording with consent, guided tour, stop and export
- Social media: accounts, drafts, preview, approval, scheduling. Publishing is off by default (backend update needed)
- Campaign analytics, source and campaign of each lead, table export
- Business ideas scored with your software, your leads and counts of businesses
- Time machine, dependency map, problems shortly after an update
- Reports: briefing archive and PDF. The briefing names approvals, today's posts and new leads
- Assistant: campaigns, advertisements, leads, business report, ideas, reading aloud
- Google Lighthouse on request, build logs, domains, pull requests, package alerts, open invoices, stock
- Charts, refresh by pulling, app version, about 170 more texts in Tamil and Italian
- Alerts that reach a closed app: exact timer after each backend check, restart handling, optional live watch, measured arrivals, closed-app test
- Backend and app are ready for Firebase push. The message carries no website names
- Deployment guardian, cloud accounts, AI developer with approval (backend update needed)
- Security check, visitor tests, free limits, sales numbers from CSV, market research, campaign results, before and after, video from slides, own AI provider
- Tamil and Italian for menus, buttons and alerts
- Oracle servers in the cloud overview, measured Neon usage, sales from your own system
- Checked features and planned features of every product, company details, marketing recommendations, announcements of new versions
- Portfolio, case studies, presentations, carousels and phone mockups
- Demo for customers, business health, similar past incidents with notes, campaigns in Italian, Hindi and Tanglish
- Light mode, limit for how long history is kept, names for screen readers
- Domain expiry with reminders, page speed test, backup and restore, home screen widget, business ideas
- Marketing: software catalogue, one-tap campaigns in English and Tamil, ad designer with 15 templates, leads, PDF quotations
- AI Agents: assistant with voice input, five agents, activity log, pause for all, morning briefing
- Notification centre with quiet hours and settings per website
- GitHub screen with app update check
- Tamil, Hindi and emoji fonts in the inspector image
- Health score, diagnosis, incidents with timeline, uptime history, maintenance mode, more health states
- Checks editable per website; every website is now checked for DNS, HTTPS, certificate, redirects and error pages
- Phone notifications, adjustable check interval, live status of the background job
- Cloud backend, pairing, visual inspection screens, recovery approvals, emergency stop, audit log
- Inspector: more visual checks, masking of personal data, screenshot API
- `amuthasurabirestaurant.in` in the default list, for installations that never edited their list

### Changed
- Bottom bar: Home, Websites, AI Agents, Marketing, More. Incidents moved to Home
- "AI Agent" is now "AI Agents", "Dashboard" is "Home", and Cloud moved from the bottom bar to More
- Tapping a website opens its page. Removing one asks first
- A slow but correct API is "slow", not "unavailable"
- Release tags point to the commit they were built from

### Fixed
- LeadAI is checked at its public address. The old one is a private Vercel team address, so it always looked refused
- A phone without internet no longer reports outages
- Old results are shown as stale instead of current

### Removed
- `SiteChecker`: its homepage check is part of the Website Doctor
