#!/usr/bin/env bash
# Installs the previous release, updates it to the new APK, and walks through the app on an emulator.
# Usage: device-check.sh OLD_APK NEW_APK OUTPUT_DIR
set -u
OLD=$1 NEW=$2 OUT=$3 APP=in.karthik.sitepulse FAILED=0
mkdir -p "$OUT"; REPORT=$OUT/device.txt; : > "$REPORT"
say() { echo "$1" | tee -a "$REPORT"; }
pass() { say "PASS $1"; }
fail() { say "FAIL $1"; FAILED=1; }
shot() { adb exec-out screencap -p > "$OUT/$1.png"; }
dump() { adb shell uiautomator dump /sdcard/ui.xml >/dev/null 2>&1; adb exec-out cat /sdcard/ui.xml; }
start() { adb shell am start -W -n $APP/.MainActivity >/dev/null; sleep "${1:-6}"; }
alive() { if [ -n "$(adb shell pidof $APP)" ]; then pass "$1"; else fail "$1"; fi; }
sees() { if dump | grep -qF "$1"; then pass "shows \"$1\""; else fail "shows \"$1\""; fi; }
# GitHub limits the shared address of the test servers, so being told about that limit is a correct answer too.
answered() { local screen; screen=$(dump); if grep -qF "$1" <<<"$screen"; then pass "shows \"$1\""
  elif grep -q "hourly limit" <<<"$screen"; then pass "explains GitHub's hourly limit"; else fail "shows \"$1\""; fi; }
tap() { # taps the centre of the last element with this text, because the bottom bar comes last
  local b; b=$(dump | tr '>' '\n' | grep -F "text=\"$1\"" | tail -1 | sed -nE 's/.*bounds="\[([0-9]+),([0-9]+)\]\[([0-9]+),([0-9]+)\]".*/\1 \2 \3 \4/p')
  if [ -z "$b" ]; then fail "finds \"$1\" to tap"; return; fi
  # shellcheck disable=SC2086
  set -- $b; adb shell input tap $((($1 + $3) / 2)) $((($2 + $4) / 2)); sleep 2
}

# scrolls down until the text is on the screen
find_text() { for _ in 1 2 3 4 5 6 7 8; do dump | grep -qF "$1" && return; adb shell input swipe 540 1500 540 1000 300; sleep 1; done; }

adb logcat -c
adb install "$OLD" >/dev/null && start && alive "previous release opens"
tap "Check all now"; sleep 45
BEFORE=$(adb shell dumpsys package $APP | grep -m1 versionCode)
if adb install -r "$NEW" 2>&1 | grep -q Success; then pass "update installs over the previous release"; else fail "update installs over the previous release"; fi
say "before: $BEFORE"; say "after: $(adb shell dumpsys package $APP | grep -m1 versionCode)"
start; alive "updated app opens"; shot 01-after-update
tap "Check everything"; sleep 100; shot 02-home
sees "Amutha Surabi"
tap "Business health"; sees "Domains and certificates"; shot 37-business; adb shell input keyevent BACK; sleep 1
tap "Amutha Surabi"; shot 03-site
tap "Visual inspection"; sees "Connect the backend"; shot 04-visual
adb shell input keyevent BACK; sleep 2
for _ in 1 2 3; do adb shell input swipe 540 1600 540 400 300; sleep 1; done; shot 05-site-more
for _ in 1 2 3 4; do dump | grep -qF 'text="Edit checks"' && break; adb shell input swipe 540 1600 540 600 300; sleep 1; done
tap "Edit checks"; sees "Text that must be on the page"; shot 06-edit
adb shell input keyevent BACK; sleep 2
tap "Home"; adb shell input keyevent BACK; sleep 1
if dump | grep -qF "Incidents: "; then T=$(dump | grep -oE 'Incidents: [^"]+' | head -1); tap "$T"; shot 07-incidents
say "incidents seen: $(dump | tr '>' '\n' | sed -nE 's/.* text="([^"]+)".*/\1/p' | head -8 | tr '\n' '|')"; adb shell input keyevent BACK; sleep 1; else fail "shows the incidents panel"; fi
tap "Websites"; shot 08-websites
tap "AI Agents"; tap "Generate my report"; sleep 3; sees "websites are working"; shot 12-assistant
tap "Check my databases"; sleep 12; answered "watchdog last ran"; shot 13-databases
tap "Agents"; sees "Pause all agents"; shot 14-agents
tap "Home"; tap "Amutha Surabi (main domain)"; sleep 8
adb shell input swipe 540 1600 540 700 300; sleep 1; shot 21-domain
if dump | grep -qE "Date from the registry|registry|renewal date"; then pass "shows the domain panel: $(dump | grep -oE 'Renew before [^"]+|The registry [^"]+|The renewal [^"]+' | head -1)"; else fail "shows the domain panel"; fi
tap "Page speed"; tap "Measure now"; sleep 25; sees "First content visible"; say "speed: $(dump | grep -oE '(Main content visible|First content visible|Completely loaded|This phone.s browser)[^"]*' | tr '\n' '|')"; shot 22-speed
adb shell input keyevent BACK; sleep 1; adb shell input keyevent BACK; sleep 1
tap "Marketing"; sees "What to do next"; shot 17-marketing; find_text "Restaurant QR Menu Software"; sees "Restaurant QR Menu Software"; find_text "Planned, not in any advertisement"; sees "Planned, not in any advertisement"; shot 42-product
for _ in 1 2 3 4; do adb shell input swipe 540 800 540 1700 300; done; sleep 1
tap "Advertisement designer"; sleep 4; sees "Share PNG"; shot 18-ad
adb shell input keyevent BACK; sleep 1
find_text 'text="Market this software"'; tap "Market this software"; sees "Prepare campaign"; tap "Italian"; sees "Let somebody who speaks"; find_text 'text="Prepare campaign"'; tap "Prepare campaign"; sleep 2; sees "Design a poster for this"; shot 19-campaign
adb shell input keyevent BACK; sleep 1
adb shell input swipe 540 800 540 1700 300; adb shell input swipe 540 800 540 1700 300; sleep 1
find_text "Portfolio and case studies"; tap "Portfolio and case studies"; tap "Add a project"; sees "The customer allowed me to use their name"; shot 38-project
adb shell input keyevent BACK; sleep 1; adb shell input keyevent BACK; sleep 1
find_text 'text="Slides and carousel"'; tap "Slides and carousel"; sleep 8; sees "slides, written from your software"; shot 39-carousel
tap "Presentation"; sleep 8; sees "Share PDF"; shot 40-presentation; tap "Share PDF"; sleep 5; shot 41-share
adb shell input keyevent BACK; sleep 1; dump | grep -qF "Slides for" && adb shell input keyevent BACK; sleep 1
for _ in 1 2 3; do adb shell input swipe 540 800 540 1700 300; done; sleep 1
find_text 'text="What is new"'; tap "What is new"; sleep 6; find_text "News, one per line"; sees "News, one per line"; shot 43-news; adb shell input keyevent BACK; sleep 1
for _ in 1 2 3 4; do adb shell input swipe 540 800 540 1700 300; done; sleep 1
find_text "Leads and quotations"; tap "Leads and quotations"; tap "Add lead"; sees "Phone with country code"; shot 20-lead
adb shell input keyevent BACK; adb shell input keyevent BACK; sleep 1
tap "More"; shot 09-more; find_text "Background checks"; sees "Background checks"
for _ in 1 2 3; do dump | grep -qF "Schedule: active" && break; adb shell input swipe 540 1500 540 1000 300; sleep 1; done
sees "Schedule: active"
adb shell input keyevent BACK; sleep 1; sees "All sites"; tap "More"
tap "Demo for customers"; sleep 4; sees "Break the menu"; shot 33-demo
tap "Break the menu"; sleep 2; sees "Restaurant menu unavailable"; shot 34-demo-broken
tap "Incidents"; sees "What helped: The free database"; shot 35-demo-incidents
tap "Business"; sees "Do this first"; shot 36-demo-business
if dump | grep -qiE "amutha|surabi|eagle"; then fail "demo hides real websites"; else pass "demo hides real websites"; fi
tap "Close"; tap "Backup"; sees "Save a backup"; shot 23-backup
adb shell input keyevent BACK; sleep 2
tap "Notifications"; sees "Quiet hours"; shot 15-notifications
adb shell input keyevent BACK; sleep 2
tap "GitHub and app updates"; sleep 15; answered "Site Pulse app"; shot 16-github
if dump | grep -qF "could not be reached"; then
  say "GitHub from the runner: $(getent hosts api.github.com | head -2 | tr '\n' ' ') HTTP $(curl -sS -m 10 -o /dev/null -w '%{http_code} %{remote_ip}' https://api.github.com/ 2>&1)"
  say "GitHub from the phone: $(adb shell 'ping -c1 -W3 api.github.com 2>&1 | head -1; for h in api.github.com github.com vercel.com; do echo | nc -w5 $h 443 >/dev/null 2>&1 && echo "$h:443 open" || echo "$h:443 closed"; done' | tr -d '\r' | tr '\n' ' ')"
fi
adb shell input keyevent BACK; sleep 2
tap "Cloud backend"; sees "Pairing code"; shot 10-cloud
adb shell input keyevent BACK; sleep 2
find_text 'text="Run a background check"'; tap "Run a background check"; sleep 100
if adb shell dumpsys jobscheduler | grep -q "$APP"; then pass "a background job is registered with Android"; else fail "a background job is registered with Android"; fi
find_text "Last background check: "; shot 11-background
if dump | grep -qE "Last background check: [0-9]"; then pass "background check ran"; else fail "background check ran"; fi
adb shell am force-stop $APP; start 4; tap "More"
for _ in 1 2 3 4 5 6 7 8; do dump | grep -qF 'text="Light"' && break; adb shell input swipe 540 1500 540 1000 300; sleep 1; done
tap "Light"; find_text "Keep history for"; sees "Keep history for"; shot 24-light-more; tap "Home"; shot 25-light-home; tap "Amutha Surabi"; shot 26-light-site; tap "Marketing"; shot 27-light-marketing
tap "AI Agents"; tap "Generate my report"; sleep 3; shot 28-light-assistant
adb shell settings put system font_scale 1.6; sleep 4; start 4; tap "Home"; shot 29-large-home; tap "Amutha Surabi"; shot 30-large-site; tap "Marketing"; shot 31-large-marketing; tap "More"; shot 32-large-more
alive "works with large text"; adb shell settings put system font_scale 1.0; sleep 3
if adb shell dumpsys appwidget | grep -qE "$APP/($APP)?\.work\.StatusWidget"; then pass "Android offers the home screen widget"; else fail "Android offers the home screen widget"; fi
say "widget: $(adb shell dumpsys appwidget | grep -m1 StatusWidget | cut -c1-200)"
adb shell am force-stop $APP; start 4; alive "opens again after being closed"
CRASH=$(adb logcat -b crash -d | grep -A12 "$APP" | head -40)
if [ -z "$CRASH" ]; then pass "no crash in the system log"; else fail "no crash in the system log"; say "$CRASH"; fi
exit $FAILED
