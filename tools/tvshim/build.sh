#!/usr/bin/env bash
# Build the tiny hotel-settings shim APK for Sony BRAVIA (Android 8) TVs.
# Output: tools/tvshim/dist/HotelShim.apk  (signed with the project keystore)
# Install on the TV:  adb install -r tools/tvshim/dist/HotelShim.apk
# Uninstall:          adb uninstall com.will.hotelshim
set -e
ROOT="$(cd "$(dirname "$0")/../.." && pwd)"
: "${JAVA_HOME:?Please set JAVA_HOME}"
: "${ANDROID_HOME:?Please set ANDROID_HOME}"
BT="$ANDROID_HOME/build-tools/34.0.0"
PLATFORM="$ANDROID_HOME/platforms/android-34/android.jar"
SRC="$ROOT/tools/tvshim"
BUILD="$SRC/build"
export PATH="$JAVA_HOME/bin:$PATH"

rm -rf "$BUILD"
mkdir -p "$BUILD/classes" "$BUILD/dex" "$SRC/dist"

echo "[1/6] aapt2 link"
"$BT/aapt2.exe" link -o "$BUILD/unsigned.apk" -I "$PLATFORM" \
  --manifest "$SRC/AndroidManifest.xml" --min-sdk-version 26 --target-sdk-version 28 \
  --version-code 1 --version-name 1.0

echo "[2/6] javac"
cd "$SRC"
find src -name '*.java' | sort > "$BUILD/sources.txt"
"$JAVA_HOME/bin/javac.exe" -encoding UTF-8 --release 8 -nowarn -classpath "$PLATFORM" -d "$BUILD/classes" @"$BUILD/sources.txt"

echo "[3/6] d8"
"$JAVA_HOME/bin/jar.exe" cf "$BUILD/classes.jar" -C "$BUILD/classes" .
"$BT/d8.bat" --release --lib "$PLATFORM" --min-api 26 --output "$BUILD/dex" "$BUILD/classes.jar"
"$JAVA_HOME/bin/jar.exe" uf "$BUILD/unsigned.apk" -C "$BUILD/dex" classes.dex

echo "[4/6] zipalign"
"$BT/zipalign.exe" -f -p 4 "$BUILD/unsigned.apk" "$BUILD/aligned.apk"

echo "[5/6] sign"
KS="$ROOT/keystore/bravia.jks"
OUT="$SRC/dist/HotelShim.apk"
"$BT/apksigner.bat" sign --ks "$KS" --ks-key-alias bravia --ks-pass pass:bravia123 --key-pass pass:bravia123 \
  --out "$OUT" "$BUILD/aligned.apk"

echo "[6/6] verify"
"$BT/apksigner.bat" verify "$OUT" && echo "OK -> $OUT"
