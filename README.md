# Site Pulse

Personal Android app that checks the health of my websites from my phone,
and runs their GitHub workflows on demand.

## Build

Pushes to `main` build a signed release APK in GitHub Actions. Download it from the
run's **Artifacts** section.

Signing uses four repository secrets (never commit the keystore):

- `SIGNING_KEYSTORE_BASE64` — the keystore, base64 encoded
- `SIGNING_STORE_PASSWORD`
- `SIGNING_KEY_ALIAS`
- `SIGNING_KEY_PASSWORD`

Keep every update signed with the same key, or Android will refuse to install it over the old app.

## Status

- Phase 1 (done in this repo): dashboard, websites list, add/remove, 24-check history, GitHub run links.
- Phase 3 (partly): Supabase and GitHub workflow views — shown as "Not connected" until credentials are added.
- Phases 2, 4, 5, 6: cloud backend, notifications, Vercel/Oracle, AI agent — "Not connected" placeholders.
