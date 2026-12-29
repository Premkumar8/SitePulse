#!/usr/bin/env bash
# From an enquiry to support on an emulator, with invented people. Then a new phone: all data is deleted and comes back from the backup.
# Usage: office-check.sh OLD_APK NEW_APK OUTPUT_DIR     (needs an emulator image that allows adb root)
set -u
OLD=$1 NEW=$2 OUT=$3 APP=in.karthik.sitepulse FAILED=0
mkdir -p "$OUT"; REPORT=$OUT/office.txt; : > "$REPORT"
# shellcheck source=device-lib.sh
. "$(dirname "$0")/device-lib.sh"
back() { adb shell input keyevent BACK; sleep 1; }
top() { for _ in 1 2 3; do adb shell input swipe 540 600 540 1900 120; done; sleep 1; }
fill() { tap "$1"; adb shell input text "$2"; sleep 1; back; } # taps the label inside an empty field
front() { { adb shell dumpsys activity activities | grep -iE 'ResumedActivity'; adb shell dumpsys window | grep -E 'mCurrentFocus|mFocusedApp'; } | tr -d '\r'; }
sheet_closes() { # the share sheet of Android is in front, then it is closed without choosing an app
  local i now; for i in 1 2 3 4 5 6; do sleep 2; now=$(front); grep -qiE 'chooser|resolver|sharesheet' <<<"$now" && break; done
  if grep -qiE 'chooser|resolver|sharesheet' <<<"$now"; then pass "$1"; back; else fail "$1"; say "in front: $(head -c 600 <<<"$now")"; grep -q "mCurrentFocus.*$APP" <<<"$now" || back; fi; sleep 1; }
office() { adb shell am force-stop $APP; start 5; tap "Marketing"; top; tap "My business"; sleep 2; }

say "Android $(adb shell getprop ro.build.version.release | tr -d '\r')"
adb logcat -c; adb install "$OLD" >/dev/null; start 8; tap "Marketing"; tap "Leads and quotations"; tap "Add lead"; fill "Name" "Oldlead"; tap "Save"; sleep 2; sees "Oldlead"
if adb install -r "$NEW" 2>&1 | grep -q Success; then pass "update installs over the last stable release"; else fail "update installs over the last stable release"; fi
start 8; tap "Marketing"; top; tap "Leads and quotations"; sees "Oldlead"; shot 01-old-lead; back

say "--- company"
office; sees "My business"; shot 02-home
tap "My company"; sees "Empty fields are not printed"; fill "UPI ID" "example@okbank"; fill "IFSC" "WRONG"; tap "Save"; sleep 2; sees "The IFSC is not valid"; tap "Understood"; shot 03-company
find_text 'text="WRONG"'; tap "WRONG"; for _ in 1 2 3 4 5 6; do adb shell input keyevent DEL; done; back; tap "Save"; sleep 2

say "--- enquiry, quotation, client, invoice"
top; fill "What do you want to do?" "New%senquiry%sfrom%sKumar%sabout%sa%swebsite"; tap "Prepare"; sleep 2; sees "Kumar"; shot 04-enquiry; tap "Save"; sleep 2
tap "From enquiry to support"; sleep 1; tap "Leads and quotations"; sleep 2; tap "Kumar"; find_text 'text="Write quotation"'; tap "Write quotation"; sleep 1
fill "Description" "Website"; fill "Price each" "25000"; tap "Save and share PDF"; sheet_closes "the quotation is offered as a PDF"
back; back; office; tap "From enquiry to support"; sleep 1; tap "The customer accepted"; sees "not issued and not sent"; tap "Yes, accepted"; sleep 2; shot 05-draft
sees "Issue invoice"; tap "Issue invoice"; sees "can no longer be changed"; tap "Issue"; sleep 2; top; find_text "INV-"; sees "INV-"; shot 06-issued
tap "Share PDF"; sheet_closes "the invoice is offered as a PDF"
tap "Show code"; sleep 1; shot 07-upi; tap "Open UPI app"; sleep 3; dump | grep -qF 'text="Understood"' || back
if dump | grep -qF 'text="Understood"'; then pass "after the UPI app nothing is booked by itself"; tap "Understood"; else fail "after the UPI app nothing is booked by itself"; fi
top; sees "Open, open"

say "--- payment"
tap "Record payment"; sleep 1; tap "Check and confirm"; sees "Did you receive this money?"; shot 08-confirm; tap "Yes, received"; sleep 2; sees "RCP-"; shot 09-receipt
tap "Share receipt"; sheet_closes "the receipt is offered as a PDF"; back; top; sees "Paid"; back

say "--- support and project"
office; fill "What do you want to do?" "New%sticket%sfor%sKumar:%spage%sis%sslow"; tap "Prepare"; sleep 2; sees "New ticket"; tap "Save"; sleep 2; sees "T-001"; shot 10-ticket; back
top; tap "Projects"; tap "New project"; tap "Kumar"; fill "Title" "Relaunch"; fill "New task" "Design"; tap "Add task"; tap "Design"; sleep 1; tap "Save"; sleep 2; sees "100% done"; shot 11-project; back
tap "Helpers"; sleep 1; tap "Support"; sleep 1; sees "T-001"; top; sees "Off. All drafts are written on this phone"; shot 12-helpers
tap "Allow drafting with my AI"; sleep 1; tap "Improve with AI"; sleep 1; sees "Send this text to your AI?"; shot 12b-ai-preview
if dump | grep -F "[A1]" | grep -qF "Hello [A" && ! dump | grep -oE 'text="[^"]*\[A1\][^"]*"' | grep -qE "Kumar|T-001"; then pass "the preview names nobody"; else fail "the preview names nobody"; fi
tap "Send to my AI"; sleep 1; sees "Your draft works without it"; tap "Understood"; back
tap "Reports and exports"; sleep 1; sees "Profit"; shot 13-reports; back

say "--- a restart keeps everything, and the files on the phone are not readable"
office; tap "Invoices"; sleep 1; sees "Paid"; back; back
adb root >/dev/null 2>&1; sleep 4; adb wait-for-device
PDF=$(adb shell "ls /data/data/$APP/cache/share/ | grep -m1 INV-" | tr -d '\r'); adb exec-out "cat /data/data/$APP/cache/share/$PDF" > "$OUT/invoice.pdf"
if head -c 4 "$OUT/invoice.pdf" | grep -q "%PDF" && [ "$(stat -c%s "$OUT/invoice.pdf")" -gt 3000 ]; then pass "the shared invoice is a real PDF: $PDF"; else fail "the shared invoice is a real PDF: $PDF"; fi
FILES=$(adb shell "cat /data/data/$APP/shared_prefs/office.xml /data/data/$APP/shared_prefs/sales.xml" 2>/dev/null)
if [ "${#FILES}" -gt 500 ]; then pass "the stored files were found"; else fail "the stored files were found"; fi
if grep -qE "Kumar|Oldlead|INV-|okbank" <<<"$FILES"; then fail "names, numbers and invoices are encrypted"; else pass "names, numbers and invoices are encrypted"; fi

say "--- backup, a new phone, restore"
start 3; tap "More"; tap "Backup"; sleep 1; sees "at least 8 characters"; fill "Password (recommended)" "longpassword"; tap "Save backup"; sleep 5; shot 14-save
dump | grep -qF 'text="SAVE"' && tap "SAVE" || tap "Save"; sleep 6; find_text "Backup saved and checked."; sees "Backup saved and checked."; shot 15-saved
FILE=$(adb shell "ls /sdcard/Download /sdcard/Documents 2>/dev/null" | tr -d '\r' | grep -m1 "site-pulse-backup"); say "file: $FILE"
if adb shell "cat /sdcard/Download/$FILE /sdcard/Documents/$FILE 2>/dev/null" | grep -qE "Kumar|INV-|okbank"; then fail "the backup file is encrypted"; else pass "the backup file is encrypted"; fi
adb shell pm clear $APP >/dev/null; start 8; tap "Marketing"; tap "Leads and quotations"; if dump | grep -qF "Oldlead"; then fail "the phone is empty now"; else pass "the phone is empty now"; fi; back
tap "More"; tap "Backup"; tap "Choose file"; sleep 5; shot 16-pick; find_text "$FILE"; tap "$FILE"; sleep 4
tap "Password of this backup"; adb shell input text wrongpass; sleep 1; back; tap "Replace"; sleep 5; sees "The password is wrong"
tap "•••••••••"; for _ in $(seq 10); do adb shell input keyevent DEL; done; adb shell input text longpassword; sleep 1; back; tap "Replace"; sleep 8; shot 17-restored
office; tap "Invoices"; sleep 1; sees "INV-"; sees "Paid"; shot 18-invoice-back; back; back
tap "Marketing"; top; tap "Leads and quotations"; sees "Oldlead"
if adb logcat -d | grep -A3 "FATAL EXCEPTION" | grep -q "$APP"; then fail "no crash in the system log"; adb logcat -d | grep -A25 "FATAL EXCEPTION" | head -60 >> "$REPORT"; else pass "no crash in the system log"; fi
exit $FAILED
