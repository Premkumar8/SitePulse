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
# A frozen home screen of the test phone must not cover the app with a dialog.
adb shell settings put global hide_error_dialogs 1; adb shell input keyevent HOME; sleep 20
for _ in 1 2 3; do dump | grep -qF "responding" && tap "Wait" || break; done
adb logcat -c; adb install "$OLD" >/dev/null; start 8; tap "Marketing"; tap "Leads and quotations"; tap "Add lead"; fill "Name" "Oldlead"; tap "Save"; sleep 2; sees "Oldlead"
if adb install -r "$NEW" 2>&1 | grep -q Success; then pass "update installs over the last stable release"; else fail "update installs over the last stable release"; fi
sleep 5; start 8; front | grep -q "$APP" || { say "INFO started a second time after the update"; start 8; }; tap "Marketing"; top; tap "Leads and quotations"; sees "Oldlead"; shot 01-old-lead; back

tap_first() { # like tap, but the upper one of two equal buttons
  local b; b=$(dump | tr '>' '\n' | grep -F "text=\"$1\"" | head -1 | sed -nE 's/.*bounds="\[([0-9]+),([0-9]+)\]\[([0-9]+),([0-9]+)\]".*/\1 \2 \3 \4/p')
  if [ -z "$b" ]; then fail "finds the upper \"$1\""; return; fi
  # shellcheck disable=SC2086
  set -- $b; adb shell input tap $((($1 + $3) / 2)) $((($2 + $4) / 2)); sleep 2; }
pick() { # chooses a file in Android's own picker
  local i; for i in 1 2 3 4 5; do sleep 2; dump | grep -qF "$1" && break; done
  if dump | grep -qF "$1"; then local b; b=$(dump | tr '>' '\n' | grep -F "$1" | head -1 | sed -nE 's/.*bounds="\[([0-9]+),([0-9]+)\]\[([0-9]+),([0-9]+)\]".*/\1 \2 \3 \4/p')
    # shellcheck disable=SC2086
    set -- $b; adb shell input tap $((($1 + $3) / 2)) $((($2 + $4) / 2)); sleep 4
  else fail "the picker of Android offers $1"; shot "picker-$1"; back; fi; }
adb shell mkdir -p /sdcard/Pictures /sdcard/Download
adb shell screencap -p /sdcard/Pictures/testlogo.png; adb shell cp /sdcard/Pictures/testlogo.png /sdcard/Pictures/testsign.png; adb shell "echo 'An invented contract' > /sdcard/Download/testcontract.txt"
for F in Pictures/testlogo.png Pictures/testsign.png Download/testcontract.txt; do adb shell am broadcast -a android.intent.action.MEDIA_SCANNER_SCAN_FILE -d "file:///sdcard/$F" >/dev/null; done

say "--- company"
office; sees "My business"; shot 02-home
tap "My company"; sees "Empty fields are not printed"; fill "UPI ID" "example@okbank"; fill "IFSC" "WRONG"; tap "Save"; sleep 2; sees "The IFSC is not valid"; tap "Understood"; shot 03-company
find_text 'text="WRONG"'; tap "WRONG"; for _ in 1 2 3 4 5 6; do adb shell input keyevent DEL; done; back
find_text 'text="Signature"'; tap "Choose picture"; pick testsign.png; tap_first "Choose picture"; pick testlogo.png; shot 03b-pictures
find_text 'content-desc="Signature"'; if dump | grep -qF 'content-desc="Signature"'; then pass "a signature from the phone's pictures is shown"; else fail "a signature from the phone's pictures is shown"; fi
adb shell input swipe 540 900 540 1300 300; sleep 1; if dump | grep -qF 'content-desc="Logo"'; then pass "a logo from the phone's pictures is shown"; else fail "a logo from the phone's pictures is shown"; fi
tap "Save"; sleep 2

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
tap "Clients"; sleep 1; tap "Kumar"; sleep 1; tap "Add document"; pick testcontract.txt; find_text "testcontract.txt"; sees "testcontract.txt"; shot 12c-document
tap "Share"; sheet_closes "the client's document can be shared"; back; back
tap "Reports and exports"; sleep 1; sees "Profit"; shot 13-reports; back

say "--- a restart keeps everything, and the files on the phone are not readable"
office; tap "Invoices"; sleep 1; sees "Paid"; back; back
adb root >/dev/null 2>&1; sleep 4; adb wait-for-device
PDF=$(adb shell "ls /data/data/$APP/cache/share/ | grep -m1 INV-" | tr -d '\r'); adb exec-out "cat /data/data/$APP/cache/share/$PDF" > "$OUT/invoice.pdf"
if head -c 4 "$OUT/invoice.pdf" | grep -q "%PDF" && [ "$(stat -c%s "$OUT/invoice.pdf")" -gt 3000 ]; then pass "the shared invoice is a real PDF: $PDF"; else fail "the shared invoice is a real PDF: $PDF"; fi
FILES=$(adb shell "cat /data/data/$APP/shared_prefs/office.xml /data/data/$APP/shared_prefs/sales.xml" 2>/dev/null)
PICTURES=$(grep -a -o "/Subtype */Image" "$OUT/invoice.pdf" | wc -l)
if [ "$PICTURES" -ge 3 ]; then pass "logo, signature and payment code are in the PDF ($PICTURES pictures)"; else fail "logo, signature and payment code are in the PDF ($PICTURES pictures)"; fi
if adb shell "grep -rl 'invented contract' /data/data/$APP" 2>/dev/null | grep -v cache | grep -q .; then fail "the client's document is encrypted"; else pass "the client's document is encrypted"; fi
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

say "--- GitHub without a token"
back; tap "More"; top; tap "GitHub and app updates"; sleep 12; top; sees "Site Pulse is watched automatically"; shot 19-github; back

say "--- a maintenance bill comes due while the app is closed"
office; tap "Recurring bills and renewals"; tap "New recurring bill"; tap "Kumar"; fill "Price each" "1500"; tap "Save"; sleep 2; sees "Maintenance"; shot 20-recurring
run_jobs() { local j; for j in $(adb shell dumpsys jobscheduler | tr -d '\r' | grep -oE "JOB #u0a[0-9]+/[0-9]+: [0-9a-f]+ $APP/" | grep -oE "/[0-9]+:" | tr -d '/:' | sort -u); do adb shell cmd jobscheduler run -f $APP "$j" >/dev/null 2>&1; done; sleep 45; }
notes() { adb shell dumpsys notification --noredact | tr -d '\r' | grep -A60 "pkg=$APP" | grep -c "Your business"; }
month() { # day 2 of the month that is $1 months ahead, 10:00
  adb shell settings put global auto_time 0; adb shell "date $(date -u -d "$(date -u +%Y-%m-01) +$1 month +1 day" +%m%d1000%Y)" >/dev/null; adb shell am broadcast -a android.intent.action.TIME_SET >/dev/null 2>&1; sleep 5; say "date on the phone: $(adb shell date | tr -d '\r')"; }
if adb shell dumpsys package $APP | grep -q "POST_NOTIFICATIONS.*granted=false"; then adb shell pm grant $APP android.permission.POST_NOTIFICATIONS; fi
adb shell input keyevent HOME; sleep 2; adb shell am kill $APP; sleep 2
if [ -z "$(adb shell pidof $APP | tr -d '\r')" ]; then pass "the app is closed"; else say "INFO Android kept the app in memory"; fi
month 1; run_jobs; run_jobs
if [ "$(notes)" -gt 0 ]; then pass "a reminder arrived without opening the app"; else fail "a reminder arrived without opening the app"; adb shell dumpsys jobscheduler | grep -A12 "$APP" | head -30 >> "$REPORT"; fi
adb shell cmd statusbar expand-notifications; sleep 2; shot 21-reminder; if dump | grep -E "Your business" | grep -q "Kumar"; then fail "the reminder names nobody"; else pass "the reminder names nobody"; fi; adb shell cmd statusbar collapse; sleep 1
bills() { adb exec-out cat /sdcard/ui.xml | tr '>' '\n' | grep -c 'text="Kumar, ₹1,500'; }
office; tap "Invoices"; sleep 2; sees "Draft"; N=$(bills); shot 22-bill; if [ "$N" = 1 ]; then pass "exactly one draft for the first month"; else fail "exactly one draft for the first month ($N)"; fi
run_jobs; office; tap "Invoices"; sleep 2; dump >/dev/null; N=$(bills); if [ "$N" = 1 ]; then pass "another run adds no second draft"; else fail "another run adds no second draft ($N)"; fi
month 2; office; tap "Invoices"; sleep 2; dump >/dev/null; N=$(bills); shot 23-second; if [ "$N" = 2 ]; then pass "the next month adds one draft"; else fail "the next month adds one draft ($N)"; fi

if adb logcat -d | grep -A3 "FATAL EXCEPTION" | grep -q "$APP"; then fail "no crash in the system log"; adb logcat -d | grep -A25 "FATAL EXCEPTION" | head -60 >> "$REPORT"; else pass "no crash in the system log"; fi
exit $FAILED
