#!/usr/bin/env bash
# Proves that outage and recovery alerts reach a closed app on a locked, sleeping phone. The outage is simulated.
# Usage: alert-check.sh APK OUTPUT_DIR     (needs an emulator image that allows adb root)
set -u
APK=$1 OUT=$2 APP=in.karthik.sitepulse FAILED=0
mkdir -p "$OUT"; REPORT=$OUT/alerts.txt; : > "$REPORT"
# shellcheck source=device-lib.sh
. "$(dirname "$0")/device-lib.sh"
WORK=$(mktemp -d); PIN=1937; PERIOD=900
control() { curl -s "http://127.0.0.1:8088/$1"; }
clock() { date -u +%H:%M:%S; }
shade() { adb shell dumpsys notification --noredact | tr -d '\r'; }
has_alert() { shade | grep -qF "$1"; }
asleep() { adb shell dumpsys deviceidle get deep | tr -d '\r'; }
locked() { adb shell dumpsys window | grep -qE 'mDreamingLockscreen=true|isKeyguardShowing=true|mShowingLockscreen=true' || adb shell dumpsys activity activities | grep -q 'mKeyguardShowing=true'; }
timers() { adb shell dumpsys alarm | tr -d '\r' | grep -c "$APP/.work.AlertAlarmReceiver"; }
unlock() { adb shell input keyevent WAKEUP; sleep 1; adb shell wm dismiss-keyguard; sleep 1; adb shell input text $PIN; adb shell input keyevent ENTER; sleep 3; }
sleep_phone() { adb shell input keyevent SLEEP; sleep 3; adb shell dumpsys battery unplug >/dev/null; adb shell dumpsys deviceidle enable all >/dev/null; adb shell dumpsys deviceidle force-idle deep >/dev/null; sleep 2; }
close_app() { # what a person does: home, recent apps, swipe the app away
  adb shell input keyevent HOME; sleep 2; adb shell input keyevent APP_SWITCH; sleep 3; shot "$1-recents"
  adb shell input swipe 540 1100 540 100 150; sleep 3; adb shell input keyevent HOME; sleep 5
  adb shell am kill $APP; sleep 2; }
wait_alert() { # text, seconds
  local end=$((SECONDS + $2)); while [ $SECONDS -lt $end ]; do has_alert "$1" && return 0; sleep 10; done; return 1; }

# A certificate that only this emulator trusts, because the released app accepts https only.
openssl req -x509 -newkey rsa:2048 -nodes -days 2 -subj "/CN=Site Pulse test" -addext "subjectAltName=IP:10.0.2.2" \
  -keyout "$WORK/key.pem" -out "$WORK/cert.pem" 2>/dev/null
python3 "$(dirname "$0")/alert-test-server.py" "$WORK/cert.pem" "$WORK/key.pem" "$WORK/test.db" $PERIOD > "$OUT/server.log" 2>&1 & SERVER=$!
trap 'kill $SERVER 2>/dev/null' EXIT
adb root >/dev/null; sleep 3; adb wait-for-device
trust() {
  adb push "$WORK/cert.pem" "/data/local/tmp/$(openssl x509 -subject_hash_old -noout -in "$WORK/cert.pem").0" >/dev/null
  # The app's own list contains the live restaurant. This test must not touch it, so its addresses lead nowhere here.
  printf '127.0.0.1 localhost\n::1 ip6-localhost\n127.0.0.1 amuthasurabirestaurant.in\n127.0.0.1 www.amuthasurabirestaurant.in\n127.0.0.1 ams-eight-topaz.vercel.app\n127.0.0.1 am-one-topaz.vercel.app\n' > "$WORK/hosts"
  adb push "$WORK/hosts" /data/local/tmp/hosts >/dev/null
  adb shell 'C=/system/etc/security/cacerts; mkdir -p /data/local/tmp/ca; cp $C/* /data/local/tmp/ca/; mount -t tmpfs tmpfs $C; cp /data/local/tmp/ca/* /data/local/tmp/*.0 $C/; chmod 644 $C/*; chcon u:object_r:system_file:s0 $C $C/*; chmod 644 /data/local/tmp/hosts; chcon u:object_r:system_file:s0 /data/local/tmp/hosts; mount --bind /data/local/tmp/hosts /system/etc/hosts'
}
trust
say "Android $(adb shell getprop ro.build.version.release | tr -d '\r'), restaurant blocked in this test: $(adb shell ping -c1 -W2 amuthasurabirestaurant.in | head -1 | tr -d '\r')"

adb install "$APK" >/dev/null; adb logcat -c; adb shell locksettings set-pin $PIN >/dev/null
start 8; tap "More"; tap "Cloud backend"
field 1 "10.0.2.2:8443"; adb shell input keyevent BACK; sleep 1; field 2 "$(control code)"; adb shell input keyevent BACK; sleep 1
tap "Connect"; sleep 8; shot a1-connected; sees "Connected"
adb shell input keyevent BACK; sleep 1

say "--- 0. Social post with approval, against a simulated Facebook"
tap "Marketing"; tap "Social media"; sleep 4; sees "Practice Page, Facebook Page"; shot s1-social
tap "Write a post"; field 1 "Hello"; adb shell input keyevent BACK; sleep 1; tap "Practice Page"; tap "Save draft"; sleep 5; sees "Nothing is posted before you approve it"
if [ "$(control sent)" = 0 ]; then pass "a draft is not sent"; else fail "a draft is not sent"; fi
tap "Approve"; sleep 1; sees "It goes to Practice Page on"; shot s2-preview; tap "Approve"; sleep 5; find_text "Approved, not sent yet"; sees "Approved, not sent yet"; shot s3-approved
if [ "$(control sent)" = 0 ]; then pass "an approved post waits for its time"; else fail "an approved post waits for its time"; fi
tap "Edit"; field 1 "Again"; adb shell input keyevent BACK; sleep 1; tap "Save draft"; sleep 5; find_text 'text="Draft"'; sees 'text="Draft"'; shot s4-edited
adb shell input keyevent BACK; sleep 1

say "--- 0b. Posts from one sentence, with a simulated AI"
tap "Marketing"; tap "Social media"; sleep 3; tap "Write with AI"; field 1 "Post%sabout%smy%sQR%smenu"; adb shell input keyevent BACK; sleep 1; tap "Write the posts"
find_text "Connect an AI provider under More first"; sees "Connect an AI provider under More first"; shot w1-no-ai
adb shell input keyevent BACK; sleep 1; adb shell input keyevent BACK; sleep 1; tap "More"; tap "AI provider"
field 1 "https://10.0.2.2:8443/ai"; adb shell input keyevent BACK; sleep 1; field 2 "simulated"; adb shell input keyevent BACK; sleep 1; tap "Test and save"; sleep 4
for _ in 1 2; do adb shell input swipe 540 600 540 1800 150; done; sleep 1; sees "Connected. The test question was answered."; shot w2-ai
adb shell input keyevent BACK; sleep 1; tap "Marketing"; tap "Social media"; sleep 3; tap "Write with AI"; field 1 "Post%sabout%smy%sQR%smenu"; adb shell input keyevent BACK; sleep 1; shot w3-prompt
tap "1 idea"; tap "Write the posts"; sleep 14; find_text "A waiter tells a table"; sees "A waiter tells a table"; shot w4-posts
find_text "#SmallBusiness"; sees "#SmallBusiness"
tap "Save as drafts (3)"; sleep 8; find_text "The pasta is finished, and the guests"; sees "The pasta is finished, and the guests"; shot w5-saved
if [ "$(control sent)" = 0 ]; then pass "written posts are only drafts, nothing is sent"; else fail "written posts are only drafts, nothing is sent"; fi
adb shell input keyevent BACK; sleep 1; tap "More"; tap "Time machine"; sleep 4; sees "From the checks of your backend"; shot s5-time; adb shell input keyevent BACK; sleep 1
for _ in 1 2 3; do adb shell input swipe 540 600 540 1800 150; done; sleep 1
tap "Alerts with the app closed"; sleep 2; sees "Exact timers are allowed"; shot a2-before
say "next request: $(dump | grep -oE 'Next: [^"]+')"

say "--- 1. App closed, process ended, phone locked, deep sleep"
close_app b; sleep_phone
if [ -z "$(adb shell pidof $APP)" ]; then pass "the app is not running"; else say "note: Android kept the process $(adb shell pidof $APP | tr -d '\r')"; fi
if locked; then pass "the phone is locked"; else fail "the phone is locked"; fi
if [ "$(asleep)" = IDLE ]; then pass "the phone is in deep sleep"; else fail "the phone is in deep sleep ($(asleep))"; fi
if [ "$(timers)" -gt 0 ]; then pass "a timer is registered with Android"; else fail "a timer is registered with Android"; fi
control break >/dev/null; say "$(clock) simulated outage begins"
if wait_alert "Practice shop: Website unavailable" $((PERIOD * 2)); then pass "outage alert arrived at $(clock), sleep state $(asleep)"; else fail "outage alert arrived"; fi
adb shell input keyevent WAKEUP; sleep 2; shot b2-lockscreen-outage; adb shell input keyevent SLEEP; sleep 2; adb shell dumpsys deviceidle force-idle deep >/dev/null
adb shell am kill $APP; sleep 2
control fix >/dev/null; say "$(clock) simulated repair"
if wait_alert "Practice shop is working again" $((PERIOD * 2)); then pass "recovery alert arrived at $(clock), sleep state $(asleep)"; else fail "recovery alert arrived"; fi
say "backend queue (id, time, title):"; control queue | sed 's/^/  /' | tee -a "$REPORT"; say ""
say "alerts seen by Android: $(shade | grep -oE 'android.title=String \([^)]*(Practice|Site Pulse)[^)]*\)' | sort | uniq -c | tr '\n' '|')"
adb shell input keyevent WAKEUP; sleep 2; shot b3-lockscreen-recovery
unlock; start 6; adb shell input keyevent BACK; sleep 1; start 4; tap "More"; tap "Alerts with the app closed"; sleep 3; shot b4-proof
PROOF=$(dump | grep -oE 'Arrived by itself[^"]+|Fetched while[^"]+' | head -1); say "the app says: $PROOF"
if grep -q "Arrived by itself (timer): app closed, phone locked, deep sleep" <<<"$PROOF"; then pass "the app recorded a hands-free arrival by the timer"; else fail "the app recorded a hands-free arrival by the timer"; fi

say "--- 2. Force stop: nothing may be claimed to arrive"
adb shell am force-stop $APP; sleep 2; adb shell service call notification 1 >/dev/null
if [ "$(timers)" = 0 ]; then pass "force stop removed the timer, as Android intends"; else fail "force stop removed the timer"; fi
sleep_phone; BEFORE=$(control queue | wc -l); control break >/dev/null; say "$(clock) simulated outage begins"
END=$((SECONDS + PERIOD + 180)); while [ $SECONDS -lt $END ]; do sleep 20; done
AFTER=$(control queue | wc -l)
if [ "$AFTER" -gt "$BEFORE" ] && [ -z "$(adb shell pidof $APP)" ]; then pass "confirmed limit: the backend reported an outage, and the force-stopped app stayed silent"; else fail "force stop test (queue $BEFORE to $AFTER, process $(adb shell pidof $APP))"; fi
unlock; start 12; if shade | grep -c "Practice shop: Website unavailable" >/dev/null; then pass "the missed alert appears after the app is opened"; else fail "the missed alert appears after the app is opened"; fi
tap "More"; tap "Alerts with the app closed"; sleep 2; find_text "Android had stopped Site Pulse"; sees "Android had stopped Site Pulse"; shot c1-force-stop
if [ "$(timers)" -gt 0 ]; then pass "opening the app starts the timer again"; else fail "opening the app starts the timer again"; fi

say "--- 3. Live watch"
find_text "Live watch"; tap "Live watch"; sleep 3; shot d1-live-watch
adb shell input keyevent HOME; sleep 2; adb shell input keyevent APP_SWITCH; sleep 3; adb shell input swipe 540 1100 540 100 150; sleep 3; adb shell input keyevent HOME; sleep 20
if [ -n "$(adb shell pidof $APP)" ] && adb shell dumpsys activity services $APP | grep -A25 LiveWatchService | grep -q "isForeground=true"; then pass "live watch keeps running after the app is swiped away"; else fail "live watch keeps running after the app is swiped away"; fi

say "--- 4. Restart of the phone, without opening the app"
adb shell am kill $APP; adb reboot; sleep 20; adb wait-for-device; for _ in $(seq 60); do [ "$(adb shell getprop sys.boot_completed | tr -d '\r')" = 1 ] && break; sleep 5; done; sleep 20
say "timers before the first unlock: $(timers)"
adb shell input keyevent WAKEUP; sleep 2; adb shell input keyevent 82; sleep 2; adb shell input text $PIN; adb shell input keyevent ENTER
for _ in $(seq 24); do sleep 5; [ "$(timers)" -gt 0 ] && break; done
if [ "$(timers)" -gt 0 ]; then pass "the timer is back after a restart and the first unlock"; else fail "the timer is back after a restart and the first unlock"; fi
CRASH=$(adb logcat -b crash -d | grep -A12 "$APP" | head -40)
if [ -z "$CRASH" ]; then pass "no crash in the system log"; else fail "no crash in the system log"; say "$CRASH"; fi
exit $FAILED
