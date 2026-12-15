#!/data/data/com.termux/files/usr/bin/env bash
# MAYA AI - build the debug APK. Prints BUILD SUCCESSFUL only when the APK file really exists.
ROOT="$(cd "$(dirname "$0")/.." && pwd)"
RED=$'\e[31m'; GRN=$'\e[32m'; RST=$'\e[0m'
BUILD_DIR="$HOME/maya_build"            # no spaces in this path, Gradle/AAPT dislike them
OUT_DIR="$HOME/MAYA AI"; OUT_APK="$OUT_DIR/MAYA_AI.apk"
LOG="$HOME/maya_build.log"
fail(){ echo; echo "${RED}BUILD FAILED${RST}: $*"; exit 1; }

echo "== 1/5 Validate project =="
for f in settings.gradle.kts build.gradle.kts app/build.gradle.kts app/src/main/AndroidManifest.xml; do [ -s "$ROOT/$f" ] || fail "missing $f. Re-extract the ZIP."; done
command -v java >/dev/null 2>&1 || fail "Java not found. Run: bash termux/setup.sh"
JV=$(java -version 2>&1 | head -1 | sed -E 's/.*"([0-9]+)[."].*/\1/'); [ "${JV:-0}" -ge 17 ] 2>/dev/null || fail "Java 17+ needed (found ${JV:-none})"

echo "== 2/5 Check Android SDK =="
SDK="${ANDROID_HOME:-$ANDROID_SDK_ROOT}"
[ -n "$SDK" ] && [ -f "$SDK/platforms/android-34/android.jar" ] || fail "Android SDK platform 34 not found (ANDROID_HOME='${SDK}'). Termux does not include it. Use GitHub Actions instead: see docs/TERMUX_GUIDE.md section 'Cloud build'."

echo "== 3/5 Prepare build folder ($BUILD_DIR) =="
mkdir -p "$BUILD_DIR"
( cd "$ROOT" && tar --exclude=./build --exclude=./app/build --exclude=./.gradle -cf - . ) | ( cd "$BUILD_DIR" && tar -xf - ) || fail "could not copy project"
echo "sdk.dir=$SDK" > "$BUILD_DIR/local.properties"
chmod +x "$BUILD_DIR/gradlew"

echo "== 4/5 Gradle build (first run downloads dependencies, can take 10+ minutes) =="
EXTRA=""
if command -v aapt2 >/dev/null 2>&1; then EXTRA="-Pandroid.aapt2FromMavenOverride=$(command -v aapt2)"; echo "Using Termux aapt2: $(command -v aapt2)"; fi
cd "$BUILD_DIR" || fail "cd"
set -o pipefail
./gradlew --no-daemon --console=plain assembleDebug $EXTRA 2>&1 | tee "$LOG"
STATUS=$?
if [ $STATUS -ne 0 ]; then
  echo; echo "---- last 30 log lines ----"; tail -n 30 "$LOG"; echo "---------------------------"
  grep -qi "aapt2" "$LOG" && echo "Hint: aapt2 problem. Install it: pkg install aapt2"
  grep -qi "SDK location not found\|platform.*not found\|android.jar" "$LOG" && echo "Hint: Android SDK path/platform problem. Check ANDROID_HOME."
  grep -qi "OutOfMemory\|Java heap" "$LOG" && echo "Hint: not enough memory. Close other apps, or set org.gradle.jvmargs=-Xmx1g in gradle.properties"
  grep -qi "UnknownHost\|Could not resolve\|timed out" "$LOG" && echo "Hint: network problem while downloading dependencies. Check internet and retry."
  fail "Gradle exited with code $STATUS. Full log: $LOG. See docs/TROUBLESHOOTING.md"
fi

echo "== 5/5 Verify and copy APK =="
APK="$BUILD_DIR/app/build/outputs/apk/debug/app-debug.apk"
[ -s "$APK" ] || fail "Gradle reported success but the APK file is missing: $APK"
mkdir -p "$OUT_DIR" && cp "$APK" "$OUT_APK" || fail "could not copy APK to $OUT_APK"
[ -s "$OUT_APK" ] || fail "APK copy is empty"
echo; echo "${GRN}BUILD SUCCESSFUL${RST}"; echo; echo "APK:"; echo "$OUT_APK"
echo "Install: bash termux/install-guide.sh"
