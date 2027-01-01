#!/usr/bin/env bash
# The garage from the first car to the income on an emulator, with invented people. Starts with entries of build 86, ends on a "new phone".
# Usage: garage-check.sh BUILD_86_APK NEW_APK OUTPUT_DIR     (needs an emulator image that allows adb root)
set -u
OLD=$1 NEW=$2 OUT=$3 APP=in.karthik.sitepulse FAILED=0
mkdir -p "$OUT"; REPORT=$OUT/garage.txt; : > "$REPORT"
# shellcheck source=device-lib.sh
. "$(dirname "$0")/device-lib.sh"
back() { adb shell input keyevent BACK; sleep 1; }
top() { for _ in 1 2 3 4; do adb shell input swipe 540 700 540 1900 120; done; sleep 1; }
fill() { tap "$1"; adb shell input text "$2"; sleep 1; back; }
garage() { adb shell am force-stop $APP; start 5; tap "Marketing"; top; tap "Promemoria Officina"; sleep 2; }
has() { find_text "$1"; sees "$1"; }
missing() { if dump | grep -qF "$1"; then fail "does not show \"$1\""; else pass "does not show \"$1\""; fi; }
day() { adb shell "date -d @$(($(adb shell date +%s | tr -d '\r') + $1 * 86400)) +%F" | tr -d '\r'; }
shown() { echo "${1:8:2}/${1:5:2}/${1:0:4}"; }

say "Android $(adb shell getprop ro.build.version.release | tr -d '\r')"
adb root >/dev/null; sleep 4; adb wait-for-device; adb shell settings put global hide_error_dialogs 1
# The app knows real websites. This test must not reach any of them.
{ echo '127.0.0.1 localhost'; echo '::1 ip6-localhost'; grep -rhoE 'https://[a-z0-9.-]+\.(vercel\.app|onrender\.com|in|duckdns\.org)' "$(dirname "$0")/../app/src/main/java" | sed 's#https://#127.0.0.1 #' | sort -u; } > /tmp/hosts
adb push /tmp/hosts /data/local/tmp/hosts >/dev/null; adb shell 'chmod 644 /data/local/tmp/hosts; chcon u:object_r:system_file:s0 /data/local/tmp/hosts; mount --bind /data/local/tmp/hosts /system/etc/hosts'
if adb shell cat /system/etc/hosts | grep -q vercel.app; then pass "real websites are blocked on the test phone"; else fail "real websites are blocked on the test phone"; exit 1; fi
adb shell input keyevent HOME; sleep 15

say "--- an entry of build 86"
adb install "$OLD" >/dev/null; start 8; garage; tap "+ Nuova scadenza"
fill "Cliente" "Vecchio"; fill "Veicolo / targa" "Punto%sZZ111YY"; fill "Telefono con prefisso +39" "+390000000001"; fill "Scadenza • YYYY-MM-DD" "$(day 20)"; tap "Consenso WhatsApp"; tap "Salva"; sleep 2; sees "Vecchio"; shot 01-build-86
if adb install -r "$NEW" 2>&1 | grep -q Success; then pass "update installs over build 86"; else fail "update installs over build 86"; fi
sleep 4; start 8; garage; sees "Vecchio"; sees "ZZ111YY • Punto"; shot 02-moved
tap "Vecchio"; sees "+390000000001"; sees "$(shown "$(day 20)")"; back

say "--- a new customer with a car"
tap "+ Nuova auto"; fill "Cliente" "Mario%sProva"; tap "Salva"; sleep 1; sees "Scrivi la targa."; tap "OK"
top; fill "Telefono, per esempio +39…" "+390000000002"; tap "Il cliente accetta promemoria WhatsApp"; fill "Targa" "ab%s123%scd"; fill "Marca e modello" "Fiat%sPanda"; fill "Chilometri" "50000"
fill "Scadenza tagliando • AAAA-MM-GG" "$(day -5)"; fill "Scadenza revisione • AAAA-MM-GG" "$(day 20)"; shot 03-form; tap "Salva"; sleep 2
top; sees "AB123CD"; sees "Mario Prova"; sees "50000 km"; has "Scaduti"; shot 04-car; back
sees "promemoria da inviare"; top; sees "3 promemoria da inviare"; shot 05-today
tap "+ Nuova auto"; fill "Cliente" "Altro"; fill "Targa" "AB123CD"; tap "Salva"; sleep 1; sees "già salvata per Mario Prova"; tap "OK"; back

say "--- reminder, appointment, conflict"
garage; tap "Clienti"; fill "Cerca nome, targa, modello o telefono" "ab%s123"; sees "Mario Prova"; missing "Vecchio"; tap "Mario Prova"
tap "Bozza WhatsApp – Tagliando"; sleep 2; sees "WhatsApp non è installato"; tap "OK"
tap "Messaggio inviato – Tagliando"; sleep 1; has "In attesa di risposta"
tap "Prenota – Tagliando"; fill "Data e ora • AAAA-MM-GG HH:MM" "$(day 1)%s10:00"; shot 06-book; tap "Salva appuntamento"; sleep 2; top; has "$(shown "$(day 1)") 10:00 – 11:00"; has "Prenotati"; shot 07-booked; back
garage; tap "Clienti"; tap "Vecchio"; tap "Nuovo appuntamento"; fill "Data e ora • AAAA-MM-GG HH:MM" "$(day 1)%s10:30"; tap "Salva appuntamento"; sleep 1; sees "Orario occupato"; shot 08-taken; tap "OK"
top; tap "$(day 1) 10:30"; adb shell input keyevent MOVE_END; for _ in 1 2 3 4 5; do adb shell input keyevent DEL; done; adb shell input text "11:00"; sleep 1; back; tap "Salva appuntamento"; sleep 2; has "11:00 – 12:00"
garage; tap "Agenda"; sees "Mario Prova"; sees "Vecchio"; sees "Posti di lavoro: 1"; shot 09-diary

say "--- the job is done"
tap "Mario Prova"; tap "Lavoro completato"; sleep 1; fill "Incassato (€)" "99,50"; tap "Chilometri oggi (prima 50000)"; adb shell input text 40000; sleep 1; back; tap "Salva lavoro"; sleep 1; sees "erano 50000 km"
tap "OK"; top; tap "40000"; adb shell input keyevent MOVE_END; for _ in 1 2 3 4 5; do adb shell input keyevent DEL; done; adb shell input text 61000; sleep 1; back; fill "Cosa è stato fatto" "Olio%se%sfiltro"; shot 10-finish; tap "Salva lavoro"; sleep 2
top; sees "61000 km"; has "Tagliando • € 99,50"; has "Olio e filtro"; shot 11-history; top; has "Più avanti"; back
tap "Incassi"; sees "€ 99,50"; shot 12-income
garage; tap "Clienti"; tap "Vecchio"; tap "Annulla appuntamento"; sleep 1; tap "Sì, annulla"; sleep 2; has "annullato"
tap "Lavoro senza appuntamento"; sleep 1; fill "Incassato (€)" "15"; fill "Cosa è stato fatto" "Lampadina"; tap "Salva lavoro"; sleep 2; has "Riparazione • € 15,00"; back
garage; tap "Incassi"; sees "€ 114,50"; shot 13-total

say "--- what is stored"
adb shell am force-stop $APP; adb shell "cat /data/data/$APP/databases/garage.db /data/data/$APP/databases/garage.db-wal /data/data/$APP/databases/garage.db-journal /data/data/$APP/shared_prefs/officina_v1.xml 2>/dev/null" > /tmp/stored
say "stored bytes: $(stat -c%s /tmp/stored)"
if [ "$(stat -c%s /tmp/stored)" -gt 8000 ] && grep -qa "CREATE TABLE cars" /tmp/stored; then pass "the database file is on the phone"; else fail "the database file is on the phone"; fi
if grep -qaiE "Mario|Vecchio|AB123CD|ZZ111YY|Lampadina|39000000" /tmp/stored; then fail "names, plates and phone numbers are encrypted"; else pass "names, plates and phone numbers are encrypted"; fi
if adb shell cat /data/data/$APP/shared_prefs/officina_v1.xml | grep -q 'name="jobs"'; then fail "the old list is gone after the move"; else pass "the old list is gone after the move"; fi

say "--- backup, a new phone, restore"
start 4; tap "More"; tap "Backup"; sleep 1; sees "at least 8 characters"; fill "Password (recommended)" "longpassword"; tap "Save backup"; sleep 5
dump | grep -qF 'text="SAVE"' && tap "SAVE" || tap "Save"; sleep 6; has "Backup saved and checked."; shot 14-backup
FILE=$(adb shell "ls /sdcard/Download /sdcard/Documents 2>/dev/null" | tr -d '\r' | grep -m1 "site-pulse-backup"); say "file: $FILE"
if adb shell "cat /sdcard/Download/$FILE /sdcard/Documents/$FILE 2>/dev/null" | grep -qE "Mario|AB123CD"; then fail "the backup file is encrypted"; else pass "the backup file is encrypted"; fi
adb shell pm clear $APP >/dev/null; start 8; garage; sees "Aggiungi la prima auto"; missing "Mario"
back; tap "More"; tap "Backup"; tap "Choose file"; sleep 5; find_text "$FILE"; tap "$FILE"; sleep 4
tap "Password of this backup"; adb shell input text longpassword; sleep 1; back; tap "Replace"; sleep 8; shot 15-restored
garage; tap "Incassi"; sees "€ 114,50"; tap "Clienti"; sees "Mario Prova"; sees "Vecchio"; tap "Mario Prova"; sees "61000 km"; has "Olio e filtro"; shot 16-back

say "--- a reminder while the app is closed"
run_jobs() { local j; for j in $(adb shell dumpsys jobscheduler | tr -d '\r' | grep -oE "JOB #u0a[0-9]+/[0-9]+: [0-9a-f]+ $APP/" | grep -oE "/[0-9]+:" | tr -d '/:' | sort -u); do adb shell cmd jobscheduler run -f $APP "$j" >/dev/null 2>&1; done; sleep 45; }
if adb shell dumpsys package $APP | grep -q "POST_NOTIFICATIONS.*granted=false"; then adb shell pm grant $APP android.permission.POST_NOTIFICATIONS; fi
adb shell input keyevent HOME; sleep 2; adb shell am kill $APP; sleep 2
adb shell settings put global auto_time 0; adb shell "date $(date -u -d "$(date -u +%Y-%m-01) +1 month +1 day" +%m%d1000%Y)" >/dev/null; adb shell am broadcast -a android.intent.action.TIME_SET >/dev/null 2>&1; sleep 5; say "date on the phone: $(adb shell date | tr -d '\r')"
run_jobs; run_jobs
NOTES=$(adb shell dumpsys notification --noredact | tr -d '\r' | grep -A60 "pkg=$APP")
if grep -q "Promemoria Officina: [0-9]" <<<"$NOTES"; then pass "the reminder arrives without opening the app: $(grep -om1 'Promemoria Officina: [0-9]* [a-zà]*' <<<"$NOTES")"; else fail "the reminder arrives without opening the app"; fi
if grep -qE "Mario|Vecchio|AB123CD|ZZ111YY" <<<"$NOTES"; then fail "the reminder names nobody"; else pass "the reminder names nobody"; fi
garage; sees "Scaduti"; shot 17-overdue; tap "English"; sleep 1; sees "Overdue"; sees "Income"; shot 18-english
tap "Clients"; tap "Vecchio"; tap "Delete car"; sleep 1; tap "Yes, delete"; sleep 2; tap "Clients"; sees "1 customers, 1 cars"; missing "Vecchio"

if adb logcat -d | grep -A3 "FATAL EXCEPTION" | grep -q "$APP"; then fail "no crash in the system log"; adb logcat -d | grep -A25 "FATAL EXCEPTION" | head -60 >> "$REPORT"; else pass "no crash in the system log"; fi
exit $FAILED
