#!/usr/bin/env bash
# The Android libraries that Robolectric needs to draw in the unit tests. Without them the tests fail, so a missing file stops the build.
# Several addresses, a time limit for each attempt, and no file without a matching checksum. BASES and LIBRARIES are changed only to test this script.
set -u
read -ra BASES <<<"${BASES:-https://repo1.maven.org/maven2 https://maven-central.storage-download.googleapis.com/maven2 https://repo.maven.apache.org/maven2 https://maven-central-eu.storage-download.googleapis.com/maven2}"
read -ra LIBRARIES <<<"${LIBRARIES:-14-robolectric-10818077-i7 15-robolectric-12650502-i7}"
GROUP=org/robolectric/android-all-instrumented; TARGET=${TARGET:-$HOME/.m2/repository}; ROUNDS=${ROUNDS:-3}; PAUSE=${PAUSE:-10}
WORK=$(mktemp -d); trap 'rm -rf "$WORK"' EXIT

checksum() { # every address that answers must name the same one
  local base answer all=""
  for base in "${BASES[@]}"; do
    answer=$(curl -fsSL --connect-timeout 10 --max-time 20 "$base/$1.sha1" 2>/dev/null | grep -oE '^[0-9a-f]{40}') && all+="$answer"$'\n'
  done
  [ "$(sort -u <<<"${all%$'\n'}" | grep -c .)" = 1 ] && head -1 <<<"$all"
}

get() {
  local file=android-all-instrumented-$1.jar path wanted="" round base
  path=$GROUP/$1/$file
  # The checksum is saved next to a verified file, so an earlier build's copy needs no network.
  if [ -s "$TARGET/$path.verified" ] && echo "$(cat "$TARGET/$path.verified")  $TARGET/$path" | sha1sum -c --status 2>/dev/null; then echo "$1: saved from an earlier build, checksum matches"; return 0; fi
  for round in $(seq "$ROUNDS"); do
    [ -n "$wanted" ] || wanted=$(checksum "$path")
    if [ -z "$wanted" ]; then echo "$1: no agreed checksum yet (round $round)"; sleep "$PAUSE"; continue; fi
    if [ -s "$TARGET/$path" ] && echo "$wanted  $TARGET/$path" | sha1sum -c --status; then echo "$wanted" > "$TARGET/$path.verified"; echo "$1: saved from an earlier build, checksum matches"; return 0; fi
    for base in "${BASES[@]}"; do
      # Gives up after four minutes, or after 30 seconds with less than 100 kB a second.
      if ! curl -fsSL --connect-timeout 10 --max-time 240 --speed-limit 100000 --speed-time 30 -o "$WORK/$file" "$base/$path"; then echo "$1: no file from ${base#https://} (round $round)"; continue; fi
      if echo "$wanted  $WORK/$file" | sha1sum -c --status; then
        mkdir -p "$TARGET/$GROUP/$1"; mv "$WORK/$file" "$TARGET/$path"; echo "$wanted" > "$TARGET/$path.verified"; echo "$1: from ${base#https://}, checksum matches"; return 0
      fi
      echo "$1: wrong checksum from ${base#https://}, thrown away"; rm -f "$WORK/$file"
    done
    sleep "$PAUSE"
  done
  echo "$1: could not be loaded"; return 1
}

for library in "${LIBRARIES[@]}"; do get "$library" || exit 1; done
