#!/usr/bin/env bash
# Build BraviaRemote APK without Gradle: aapt2 -> javac -> d8 -> zipalign -> apksigner.
# Requirements: JDK 17 (JAVA_HOME), Android SDK (ANDROID_HOME) with platform android-34 and build-tools 34.0.0.
set -e

ROOT="$(cd "$(dirname "$0")/.." && pwd)"
: "${JAVA_HOME:?Please set JAVA_HOME to a JDK 17 installation}"
: "${ANDROID_HOME:?Please set ANDROID_HOME to an Android SDK (platform android-34 + build-tools 34.0.0)}"

BT="$ANDROID_HOME/build-tools/34.0.0"
PLATFORM="$ANDROID_HOME/platforms/android-34/android.jar"
SRC="$ROOT/app/src/main"
BUILD="$ROOT/build"
export PATH="$JAVA_HOME/bin:$PATH"

for f in "$BT/aapt2.exe" "$PLATFORM" "$BT/d8.bat" "$BT/zipalign.exe" "$BT/apksigner.bat"; do
  if [ ! -f "$f" ]; then echo "missing: $f" >&2; exit 1; fi
done

rm -rf "$BUILD"
mkdir -p "$BUILD/res_flat" "$BUILD/gen" "$BUILD/classes" "$BUILD/dex" "$ROOT/dist"

echo "[1/7] aapt2 compile"
"$BT/aapt2.exe" compile --dir "$SRC/res" -o "$BUILD/res.zip"

echo "[2/7] aapt2 link"
"$BT/aapt2.exe" link -o "$BUILD/unsigned.apk" -I "$PLATFORM" \
  --manifest "$SRC/AndroidManifest.xml" -R "$BUILD/res.zip" \
  --java "$BUILD/gen" --min-sdk-version 26 --target-sdk-version 34 \
  --version-code 1 --version-name 1.0.0 --auto-add-overlay

echo "[3/7] javac"
cd "$ROOT"
# use paths relative to the project root inside the argfile: javac on Windows cannot read /c/... style paths
find app/src/main/java build/gen -name '*.java' | sort > "$BUILD/sources.txt"
"$JAVA_HOME/bin/javac.exe" -encoding UTF-8 --release 8 -nowarn -classpath "$PLATFORM" -d "$BUILD/classes" @"$BUILD/sources.txt"

echo "[4/7] d8"
"$JAVA_HOME/bin/jar.exe" cf "$BUILD/classes.jar" -C "$BUILD/classes" .
"$BT/d8.bat" --release --lib "$PLATFORM" --min-api 26 --output "$BUILD/dex" "$BUILD/classes.jar"
"$JAVA_HOME/bin/jar.exe" uf "$BUILD/unsigned.apk" -C "$BUILD/dex" classes.dex

echo "[5/7] zipalign"
"$BT/zipalign.exe" -f -p 4 "$BUILD/unsigned.apk" "$BUILD/aligned.apk"

echo "[6/7] keystore"
KS="$ROOT/keystore/bravia.jks"
if [ ! -f "$KS" ]; then
  mkdir -p "$ROOT/keystore"
  "$JAVA_HOME/bin/keytool.exe" -genkeypair -keystore "$KS" -storepass bravia123 -keypass bravia123 \
    -alias bravia -keyalg RSA -keysize 2048 -validity 10000 -dname "CN=Bravia Remote,O=Personal,C=CN" >/dev/null 2>&1
fi

echo "[7/7] apksigner"
OUT="$ROOT/dist/BraviaRemote-1.0.0.apk"
"$BT/apksigner.bat" sign --ks "$KS" --ks-key-alias bravia --ks-pass pass:bravia123 --key-pass pass:bravia123 \
  --out "$OUT" "$BUILD/aligned.apk"
"$BT/apksigner.bat" verify --print-certs "$OUT" | head -4

echo "OK -> $OUT"
