# Changelog

## Unreleased (feature/milestones-core)
### Added
- Health score, diagnosis, incidents with timeline, uptime history, maintenance mode, more health states
- Checks editable per website; every website is now checked for DNS, HTTPS, certificate, redirects and error pages
- Phone notifications, adjustable check interval, live status of the background job
- Cloud backend, pairing, visual inspection screens, recovery approvals, emergency stop, audit log
- Inspector: more visual checks, masking of personal data, screenshot API
- `amuthasurabirestaurant.in` in the default list, for installations that never edited their list

### Changed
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
