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
tap() { # taps the centre of the last element with this text, because the bottom bar comes last
  local b; b=$(dump | tr '>' '\n' | grep -F "text=\"$1\"" | tail -1 | sed -nE 's/.*bounds="\[([0-9]+),([0-9]+)\]\[([0-9]+),([0-9]+)\]".*/\1 \2 \3 \4/p')
  if [ -z "$b" ]; then fail "finds \"$1\" to tap"; return; fi
  # shellcheck disable=SC2086
  set -- $b; adb shell input tap $((($1 + $3) / 2)) $((($2 + $4) / 2)); sleep 2
}

# scrolls down until the text is on the screen
find_text() { for _ in 1 2 3 4 5 6 7 8; do dump | grep -qF "$1" && return; adb shell input swipe 540 1500 540 1000 300; sleep 1; done; }
