#!/usr/bin/env bash
# The app's own part of voice and UPI, with a simulated speech recognizer and a simulated UPI app. It does not replace a real voice or a real UPI app.
# Usage: voice-pay-check.sh APK HELPER_APK OUTPUT_DIR
set -u
APK=$1 HELPER=$2 OUT=$3 APP=in.karthik.sitepulse FAILED=0
mkdir -p "$OUT"; REPORT=$OUT/voice.txt; : > "$REPORT"
# shellcheck source=device-lib.sh
. "$(dirname "$0")/device-lib.sh"
back() { adb shell input keyevent BACK; sleep 1; }
top() { for _ in 1 2 3 4 5; do adb shell input swipe 540 600 540 1900 120; done; sleep 1; }
office() { adb shell am force-stop $APP; start 5; tap "Marketing"; top; tap "My business"; sleep 2; top; }
words() { adb shell "settings put global phonetest_words '$1'"; adb logcat -c; }
log() { adb logcat -d -s PHONETEST:I | tr -d '\r'; }
logged() { if log | grep -qF "$1"; then pass "$2"; else fail "$2 ($(log | tail -6 | tr '\n' ' '))"; fi; }
fillin() { tap "$1"; adb shell input text "$2"; sleep 1; back; }
desc() { local b; b=$(dump | tr '>' '\n' | grep -F "content-desc=\"$1\"" | tail -1 | sed -nE 's/.*bounds="\[([0-9]+),([0-9]+)\]\[([0-9]+),([0-9]+)\]".*/\1 \2 \3 \4/p')
  if [ -z "$b" ]; then fail "finds the button \"$1\""; return; fi
  # shellcheck disable=SC2086
  set -- $b; adb shell input tap $((($1 + $3) / 2)) $((($2 + $4) / 2)); sleep 3; }

adb root >/dev/null; sleep 3; adb wait-for-device; adb shell settings put global hide_error_dialogs 1
# The app's list contains real websites. None of them may be touched, so their addresses lead nowhere here.
{ echo '127.0.0.1 localhost'; echo '::1 ip6-localhost'; grep -rhoE 'https://[a-z0-9.-]+\.(vercel\.app|onrender\.com|in|duckdns\.org)' "$(dirname "$0")/../app/src/main/java" | sed 's#https://#127.0.0.1 #' | sort -u; echo '127.0.0.1 www.amuthasurabirestaurant.in'; } > /tmp/hosts
adb push /tmp/hosts /data/local/tmp/hosts >/dev/null; adb shell 'chmod 644 /data/local/tmp/hosts; chcon u:object_r:system_file:s0 /data/local/tmp/hosts; mount --bind /data/local/tmp/hosts /system/etc/hosts'
say "real websites blocked in this test: $(($(wc -l < /tmp/hosts) - 2)), restaurant: $(adb shell ping -c1 -W2 amuthasurabirestaurant.in | head -1 | tr -d '\r')"
adb install "$APK" >/dev/null; say "app: $(adb shell dumpsys package $APP | grep -m1 -oE 'versionCode=[0-9]+')"

say "--- without a speech app and without a UPI app"
start 15   # the first start after installing takes longer
office; tap "Speak English"; sees "This phone has no speech recognition app"
adb install "$HELPER" >/dev/null

say "--- company and a client"
office; tap "My company"; sleep 1; fillin "UPI ID" "example@okbank"; tap "Save"; sleep 2
office; words "New enquiry from Kumar about a website"; tap "Speak English"; sleep 3; sees "New enquiry from Kumar about a website"; logged "language=en-IN" "English is asked for"; shot v1-heard
if dump | grep -qF 'text="Prepare"'; then pass "a spoken sentence waits, nothing runs by itself"; else fail "a spoken sentence waits, nothing runs by itself"; fi
tap "Prepare"; sleep 2; sees "Kumar"; shot v2-lead; tap "Save"; sleep 2
office; tap "Clients"; sleep 1; tap "Add client"; sleep 1; fillin "Name of the person" "Kumar"; tap "Save"; sleep 2

say "--- a spoken invoice, issued by hand"
office; words "Create an invoice for Kumar 1180.50"; tap "Speak English"; sleep 3; tap "Prepare"; sleep 2; find_text "1180.5"; sees "1180.5"; shot v3-invoice
fillin "Description" "Website"; tap "Save draft"; sleep 2; tap "Issue invoice"; sleep 1; tap "Issue"; sleep 2; find_text "INV-"; sees "INV-"; NUMBER=$(dump | grep -oE 'INV-[0-9]+-[0-9]+' | head -1); say "invoice: $NUMBER"

say "--- the simulated UPI app claims success"
adb logcat -c; tap "Open UPI app"; sleep 2; shot p1-upi; sees "SIMULATED UPI APP"; sleep 7
logged "upi pa=example@okbank" "the UPI ID arrives"; logged "upi am=1180.50" "the exact amount arrives"; logged "upi cu=INR" "the currency arrives"; logged "upi tn=$NUMBER" "the invoice number arrives"
sees "Whether money arrived is shown only by your bank"; shot p2-back; tap "Understood"; top; sees "Open, open"; shot p3-still-open
if dump | grep -q 'text="Paid"'; then fail "a claimed success books nothing"; else pass "a claimed success books nothing"; fi

say "--- a spoken payment in Tamil"
office; words "Kumar 500 UPI பணம் வந்தது"; tap "Speak Tamil"; sleep 3; logged "language=ta-IN" "Tamil is asked for"; sees "பணம் வந்தது"; tap "Prepare"; sleep 2; find_text 'text="500'; sees 'text="500'; shot v4-tamil-payment
office; tap "Payments"; sleep 1; sees "No payments here."; shot v5-no-payment

say "--- the assistant's microphone"
adb shell am force-stop $APP; start 5; tap "AI Agents"; sleep 2; words "Payment of 700 received from Kumar in cash"; desc "Speak English"; sees "Payment of 700 received from Kumar in cash"; shot v6-assistant
if dump | grep -qF "I prepared the payment"; then fail "the assistant waits for Send"; else pass "the assistant waits for Send"; fi
desc "Send"; find_text "I prepared the payment"; sees "I prepared the payment"; shot v7-answer
office; tap "Payments"; sleep 1; sees "No payments here."
words ""; adb shell am force-stop $APP; start 5; tap "AI Agents"; sleep 2; desc "Speak Tamil"; alive "a cancelled recording changes nothing"

say "--- the UPI app is gone again"
adb uninstall test.phoneapps >/dev/null; office; tap "Invoices"; sleep 1; tap "Kumar, ₹1,180.50"; sleep 1; tap "Open UPI app"; sees "There is no UPI app on this phone"
CRASH=$(adb logcat -b crash -d | grep -A12 "$APP" | head -30)
if [ -z "$CRASH" ]; then pass "no crash in the system log"; else fail "no crash in the system log"; say "$CRASH"; fi
exit $FAILED
