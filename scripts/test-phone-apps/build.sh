#!/usr/bin/env bash
# Builds the helper with the plain Android tools and a throwaway key. Usage: build.sh OUTPUT.apk
set -euo pipefail
OUT=$(realpath -m "$1"); cd "$(dirname "$0")"; WORK=$(mktemp -d); trap 'rm -rf "$WORK"' EXIT
TOOLS=$(ls -d "$ANDROID_HOME"/build-tools/* | sort -V | tail -1); PLATFORM=$(ls -d "$ANDROID_HOME"/platforms/android-3[0-9] | sort -V | tail -1)/android.jar
javac -nowarn --release 11 -cp "$PLATFORM" -d "$WORK/classes" src/test/phoneapps/*.java
"$TOOLS/d8" --lib "$PLATFORM" --min-api 28 --output "$WORK" "$WORK"/classes/test/phoneapps/*.class
"$TOOLS/aapt2" link -I "$PLATFORM" --manifest AndroidManifest.xml -o "$WORK/a.apk"
(cd "$WORK" && zip -q a.apk classes.dex); "$TOOLS/zipalign" -f 4 "$WORK/a.apk" "$WORK/b.apk"
keytool -genkeypair -keystore "$WORK/k" -storepass throwaway -alias t -dname CN=test -keyalg RSA -validity 2 2>/dev/null
"$TOOLS/apksigner" sign --ks "$WORK/k" --ks-pass pass:throwaway --out "$OUT" "$WORK/b.apk"; echo "built $OUT"
