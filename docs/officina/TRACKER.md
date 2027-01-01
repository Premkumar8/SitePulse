# Officina: milestone tracker

State of 2 January 2027, build 88, branch `feature/officina-pro`. Nothing of this is on `main`.
APK SHA-256 `f32f94cea7a50cfb46f03cab9bbc7c339a6a0a2b4d4b56bec1158ec37c1db376`, same signing certificate as all builds before.

"Emulator" means: done by script on the signed APK, Android 12, with invented people and real websites blocked. "Phone" means: still to be seen on the OnePlus 7.

| # | Milestone | State | Evidence | Still open |
|---|---|---|---|---|
| 1 | Premium redesign | Built | Emulator: light, dark, Italian, English, 720x1280 with large text | Phone |
| 2 | Dashboard | Built | Emulator: amounts before and after payments and restore | |
| 3 | CRM | Built | Unit, emulator: duplicate, search, CSV import, consent, photo | Phone: call button |
| 4 | Vehicles and plate reading | Built | Emulator: plate read from a drawn picture; unit: look-alike characters | Phone: real plate with the camera |
| 5 | Calendar | Built | Unit: bays, mechanics, hours, emergencies, waiting list; emulator: overlap refused | Customer reminders are prepared, and a person sends them |
| 6 | Job cards | Built | Emulator: all steps from Booked to Paid, approval, signature, PDF | |
| 7 | Assistant | Built | Unit: all example questions in both languages, emulator: four questions | Phone: microphone. Spoken questions without internet need the phone's language package. It understands fixed kinds of questions, not everything |
| 8 | WhatsApp | Built | Unit: consent for each message; emulator: simulated in the demo | Phone: the emulator has no WhatsApp |
| 9 | Quotations and documents | Built | Unit: IVA, discount, credit notes, numbering; emulator: quotation to job, pro forma | No electronic invoices (SdI), by design |
| 10 | Finances | Built | Unit: income, costs, result, months; emulator: part payments in cash and by card | |
| 11 | Parts | Built | Unit: stock leaves once and returns; emulator: barcode from a picture, stock history | Phone: real barcode with the camera |
| 12 | Customer retention | Built | Unit: inactive customers, repeat visits; emulator: suggestions and draft | |
| 13 | Demo workshop | Built | Unit: complete on 31 different days; emulator: start, tour, slides, reset, leave, real data untouched | |
| 14 | Product and branding | Built | Emulator: name, IVA number check, logo, colours; unit: uses only the encryption of Site Pulse | A separate app is prepared, not made |
| 15 | Security and reliability | Built | Emulator: update from 87, encryption, two kinds of backup, damaged database, PIN lock, closed app, background reminder; unit: 86 and 87 | Phone: fingerprint, next-morning reminder |

## Test report for the signed APK

| Run | Result |
|---|---|
| Unit tests and check for old Android versions | passed, [run 88](https://github.com/Premkumar8/SitePulse/actions/runs/53210549486) |
| Officina: update from 87 and demo | 45 of 45, [run](https://github.com/Premkumar8/SitePulse/actions/runs/53211597429) |
| Officina: update from 87, then customer to paid bill, backup, reminder | 62 of 62, same run |
| Officina: languages, dark, small screen | 5 of 5, same run |
| Officina: photos, damaged database, lock | 14 of 14, branch `ci-officina-signed-guard` |
| Site Pulse regression | 74 of 74, run 88 |
| My business regression | 56 of 56, run 88 |

## Decisions for the owner

1. Electronic invoicing (SdI) needs a provider or the workshop's own program.
2. Two phones for one workshop need a server with customers' data, and approval.
3. Privacy notice and terms of sale should be read by a professional before the first paying customer.
4. Google ML Kit reads plates on the phone. It may send Google technical usage data, never the picture.
5. Price, and whether Officina becomes a separate app.
