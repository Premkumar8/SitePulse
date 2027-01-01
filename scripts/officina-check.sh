#!/usr/bin/env bash
# The workshop from the first customer to the paid bill on an emulator, with invented people. With BUILD_87 it starts from that version.
# Usage: officina-check.sh PART NEW_APK OUTPUT_DIR [BUILD_87_APK]     PART is demo, work or look.     (needs an emulator image that allows adb root)
set -u
PART=$1 NEW=$2 OUT=$3 OLD=${4:-} APP=in.karthik.sitepulse FAILED=0
mkdir -p "$OUT"; REPORT=$OUT/$PART.txt; : > "$REPORT"
# shellcheck source=device-lib.sh
. "$(dirname "$0")/device-lib.sh"
fail() { say "FAIL $1"; FAILED=1; N=$((${N:-0} + 1)); [ "$N" -le 12 ] && { shot "fail-$PART-$N"; dump | tr '>' '\n' | grep -oE 'text="[^"]+"' | head -40 | tr '\n' ' ' > "$OUT/fail-$PART-$N.txt"; }; [ "$N" -lt 12 ] || { say "STOPPED after 12 failures, because the rest would only follow from them"; exit 1; }; }
spot() { # the centre of the last place with $1 that is neither under the top bar nor under the system buttons; moves the page a little if needed
  local i l; for i in 1 2 3 4 5 6; do l=$(dump | tr '>' '\n' | grep -F "$1" | sed -nE 's/.*bounds="\[([0-9]+),([0-9]+)\]\[([0-9]+),([0-9]+)\]".*/\1 \2 \3 \4/p' | awk '{x=($1+$3)/2; y=($2+$4)/2; if (y>270 && y<2130 && $4-$2>25) a=int(x)" "int(y); else b=y} END {if (a) print a; else if (b) print "off", int(b)}')
    case "$l" in off*) if [ "${l#off }" -lt 1000 ]; then adb shell input swipe 540 1000 540 1300 400; else adb shell input swipe 540 1500 540 1200 400; fi; sleep 1;; *) echo "$l"; return;; esac; done; }
tap() { dump | grep -qF "text=\"$1\"" || find_text "text=\"$1\""; local at; at=$(spot "text=\"$1\""); [ -n "$at" ] || { fail "finds \"$1\" to tap"; return; }
  # shellcheck disable=SC2086
  adb shell input tap $at; sleep 2; }
back() { adb shell input keyevent BACK; sleep 1; }
top() { for _ in 1 2 3 4; do adb shell input swipe 540 700 540 1900 120; done; sleep 1; }
fill() { tap "$1"; adb shell input text "$2"; sleep 1; back; }
desc() { dump | grep -qF "content-desc=\"$1\"" || find_text "content-desc=\"$1\""; local at; at=$(spot2 "content-desc=\"$1\""); [ -n "$at" ] || { fail "finds \"$1\" to tap"; return; }
  # shellcheck disable=SC2086
  adb shell input tap $at; sleep 2; }
spot2() { dump | tr '>' '\n' | grep -F "$1" | tail -1 | sed -nE 's/.*bounds="\[([0-9]+),([0-9]+)\]\[([0-9]+),([0-9]+)\]".*/\1 \2 \3 \4/p' | awk '{print int(($1+$3)/2), int(($2+$4)/2)}'; }
workshop() { adb shell am force-stop $APP; start 5; top; tap "Officina"; sleep 4; }
add() { desc "Aggiungi"; desc "$1"; sleep 1; }
has() { find_text "$1"; sees "$1"; }
missing() { if dump | grep -qF "$1"; then fail "does not show \"$1\""; else pass "does not show \"$1\""; fi; }
day() { adb shell "date -d @$(($(adb shell date +%s | tr -d '\r') + $1 * 86400)) +${2:-%d/%m/%Y}" | tr -d '\r'; }
clear_field() { adb shell input keyevent MOVE_END; for _ in $(seq "$1"); do adb shell input keyevent DEL; done; }
pick() { local i b; for i in 1 2 3 4 5 6; do sleep 2; dump | grep -qF "$1" && break; done; b=$(dump | tr '>' '\n' | grep -F "$1" | grep -vF 'content-desc="Preview' | head -1 | sed -nE 's/.*bounds="\[([0-9]+),([0-9]+)\]\[([0-9]+),([0-9]+)\]".*/\1 \2 \3 \4/p'); [ -n "$b" ] || { fail "the picker of Android offers $1"; back; return; }
  # shellcheck disable=SC2086
  set -- $b; adb shell input tap $((($1 + $3) / 2)) $((($2 + $4) / 2)); sleep 5; }
# The next day on which the workshop is open all day.
W=1; while [ "$(day $W %u)" -gt 5 ]; do W=$((W + 1)); done

say "Android $(adb shell getprop ro.build.version.release | tr -d '\r'), next working day: $(day $W)"
adb root >/dev/null; sleep 4; adb wait-for-device; adb shell settings put global hide_error_dialogs 1
# The app knows real websites. This test must not reach any of them.
{ echo '127.0.0.1 localhost'; echo '::1 ip6-localhost'; grep -rhoE 'https://[a-z0-9.-]+\.(vercel\.app|onrender\.com|in|duckdns\.org)' "$(dirname "$0")/../app/src/main/java" | sed 's#https://#127.0.0.1 #' | sort -u; } > /tmp/hosts
adb push /tmp/hosts /data/local/tmp/hosts >/dev/null; adb shell 'chmod 644 /data/local/tmp/hosts; chcon u:object_r:system_file:s0 /data/local/tmp/hosts; mount --bind /data/local/tmp/hosts /system/etc/hosts'
if adb shell cat /system/etc/hosts | grep -q vercel.app; then pass "real websites are blocked on the test phone"; else fail "real websites are blocked on the test phone"; exit 1; fi
adb shell mkdir -p /sdcard/Pictures /sdcard/Download; python3 "$(dirname "$0")/officina-pictures.py" /tmp/shots
for f in plate.png code.png; do adb push /tmp/shots/$f /sdcard/Pictures/$f >/dev/null; adb shell am broadcast -a android.intent.action.MEDIA_SCANNER_SCAN_FILE -d "file:///sdcard/Pictures/$f" >/dev/null; done
adb push /tmp/shots/clienti.csv /sdcard/Download/clienti.csv >/dev/null; adb shell am broadcast -a android.intent.action.MEDIA_SCANNER_SCAN_FILE -d file:///sdcard/Download/clienti.csv >/dev/null
adb shell input keyevent HOME; sleep 15

if [ -n "$OLD" ]; then
  say "--- data of build 87 survives the update"
  adb install "$OLD" >/dev/null; start 8; tap "Marketing"; top; tap "Promemoria Officina"; sleep 2; tap "+ Nuova auto"
  fill "Cliente" "Vecchio%sCliente"; fill "Targa" "ZZ111YY"; fill "Marca e modello" "Fiat%sPunto"; fill "Chilometri" "70000"; fill "Scadenza revisione • AAAA-MM-GG" "$(day 20 %F)"; tap "Salva"; sleep 2; sees "Vecchio Cliente"
  tap "Lavoro senza appuntamento"; sleep 1; fill "Incassato (€)" "80,50"; fill "Cosa è stato fatto" "Lampadina"; tap "Salva lavoro"; sleep 2; has "80,50"; shot 01-build-87
  if adb install -r "$NEW" 2>&1 | grep -q Success; then pass "update installs over build 87"; else fail "update installs over build 87"; fi
  sleep 4; start 8; workshop; has "€ 80,50"; tap "Clienti"; sees "Vecchio Cliente"; tap "Vecchio Cliente"; sees "Visite (1)"; tap "Fiat Punto"; has "70000 km"; has "Lampadina"; shot 02-after-update
  if adb shell ls /data/data/$APP/databases/ | grep -q "garage.db.v1"; then pass "the database of build 87 is kept beside the new one"; else fail "the database of build 87 is kept beside the new one"; fi
  BEFORE=8050
else adb install "$NEW" >/dev/null; start 8; BEFORE=0; fi

if [ "$PART" = demo ]; then
say "--- demo workshop"
workshop; tap "Altro"; tap "Officina demo"; tap "Avvia la demo"; sleep 12; sees "Autofficina Demo Levante"; sees "DEMO • dati inventati"; sees "Incassato oggi"; shot 10-dashboard; find_text "Programma di oggi"; shot 11-dashboard-2; find_text "Ultimi 6 mesi"; shot 12-dashboard-3
missing "Vecchio"; top; tap "Gestisci"; tap "Giro guidato"; sleep 2; sees "1/8"; shot 13-tour; for n in 2 3 4 5 6 7 8; do tap "Avanti"; sleep 2; sees "$n/8"; shot "13-tour-$n"; done; tap "Fine"; sleep 2; sees "La tua officina, in tasca"; shot 14-slide-1; tap "Avanti ›"; shot 14-slide-2; tap "Avanti ›"; tap "Avanti ›"; tap "Avanti ›"; shot 14-slide-5
workshop; tap "Gestisci"; tap "Simula il promemoria del mattino"; sleep 1; sees "scadenz"; shot 14-reminder; tap "OK"
workshop; tap "Agenda"; sleep 1; shot 15-day; tap "Settimana"; shot 16-week; tap "Mese"; shot 17-month
tap "Lavori"; shot 18-board; has "Mario Bianchi"; tap "Mario Bianchi"; sleep 1; sees "In riparazione"; shot 19-job; find_text "Totale"; shot 20-job-amounts; find_text 'text="Scheda in PDF"'; tap "Scheda in PDF"; sleep 3; shot 21-job-pdf; tap "Condividi PDF"; sees "qui non viene inviato"; tap "OK"
workshop; tap "Altro"; tap "Preventivi e documenti"; sleep 1; sees "PREV"; shot 22-documents; tap "$(dump | grep -oE "PREV 20[0-9]{2}/[0-9]{4}" | head -1)"; sleep 3; sees "Il cliente ha accettato"; find_text "content-desc=\"Anteprima\""; shot 23-document
workshop; tap "Altro"; tap "Conti"; sleep 1; has "Risultato"; shot 24-money; find_text "Cosa dicono i tuoi dati"; shot 25-insights
workshop; tap "Altro"; tap "Magazzino"; sleep 1; sees "Da riordinare"; shot 26-stock; tap "Ordini"; sees "ORD"; shot 27-orders
workshop; tap "Altro"; tap "Clienti da seguire"; sleep 1; sees "Prepara messaggio"; shot 28-ideas; tap "Prepara messaggio"; sleep 1; sees "Buongiorno"; shot 29-message; tap "Apri in WhatsApp"; sleep 1; sees "solo simulato"; tap "OK"
ask() { workshop; desc "Assistente"; fill "Chiedi qualcosa" "$1"; desc "Chiedi"; sleep 2; }
ask "Quanto%sho%sguadagnato%squesto%smese"; sees "Incassato questo mese"; shot 30-assistant; ask "Mostra%sgli%sappuntamenti%sdi%sdomani"; has "appuntament"; shot 31-assistant; ask "Quali%sclienti%sdevono%sancora%spagare"; sees "da incassare"
ask "Prepara%sun%spreventivo%sper%sil%scambio%solio"; sees "Apri preventivo"; tap "Apri preventivo"; sleep 1; has "Cambio olio"; shot 32-quote-form
workshop; tap "Gestisci"; tap "Ricomincia da capo"; sleep 12; sees "Autofficina Demo Levante"; tap "Gestisci"; tap "Esci dalla demo"; sleep 4; missing "DEMO"; tap "Clienti"; missing "Mario Bianchi"; [ -z "$OLD" ] || sees "Vecchio Cliente"

fi
if [ "$PART" = work ]; then
say "--- settings"
workshop; tap "Altro"; tap "La mia officina"; fill "Nome dell'officina" "Officina%sProva"; fill "Partita IVA" "12345678901"; tap "Salva impostazioni"; sleep 1; sees "Partita IVA non è valida"; tap "OK"; top; find_text 'text="IBAN"'; tap "12345678901"; clear_field 1; adb shell input text 3; sleep 1; back
find_text 'text="Meccanici"'; tap "Aggiungi"; fill "Nome" "Luca"; shot 40-settings; tap "Salva impostazioni"; sleep 2; tap "Oggi"; sees "Officina Prova"

say "--- customer, vehicle, plate from a picture"
add "Cliente"; fill "Telefono, per esempio +39 333…" "333"; tap "Salva e aggiungi l'auto"; sleep 1; sees "Scrivi il nome"; tap "OK"; top; fill "Nome e cognome o azienda" "Ugo%sProva"; tap "333"; clear_field 3; adb shell input text "+390000000009"; sleep 1; back; tap "Promemoria di scadenze"; shot 41-customer; tap "Salva e aggiungi l'auto"; sleep 2; sees "Ugo Prova"
desc "Leggi targa"; tap "Galleria"; pick plate.png; sleep 4; if dump | grep -qF "GB120AZ"; then pass "the plate GB120AZ was read from the picture"; else fail "the plate GB120AZ was read from the picture"; fi; shot 42-plate
fill "Marca" "Volkswagen"; fill "Modello" "Golf"; fill "Chilometri" "90000"; fill "Tagliando" "$(day -3)"; fill "Revisione" "$(day 15)"; tap "Salva veicolo"; sleep 2; sees "GB 120 AZ"; has "Scaduto"; shot 43-vehicle
workshop; add "Cliente"; fill "Nome e cognome o azienda" "ugo%sprova"; tap "Salva e aggiungi l'auto"; sleep 1; sees "Esiste già"; shot 44-twin; tap "OK"

say "--- appointment and conflict"
book() { workshop; add "Appuntamento"; fill "Cliente o targa" "$1"; tap "$2"; tap "$3"; fill "Giorno" "$(day $W)"; fill "Ora" "$4"; tap "Salva appuntamento"; sleep 2; }
book "GB120" "Ugo Prova" "Tagliando" "10:00"; sees "$(day $W) 10:00"; shot 45-booked
workshop; add "Cliente"; fill "Nome e cognome o azienda" "Ada%sEsempio"; tap "Salva e aggiungi l'auto"; sleep 2; fill "Targa" "AA000BB"; tap "Salva veicolo"; sleep 2; sees "AA 000 BB"
book "AA000" "Ada Esempio" "Cambio olio" "11:00"; sees "Orario occupato"; shot 46-conflict; tap "OK"; top; tap "11:00"; clear_field 5; adb shell input text "14:00"; sleep 1; back; tap "Salva appuntamento"; sleep 2; sees "$(day $W) 14:00"

say "--- part with barcode"
workshop; tap "Altro"; tap "Magazzino"; desc "Scansiona codice"; tap "Galleria"; pick code.png; sleep 3; sees "8000000000019"; fill "Nome" "Olio%smotore"; fill "Acquisto senza IVA" "5"; fill "Vendita senza IVA" "10"; fill "Scorta minima" "4"; fill "Giacenza ora" "6"; shot 47-part; tap "Salva ricambio"; sleep 2; sees "Olio motore"

say "--- job card from arrival to paid"
openjob() { workshop; tap "Clienti"; tap "$1"; sleep 1; find_text 'text="Visite'; find_text "$2"; tap "$2"; sleep 1; }
openjob "Ugo Prova" "$(day $W) 10:00"; tap "L'auto è arrivata"; sleep 2; tap "Inizia ispezione"; sleep 2; find_text 'text="Diagnosi"'; fill "Diagnosi" "Filtro%ssporco"; tap "Salva note"; sleep 2
top; find_text 'text="Importi"'; tap "Aggiungi"; sleep 1; tap "+ Manodopera"; sleep 1; find_text 'text="+ Dal magazzino"'; tap "+ Dal magazzino"; tap "Olio motore"; sleep 1; find_text 'text="Totale"'; has "€ 61,00"; shot 48-lines; tap "Salva importi"; sleep 2; has "€ 61,00"
top; tap "Chiedi approvazione"; sleep 2; tap "Il cliente ha approvato"; sleep 1; sees "€ 61,00 IVA inclusa"; shot 49-approve; tap "Registra"; sleep 2; top; has "Approvato da Ugo Prova"; top; tap "Lavoro finito"; sleep 1; fill "Chilometri oggi" "80000"; tap "Conferma: auto pronta"; sleep 1; sees "erano 90000 km"; tap "OK"; top; tap "80000"; clear_field 5; adb shell input text 91000; sleep 1; back; shot 50-finish; tap "Conferma: auto pronta"; sleep 2
top; has "Consegnata al cliente"; tap "Crea pro forma"; sleep 3; sees "PRO 2"; has "Emetti nota di credito"; shot 51-proforma; workshop; tap "Lavori"; tap "Ugo Prova"; sleep 1; tap "Consegnata al cliente"; sleep 2; sees "Restano da pagare € 61,00"
find_text 'text="Registra pagamento"'; tap "Registra pagamento"; sleep 1; tap "61,00"; clear_field 6; adb shell input text "20"; sleep 1; back; tap "Continua"; sleep 1; sees "€ 20,00"; shot 52-pay; tap "Sì, registra"; sleep 2; has "€ 41,00"; find_text 'text="Registra pagamento"'; tap "Registra pagamento"; sleep 1; tap "Carta"; tap "Continua"; tap "Sì, registra"; sleep 2; top; has "Consegnata e pagata."; shot 53-paid
workshop; TOTAL=$(((BEFORE + 6100) / 100)),$(printf %02d $(((BEFORE + 6100) % 100))); sees "€ $TOTAL"; tap "Altro"; tap "Magazzino"; tap "Olio motore"; sleep 1; has "Movimenti"; find_text "GB120AZ"; if dump | grep -qF 'text="-1"'; then pass "one part left the stock"; else fail "one part left the stock"; fi; shot 54-moves

say "--- signature, quotation, acceptance"
openjob "Ada Esempio" "$(day $W) 14:00"; tap "L'auto è arrivata"; sleep 2; find_text 'text="Fai firmare"'; tap "Fai firmare"; sleep 1; for y in 1050 1100 1150; do adb shell input swipe 300 $y 750 $((y + 40)) 300; done; shot 55-signature; tap "Salva firma"; sleep 2; find_text 'content-desc="Firma"'; if dump | grep -qF 'content-desc="Firma"'; then pass "the signature is saved"; else fail "the signature is saved"; fi
find_text 'text="Preventivo"'; top; find_text 'text="Preventivo"'; tap "Preventivo"; sleep 1; tap "+ Importo IVA inclusa"; sleep 1; fill "Descrizione" "Revisione%scompleta"; fill "Importo (€)" "99,50"; tap "Aggiungi"; sleep 1; has "€ 99,50"; tap "Crea preventivo"; sleep 3; sees "PREV 2"; shot 56-quote; tap "Il cliente ha accettato"; sleep 1; tap "Conferma"; sleep 2; has "€ 99,50"; shot 57-accepted

say "--- import, and a closed app in the middle of typing"
workshop; tap "Altro"; tap "Backup"; find_text 'text="Importa CSV"'; tap "Importa CSV"; pick clienti.csv; sees "2 clienti nuovi e 2 veicoli nuovi"; shot 58-import; tap "Importa"; sleep 2; has "Rita Inventata"
add "Cliente"; fill "Nome e cognome o azienda" "Mezzo%sScritto"; adb shell input keyevent HOME; sleep 3; adb shell am kill $APP; sleep 2; adb shell am start -n $APP/.MainActivity >/dev/null; sleep 6; if dump | grep -qF "Mezzo Scritto"; then pass "half typed text is still there after Android closed the app"; else say "INFO the half typed form was not restored"; shot 59-killed; fi

say "--- what is stored"
adb shell am force-stop $APP; adb shell "cat /data/data/$APP/databases/garage.db* /data/data/$APP/shared_prefs/officina_v1.xml /data/data/$APP/files/garage/* 2>/dev/null" > /tmp/stored; say "stored bytes: $(stat -c%s /tmp/stored)"
if [ "$(stat -c%s /tmp/stored)" -gt 20000 ] && grep -qa "CREATE TABLE payments" /tmp/stored; then pass "the database is on the phone"; else fail "the database is on the phone"; fi
if grep -qaE "Ugo Prova|Ada Esempio|GB120AZ|Volkswagen|39000000|Olio motore|PNG" /tmp/stored; then fail "names, plates, phone numbers and pictures are encrypted"; else pass "names, plates, phone numbers and pictures are encrypted"; fi

say "--- complete backup, a new phone, restore"
workshop; tap "Altro"; tap "Backup"; fill "Password (almeno 8 caratteri)" "longpassword"; tap "Salva backup"; sleep 5; dump | grep -qF 'text="SAVE"' && tap "SAVE" || tap "Save"; sleep 8; sees "Backup salvato e controllato."; shot 60-backup; tap "OK"
FILE=$(adb shell "ls /sdcard/Download /sdcard/Documents 2>/dev/null" | tr -d '\r' | grep -m1 "Officina-"); say "file: $FILE"; if adb shell "cat /sdcard/Download/$FILE /sdcard/Documents/$FILE 2>/dev/null" | grep -qaE "Ugo|GB120AZ"; then fail "the backup file is encrypted"; else pass "the backup file is encrypted"; fi
start 4; adb shell am force-stop $APP; start 5; tap "More"; tap "Backup"; sleep 1; sees "at least 8 characters"; fill "Password (recommended)" "longpassword"; tap "Save backup"; sleep 5; dump | grep -qF 'text="SAVE"' && tap "SAVE" || tap "Save"; sleep 6; has "Backup saved and checked."
adb shell pm clear $APP >/dev/null; start 8; workshop; sees "Benvenuto in Officina"; shot 61-empty; tap "Altro"; tap "Backup"; tap "Ripristina da file"; sleep 4; pick "$FILE"; fill "Password del backup" "wrongpass"; tap "Sostituisci"; sleep 5; sees "password è sbagliata"; tap "•••••••••"; clear_field 10; adb shell input text longpassword; sleep 1; back; tap "Sostituisci"; sleep 8; sees "Backup ripristinato."; tap "OK"; sees "€ $TOTAL"; shot 62-restored
openjob "Ada Esempio" "$(day $W) 14:00"; find_text 'content-desc="Firma"'; if dump | grep -qF 'content-desc="Firma"' && ! dump | grep -qF "Non su questo telefono"; then pass "the signature came back with the backup"; else fail "the signature came back with the backup"; fi
adb shell pm clear $APP >/dev/null; start 8; tap "More"; tap "Backup"; tap "Choose file"; sleep 4; pick "site-pulse-backup"; tap "Password of this backup"; adb shell input text longpassword; sleep 1; back; tap "Replace"; sleep 8; workshop; sees "€ $TOTAL"; tap "Clienti"; sees "Ugo Prova"

say "--- a reminder while the app is closed"
run_jobs() { local j; for j in $(adb shell dumpsys jobscheduler | tr -d '\r' | grep -oE "JOB #u0a[0-9]+/[0-9]+: [0-9a-f]+ $APP/" | grep -oE "/[0-9]+:" | tr -d '/:' | sort -u); do adb shell cmd jobscheduler run -f $APP "$j" >/dev/null 2>&1; done; sleep 45; }
if adb shell dumpsys package $APP | grep -q "POST_NOTIFICATIONS.*granted=false"; then adb shell pm grant $APP android.permission.POST_NOTIFICATIONS; fi
adb shell input keyevent HOME; sleep 2; adb shell am kill $APP; sleep 2; adb shell settings put global auto_time 0; adb shell "date $(date -u -d "$(date -u +%Y-%m-01) +1 month +1 day" +%m%d1000%Y)" >/dev/null; adb shell am broadcast -a android.intent.action.TIME_SET >/dev/null 2>&1; sleep 5; say "date on the phone: $(adb shell date | tr -d '\r')"; run_jobs; run_jobs
NOTES=$(adb shell dumpsys notification --noredact | tr -d '\r' | grep -A60 "pkg=$APP"); LINE=$(grep -oE "android.text=String \([^)]*(scadenz|ricamb|promemoria)[^)]*\)" <<<"$NOTES" | head -1); if [ -n "$LINE" ]; then pass "the reminder arrives without opening the app: $LINE"; else fail "the reminder arrives without opening the app"; fi
if grep -qE "Ugo|Ada|GB120AZ|Prova" <<<"$NOTES"; then fail "the reminder names nobody"; else pass "the reminder names nobody"; fi

fi
if [ "$PART" = look ]; then
workshop; tap "Altro"; tap "Officina demo"; tap "Avvia la demo"; sleep 15
say "--- English, light and dark, small screen, large text"
workshop; tap "Altro"; tap "La mia officina"; tap "English"; sleep 2; sees "My workshop"; tap "Dark"; sleep 2; shot 70-dark-settings; back; tap "Today"; sees "Received today"; shot 71-dark-home; tap "Jobs"; shot 72-dark-jobs; workshop; tap "More"; tap "My workshop"; tap "Light"; sleep 2; back; tap "Today"; shot 73-light-home
tap() { local at; at=$(spot2 "text=\"$1\""); [ -n "$at" ] || { fail "finds \"$1\" to tap"; return; }; adb shell input tap $at; sleep 2; }
adb shell wm size 720x1280; adb shell wm density 320; adb shell settings put system font_scale 1.3; adb shell am force-stop $APP; start 6; shot 74-small-sitepulse; adb shell am start -n $APP/.MainActivity >/dev/null; sleep 2
for _ in 1 2 3 4 5 6; do dump | grep -qF 'text="Officina"' && break; adb shell input swipe 360 850 360 350 300; sleep 1; done; tap "Officina"; sleep 4; sees "Received today"; shot 75-small-home; tap "Calendar"; shot 76-small-calendar; tap "Customers"; shot 77-small-customers; adb shell wm size reset; adb shell wm density reset; adb shell settings put system font_scale 1.0
fi
if [ "$PART" = guard ]; then
say "--- logo and photo"
workshop; tap "Altro"; tap "La mia officina"; fill "Nome dell'officina" "Officina%sSicura"; tap "Logo"; pick plate.png; sleep 2; shot 80-logo; sees "Togli logo"; tap "Salva impostazioni"; sleep 2
workshop; add "Cliente"; fill "Nome e cognome o azienda" "Ivo%sSicuro"; tap "Salva e aggiungi l'auto"; sleep 2; fill "Targa" "DD111EE"; tap "Salva veicolo"; sleep 2; find_text 'text="Aggiungi foto"'; tap "Aggiungi foto"; tap "Galleria"; pick code.png; sleep 3; find_text 'content-desc="Foto del veicolo"'; if dump | grep -qF 'content-desc="Foto del veicolo"'; then pass "the photo is shown"; else fail "the photo is shown"; fi; shot 81-photo
F=$(adb shell "ls /data/data/$APP/files/garage" | tr -d '\r' | wc -l); if [ "$F" -ge 2 ]; then pass "logo and photo are stored ($F files)"; else fail "logo and photo are stored ($F files)"; fi
if adb shell "cat /data/data/$APP/files/garage/*" | grep -qaE "PNG|JFIF"; then fail "the pictures are encrypted"; else pass "the pictures are encrypted"; fi
workshop; add "Auto arrivata ora"; fill "Cliente o targa" "Ivo"; tap "Ivo Sicuro"; tap "Apri scheda lavoro"; sleep 2; find_text 'text="Scheda in PDF"'; tap "Scheda in PDF"; sleep 3; shot 82-pdf-with-logo
say "--- a damaged database"
run_jobs() { local j; for j in $(adb shell dumpsys jobscheduler | tr -d '\r' | grep -oE "JOB #u0a[0-9]+/[0-9]+: [0-9a-f]+ $APP/" | grep -oE "/[0-9]+:" | tr -d '/:' | sort -u); do adb shell cmd jobscheduler run -f $APP "$j" >/dev/null 2>&1; done; sleep 40; }
adb shell input keyevent HOME; adb shell settings put global auto_time 0; adb shell "date $(date -u -d "+1 day" +%m%d1000%Y)" >/dev/null; adb shell am broadcast -a android.intent.action.TIME_SET >/dev/null 2>&1; sleep 5; run_jobs; C=$(adb shell "ls /data/data/$APP/files/garage-safe" | tr -d '\r' | head -1); if [ -n "$C" ]; then pass "the phone made its own copy: $C"; else fail "the phone made its own copy"; fi
if adb shell "cat /data/data/$APP/files/garage-safe/*" | grep -qa "Sicuro" || [ -z "$C" ]; then fail "the copy is encrypted"; else pass "the copy is encrypted"; fi
adb shell am force-stop $APP; adb shell "rm -f /data/data/$APP/databases/garage.db-wal /data/data/$APP/databases/garage.db-shm /data/data/$APP/databases/garage.db-journal; yes broken | dd of=/data/data/$APP/databases/garage.db bs=1024 count=40 conv=notrunc" 2>/dev/null
workshop; sees "L'archivio non si apre"; shot 83-damaged; tap "$(day 0)"; sleep 1; tap "Ripristina"; sleep 5; sees "Officina Sicura"; tap "Clienti"; sees "Ivo Sicuro"; shot 84-rescued
if adb shell ls /data/data/$APP/databases/ | grep -q "garage.db.damaged"; then pass "the damaged file is kept"; else fail "the damaged file is kept"; fi
say "--- lock"
adb shell locksettings set-pin 1234 >/dev/null; workshop; tap "Altro"; tap "La mia officina"; find_text "Chiedi impronta"; tap "Chiedi impronta o PIN del telefono"; sleep 1; adb shell am force-stop $APP; adb shell input keyevent WAKEUP; adb shell wm dismiss-keyguard; sleep 1; adb shell input text 1234; adb shell input keyevent ENTER; sleep 2; start 5; top; tap "Officina"; sleep 4; shot 85-lock; if dump | grep -qF "Ivo Sicuro" || dump | grep -qF "Incassato oggi"; then fail "the workshop stays closed without the PIN"; else pass "the workshop stays closed without the PIN"; fi
adb shell input text 1234; adb shell input keyevent ENTER; sleep 4; sees "Officina Sicura"; adb shell locksettings clear --old 1234 >/dev/null
fi
if adb logcat -d | grep -A3 "FATAL EXCEPTION" | grep -q "$APP"; then fail "no crash in the system log"; adb logcat -d | grep -A25 "FATAL EXCEPTION" | head -80 >> "$REPORT"; else pass "no crash in the system log"; fi
exit $FAILED
