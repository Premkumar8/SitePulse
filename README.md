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

## Documents
[Milestones](MILESTONES.md), [status](DEVELOPMENT_STATUS.md), [architecture](ARCHITECTURE.md), [testing](TESTING.md),
[setup](SETUP.md), [changelog](CHANGELOG.md)
