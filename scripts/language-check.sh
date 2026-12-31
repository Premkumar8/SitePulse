#!/usr/bin/env bash
# Walks through My business in Tamil and Italian and takes pictures for a reviewer. Usage: language-check.sh APK OUTPUT_DIR
set -u
APK=$1 OUT=$2 APP=in.karthik.sitepulse FAILED=0
mkdir -p "$OUT"; REPORT=$OUT/language.txt; : > "$REPORT"
# shellcheck source=device-lib.sh
. "$(dirname "$0")/device-lib.sh"
back() { adb shell input keyevent BACK; sleep 1; }
top() { for _ in 1 2 3 4 5; do adb shell input swipe 540 600 540 1900 120; done; sleep 1; }
adb root >/dev/null; sleep 3; adb wait-for-device; adb shell settings put global hide_error_dialogs 1
{ echo '127.0.0.1 localhost'; echo '::1 ip6-localhost'; grep -rhoE 'https://[a-z0-9.-]+\.(vercel\.app|onrender\.com|in|duckdns\.org)' "$(dirname "$0")/../app/src/main/java" | sed 's#https://#127.0.0.1 #' | sort -u; } > /tmp/hosts
adb push /tmp/hosts /data/local/tmp/hosts >/dev/null; adb shell 'chmod 644 /data/local/tmp/hosts; chcon u:object_r:system_file:s0 /data/local/tmp/hosts; mount --bind /data/local/tmp/hosts /system/etc/hosts'
adb install "$APK" >/dev/null
walk() { # language button, More, Marketing, My business, then pairs of "page title|text that must be shown"
  local lang=$1 more=$2 marketing=$3 business=$4 previous=$5; shift 5
  adb shell am force-stop $APP; start 6; tap "$previous"; top; tap "$lang"; sleep 2
  local n=0 pair; for pair in "$@"; do n=$((n + 1)); adb shell am force-stop $APP; start 4; tap "$marketing"; top; tap "$business"; sleep 1; tap "${pair%%|*}"; sleep 2; shot "$lang_id-$n"; find_text "${pair##*|}"; sees "${pair##*|}"; done; }
lang_id=ta; walk "தமிழ்" "மேலும்" "விளம்பரம்" "என் வணிகம்" "More" "வாடிக்கையாளர்கள்|வாடிக்கையாளரைச் சேர்" "பில்கள்|செலுத்தப்படாதவை" "பணம் பெற்றவை|இங்கே பணப் பதிவுகள் இல்லை." "செலவுகள்|இன்னும் செலவுகள் இல்லை." "தொடர் பில்களும் புதுப்பித்தலும்|புதிய தொடர் பில்" "உதவியாளர்கள்|என் AI மூலம் வரைவு எழுத அனுமதி" "அறிக்கைகளும் ஏற்றுமதியும்|பில்களை ஏற்றுமதி செய்" "என் நிறுவனம்|படத்தைத் தேர்ந்தெடு"
lang_id=it; walk "Italiano" "Altro" "Marketing" "La mia attività" "மேலும்" "Clienti|Aggiungi cliente" "Fatture|Da pagare" "Pagamenti|Qui non ci sono pagamenti." "Spese|Ancora nessuna spesa." "Fatture ricorrenti e rinnovi|Nuova fattura ricorrente" "Aiutanti|Consenti bozze con la mia AI" "Rapporti ed esportazioni|Esporta fatture" "La mia azienda|Scegli immagine"
CRASH=$(adb logcat -b crash -d | grep -A12 "$APP" | head -30)
if [ -z "$CRASH" ]; then pass "no crash in the system log"; else fail "no crash in the system log"; say "$CRASH"; fi
exit $FAILED
