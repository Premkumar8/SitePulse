# Testing

| What | Command | In CI |
|---|---|---|
| App logic | `gradle testDebugUnitTest` | every push |
| Backend | `cd backend && python -m pytest -q` | every push |
| Inspector, with a real browser | `cd visual-inspector && TEST_CHROMIUM=/usr/bin/google-chrome python -m pytest -q` | every push |
| Update from build 24 and a walk through the app on Android 12 | `scripts/device-check.sh OLD NEW OUT` | with `[device]` in the commit message |

CI writes results to the branches `ci-report` (tests and build) and `ci-device` (emulator report and screenshots).

## Check on the OnePlus 7
1. Install the APK over the existing app. Your websites and saved logins must still be there.
2. More > Send a test notification.
3. More > Run a background check. "Last background check" must change.
4. Leave the phone alone for a few hours and look at that time again. If it does not move, allow unrestricted battery use for Site Pulse in Android settings.

Never pause a production database to test recovery.

## Check build 42 by hand
1. More > Backup: save with a password, for example to Google Drive. Then "Choose file" and restore it.
2. Hold an empty place on the home screen > Widgets > Site Pulse. Tap "Check now".
3. Home > a website > Page speed > "Measure now".
