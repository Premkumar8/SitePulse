# Site Pulse — development progress

## Baseline inspection (feature/website-doctor, from phase-1 @ aa0c83d)

Branch relationship: `main` (5ad69de) is an ancestor of `phase-1`; `phase-1` is 10 commits ahead, so development continues from `phase-1`.

### Findings
- **CheckWorker is never scheduled.** `CheckWorker` exists, but nothing calls `WorkManager.enqueue*`. Background checks therefore never run. Fix in Milestone 1.
- **HTTP-only success rule.** `SiteChecker` marks a site OK on any 2xx final response. It does not validate content, JSON, redirects to login pages, error pages, or empty bodies. This is the root cause of the Amutha Surabi incident (homepage 200, menu APIs 500).
- **Single check per site.** `Site` has only `url`, `name`, `workflowUrl`. There are no API checks, no expected text, and no per-site profile.
- **No health states.** Results are binary `ok` / `httpCode` only.
- **No automated tests.** There is no `src/test`, and no JUnit or Robolectric dependency. Tests are added before refactoring.

### Plan for Milestone 1 (Website Doctor)
1. Add JVM unit-test infrastructure (JUnit 4, MockWebServer) and tests for the current behaviour.
2. Replace the binary checker with a `WebsiteDoctor` that returns structured findings: status, redirects, content type, empty body, expected text, error/maintenance/auth-redirect detection, DNS/TLS/timeout classification.
3. Add API checks (method, expected status, JSON validation, required fields, minimum record count, max response time).
4. Add a restaurant profile for Amutha Surabi. Homepage OK + menu APIs failing = DEGRADED, never HEALTHY.
5. Schedule the existing hourly check with WorkManager (unique periodic work, so no duplicates).
6. Health score 0–100 with reasons for each deduction.

### Test status
- Not run yet. Gradle cannot run in this sandbox (plugin hosts are blocked), so tests run through the existing GitHub Actions workflow.
