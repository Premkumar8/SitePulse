#!/usr/bin/env bash
# Installs the previous release, updates it to the new APK, and walks through the app on an emulator.
# Usage: device-check.sh OLD_APK NEW_APK OUTPUT_DIR
set -u
OLD=$1 NEW=$2 OUT=$3 APP=in.karthik.sitepulse FAILED=0
mkdir -p "$OUT"; REPORT=$OUT/device.txt; : > "$REPORT"
. "$(dirname "$0")/device-lib.sh"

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
tap "Business opportunities"; sleep 2; sees "Continue there"; shot 71-answer
tap "Agents"; sees "Pause all agents"; shot 14-agents
tap "Home"; tap "Amutha Surabi (main domain)"; sleep 8
for _ in $(seq 10); do dump | grep -qE "Renew before|The registry|The renewal" && break; adb shell input swipe 540 1500 540 1000 300; sleep 1; done; shot 21-domain
if dump | grep -qE "Date from the registry|registry|renewal date"; then pass "shows the domain panel: $(dump | grep -oE 'Renew before [^"]+|The registry [^"]+|The renewal [^"]+' | head -1)"; else fail "shows the domain panel"; fi
tap "Page speed"; tap "Measure now"; sleep 25; sees "First content visible"; say "speed: $(dump | grep -oE '(Main content visible|First content visible|Completely loaded|This phone.s browser)[^"]*' | tr '\n' '|')"; shot 22-speed
adb shell input keyevent BACK; sleep 1; adb shell input keyevent BACK; sleep 1
tap "Home"; find_text 'text="Eagle Hub"'; tap "Eagle Hub"; sleep 1; tap "Dependency map"; sees "Without it: The whole website"; shot 70-map; adb shell input keyevent BACK; sleep 1; find_text 'text="Security check"'; tap "Security check"; tap "Check now"; sleep 10
if dump | grep -qE "serious problem|could not be opened"; then pass "security check answers: $(dump | grep -oE '(No|[0-9]+) serious problem[^"]*|The page could not be opened' | head -1)"; else fail "security check answers"; fi; shot 44-security
adb shell input keyevent BACK; sleep 1; find_text 'text="Visitor tests"'; tap "Visitor tests"; tap "Add a test"; sees "Name, such as Dinner menu opens"; shot 45-journey
field 1 "Opens"; adb shell input keyevent BACK; sleep 1; field 3 "Eagle"; adb shell input keyevent BACK; sleep 1; tap "Save"; tap "Run test"; sleep 25; shot 49-journey-run
JOURNEY=$(dump | grep -oE 'Passed [0-9][^"]+|Failed at step[^"]+' | head -1); if grep -q Passed <<<"$JOURNEY"; then pass "runs a visitor test: $JOURNEY"; else fail "runs a visitor test ($JOURNEY)"; fi
 adb shell input keyevent BACK; sleep 1; tap "Home"
tap "Marketing"; tap "Market research"; field 1 "Bari"; adb shell input keyevent BACK; sleep 1; tap "Count"; sleep 45; shot 50-research
MARKET=$(dump | grep -oE '[0-9]+ on the map in Bari[^"]+|OpenStreetMap did not answer' | head -1); say "market research: $MARKET"; if grep -q "on the map" <<<"$MARKET"; then pass "counts businesses on OpenStreetMap"; elif [ -n "$MARKET" ]; then pass "explains that OpenStreetMap did not answer"; else fail "market research answers"; fi
adb shell input keyevent BACK; sleep 1; for _ in 1 2 3 4 5; do adb shell input swipe 540 600 540 1800 150; done; sleep 1
tap "Sales numbers"; sees "Connect your system"; find_text "Address of the dashboard"; sees "Address of the dashboard"; shot 55-sales; adb shell input keyevent BACK; sleep 1; for _ in 1 2 3; do adb shell input swipe 540 600 540 1800 150; done; sleep 1
sees "What to do next"; shot 17-marketing
tap "Social media"; sees "Planned posts need your cloud backend"; shot 67-social; adb shell input keyevent BACK; sleep 1
tap "Campaign analytics"; sees "too few to compare channels"; shot 68-analytics; adb shell input keyevent BACK; sleep 1
tap "Business ideas"; sees "Research a city"; find_text "of 100"; sees "of 100"; shot 69-ideas; adb shell input keyevent BACK; sleep 1
for _ in 1 2 3; do adb shell input swipe 540 600 540 1800 150; done; sleep 1
 find_text "Restaurant QR Menu Software"; sees "Restaurant QR Menu Software"; find_text "Planned, not in any advertisement"; sees "Planned, not in any advertisement"; shot 42-product
for _ in 1 2 3 4; do adb shell input swipe 540 800 540 1700 300; done; sleep 1
tap "Advertisement designer"; sleep 4; sees "Share PNG"; shot 18-ad
adb shell input keyevent BACK; sleep 1
find_text 'text="Market this software"'; tap "Market this software"; sees "Where you post"; tap "Italian"; sees "Let somebody who speaks"; find_text 'text="Prepare campaign"'; sees "Prepare campaign"; tap "Prepare campaign"; sleep 2; sees "Design a poster for this"; shot 19-campaign
adb shell input keyevent BACK; sleep 1
adb shell input swipe 540 800 540 1700 300; adb shell input swipe 540 800 540 1700 300; sleep 1
find_text "Portfolio and case studies"; tap "Portfolio and case studies"; tap "Add a project"; sees "The customer allowed me to use their name"; shot 38-project
adb shell input keyevent BACK; sleep 1; adb shell input keyevent BACK; sleep 1
find_text 'text="Slides and carousel"'; tap "Slides and carousel"; sleep 8; sees "slides, written from your software"; shot 39-carousel
find_text 'text="Share as video"'; tap "Share as video"; for _ in $(seq 30); do sleep 5; dump | grep -q "Making the video" || break; done; sleep 2; shot 46-video-share
adb root >/dev/null 2>&1; sleep 3; adb wait-for-device; adb pull /data/data/$APP/cache/share/reel.mp4 "$OUT/reel.mp4" >/dev/null 2>&1; adb unroot >/dev/null 2>&1; sleep 3; adb wait-for-device
adb shell input keyevent BACK; sleep 2; dump | grep -qF "Slides for" || start 3
find_text "Video ready"; VIDEO=$(dump | grep -oE 'Video ready[^"]+|This phone could not[^"]+|The video [^"]+' | head -1); if grep -q "Video ready" <<<"$VIDEO" && [ -s "$OUT/reel.mp4" ]; then pass "makes a video: $VIDEO"; else fail "makes a video ($VIDEO)"; fi
for _ in 1 2 3; do adb shell input swipe 540 800 540 1700 300; done; sleep 1
tap "Presentation"; sleep 8; sees "Share PDF"; shot 40-presentation; tap "Share PDF"; sleep 5; shot 41-share
adb shell input keyevent BACK; sleep 1; dump | grep -qF "Slides for" && adb shell input keyevent BACK; sleep 1
for _ in 1 2 3; do adb shell input swipe 540 800 540 1700 300; done; sleep 1
find_text 'text="What is new"'; tap "What is new"; sleep 6; find_text "News, one per line"; sees "News, one per line"; shot 43-news; adb shell input keyevent BACK; sleep 1
for _ in 1 2 3 4; do adb shell input swipe 540 800 540 1700 300; done; sleep 1
find_text "Leads and quotations"; tap "Leads and quotations"; tap "Add lead"; sees "Phone with country code"; shot 20-lead
adb shell input keyevent BACK; adb shell input keyevent BACK; sleep 1
tap "More"; find_text 'text="Free plan limits"'; tap "Free plan limits"; sees "Database compute this month"; shot 47-quotas; adb shell input keyevent BACK; sleep 1
find_text 'text="AI provider"'; tap "AI provider"; sees "Everything works without AI"; shot 48-ai; adb shell input keyevent BACK; sleep 1
for _ in 1 2 3; do adb shell input swipe 540 800 540 1700 300; done; sleep 1
shot 09-more; find_text "Background checks"; sees "Background checks"
for _ in 1 2 3; do dump | grep -qF "Schedule: active" && break; adb shell input swipe 540 1500 540 1000 300; sleep 1; done
sees "Schedule: active"
adb shell input keyevent BACK; sleep 1; sees "All sites"; tap "More"
tap "Demo for customers"; sleep 4; sees "Break the menu"; shot 33-demo
tap "Break the menu"; sleep 2; sees "Restaurant menu unavailable"; shot 34-demo-broken
tap "Incidents"; sees "What helped: The free database"; shot 35-demo-incidents
tap "Business"; sees "Do this first"; shot 36-demo-business
if ! dump | grep -qF "Do this first"; then fail "demo is open while looking for real names"; elif dump | grep -qiE "amutha|surabi|eagle"; then fail "demo hides real websites"; else pass "demo hides real websites"; fi
# Recording: refused, then the guided tour, then leaving the app must end it.
tap "Record this demo"; sees "also notifications that appear"; shot 60-record-consent; tap "Cancel"
if adb shell dumpsys activity services $APP | grep -q DemoRecordingService; then fail "nothing is recorded without consent"; else pass "nothing is recorded without consent"; fi
tap "Record this demo"; tap "I agree, play the tour"; sleep 3; shot 61-record-android; tap "START NOW"; sleep 3
if adb shell dumpsys activity services $APP | grep -A25 DemoRecordingService | grep -q "isForeground=true"; then pass "recording shows its notification"; else fail "recording shows its notification"; fi
shot 62-recording
for _ in $(seq 25); do dump | grep -q "Recording ready" && break; sleep 3; done; shot 63-record-ready
VIDEO=$(dump | grep -oE 'Recording ready[^"]+|This phone could not start[^"]+|The recording was[^"]+' | head -1)
if grep -qE "ready: (1[5-9]|[2-9][0-9]) seconds" <<<"$VIDEO"; then pass "records the guided demo: $VIDEO"; else fail "records the guided demo ($VIDEO)"; fi
tap "Share video"; sleep 3; if dump | grep -qF 'package="in.karthik.sitepulse"'; then fail "offers to share the recording"; else pass "offers to share the recording"; fi; shot 64-record-share
adb shell input keyevent BACK; sleep 2
adb root >/dev/null 2>&1; sleep 3; adb wait-for-device; R=$(adb shell "ls /data/data/$APP/cache/share/ | grep site-pulse-demo" | tr -d '\r' | head -1); adb pull "/data/data/$APP/cache/share/$R" "$OUT/demo.mp4" >/dev/null 2>&1; adb unroot >/dev/null 2>&1; sleep 3; adb wait-for-device
if [ "$(stat -c%s "$OUT/demo.mp4" 2>/dev/null || echo 0)" -gt 50000 ] && head -c 12 "$OUT/demo.mp4" | grep -q ftyp; then pass "the recording is a real MP4"; else fail "the recording is a real MP4"; fi
dump | grep -qF "Recording ready" || { start 3; }
tap "Delete"; tap "Record this demo"; tap "I agree, I show it myself"; sleep 2; tap "START NOW"; sleep 5; adb shell input keyevent HOME; sleep 4
if adb shell dumpsys activity services $APP | grep -q DemoRecordingService; then fail "leaving the app ends the recording"; else pass "leaving the app ends the recording"; fi
start 3; sees "Recording ready"; tap "Delete"; sees "Record this demo"
tap "Close"; tap "Reports"; tap "Write a report now"; sleep 12; sees "websites are working"; shot 65-reports; adb shell input keyevent BACK; sleep 1
tap "Time machine"; sleep 3; sees "From the checks of this phone"; shot 66-time; adb shell input keyevent BACK; sleep 1
tap "Backup"; sees "Save a backup"; shot 23-backup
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
tap "தமிழ்"; sleep 2; sees "மேலும்"; shot 51-tamil-more; tap "முகப்பு"; sleep 2; sees "அனைத்தையும் சரிபார்"; shot 52-tamil-home; tap "விளம்பரம்"; shot 53-tamil-marketing; tap "மேலும்"; tap "Italiano"; sleep 2; tap "Home"; sees "Controlla tutto"; shot 54-italian-home; tap "Altro"; tap "English"; sleep 1; sees "Language"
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
