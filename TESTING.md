# Testing

| What | Command | In CI |
|---|---|---|
| App logic | `gradle testDebugUnitTest` | every push |
| Backend | `cd backend && python -m pytest -q` | every push |
| Inspector, with a real browser | `cd visual-inspector && TEST_CHROMIUM=/usr/bin/google-chrome python -m pytest -q` | every push |
| Update from build 24 and a walk through the app on Android 12 | `scripts/device-check.sh OLD NEW OUT` | with `[device]` in the commit message |
| Outage and recovery with the app closed, force stop, restart | `scripts/alert-check.sh APK OUT` | with `[alerts]` in the commit message, about an hour |
| Speech and UPI with simulated phone apps | `scripts/voice-pay-check.sh APK HELPER OUT`, helper from `scripts/test-phone-apps/build.sh` | on a test-only branch |
| Practice of the inspector update and of going back | `scripts/inspector-update-rehearsal.sh OUT` | on a test-only branch |
| Guardian with real public deployment records, read-only | `scripts/live-guardian.py` | on a test-only branch |
| Business pages in Tamil and Italian | `scripts/language-check.sh APK OUT` | on a test-only branch |
| Business part: update from build 75, enquiry to support, encryption, restore on an empty phone | `scripts/office-check.sh OLD NEW OUT` | with `[office]` in the commit message |

CI writes results to the branches `ci-report` (tests and build) and `ci-device` (emulator report and screenshots).

## One session on the OnePlus 7 (about 15 minutes)
1. Install the new APK over the old one. Websites, saved logins and the backend connection are still there.
2. More > Alerts with the app closed > Start the test. Close the app, lock the phone, wait two minutes. The page must then say "Arrived by itself".
3. More > Cloud backend > send a test notification, close the app, lock the phone. Note how the alert arrived.
4. AI Agents: say "Check all websites", then "எல்லா தளங்களையும் சரிபார்". Tap "Read aloud".
5. Marketing > Social media: open a draft and look at the text and picture. Approve nothing.
6. More > Backup: save one with a password before you enter real business data.
7. Marketing > My business > My company: choose logo and signature, enter only details you want on invoices.
8. Make a draft invoice for a client named "Test". Preview the PDF. **Do not issue it**, because issued numbers cannot be deleted. Delete the draft.
9. Say "New enquiry from Test about a website" in My business. Read the prepared page and go back without saving.

## Closed-app alerts on the OnePlus 7
1. More > Alerts with the app closed. Allow everything the page marks in yellow.
2. Start the test, close the app, lock the phone and do not touch it. An alert should arrive after about two minutes.
3. Open the page again. It must say "Arrived by itself", "app closed" and "phone locked". "Fetched while the app was in use" does not count.
4. Look at "Longest gap in 24 hours" the next morning. If it is above 45 minutes, switch on Live watch.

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

## Demo recording and social media
- `scripts/device-check.sh` refuses a recording, records the guided tour, reads the MP4, and leaves the app during a second recording.
- `scripts/alert-check.sh` writes posts from one sentence with a simulated AI and saves them as drafts.
- `.github/workflows/content-check.yml` writes sample posts with an open model, for a person to judge. Change `.github/content-check.txt` to start it. The result is on the branch `ci-content`.
- `scripts/alert-check.sh` prepares, approves and edits a post against the real backend code and a simulated Facebook that counts requests. Real networks are never used in a test.
