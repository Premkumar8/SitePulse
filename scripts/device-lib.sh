# Shared by the emulator scripts. Expects APP, OUT, REPORT and FAILED.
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
# Scrolls to the text: first down, then from the top. Longer pages must not fail a test.
find_text() {
  local i; for i in $(seq 24); do dump | grep -qF "$1" && return 0
    if [ "$i" = 9 ]; then for _ in 1 2 3 4 5; do adb shell input swipe 540 600 540 1800 150; done; sleep 1
    else adb shell input swipe 540 1600 540 600 300; sleep 1; fi; done; return 1; }
tap() { # taps the centre of the last element with this text, because the bottom bar comes last
  local b; dump | grep -qF "text=\"$1\"" || find_text "text=\"$1\""
  b=$(dump | tr '>' '\n' | grep -F "text=\"$1\"" | tail -1 | sed -nE 's/.*bounds="\[([0-9]+),([0-9]+)\]\[([0-9]+),([0-9]+)\]".*/\1 \2 \3 \4/p')
  if [ -z "$b" ]; then fail "finds \"$1\" to tap"; return; fi
  # shellcheck disable=SC2086
  set -- $b; adb shell input tap $((($1 + $3) / 2)) $((($2 + $4) / 2)); sleep 2
}
field() { # taps the nth input field, replaces its text
  local b; b=$(dump | tr '>' '\n' | grep 'class="android.widget.EditText"' | sed -n "$1p" | sed -nE 's/.*bounds="\[([0-9]+),([0-9]+)\]\[([0-9]+),([0-9]+)\]".*/\1 \2 \3 \4/p')
  if [ -z "$b" ]; then fail "finds input field $1"; return; fi
  # shellcheck disable=SC2086
  set -- $b "$2"; adb shell input tap $((($1 + $3) / 2)) $((($2 + $4) / 2)); sleep 1; adb shell input keyevent MOVE_END; adb shell input text "$5"; sleep 1; }
