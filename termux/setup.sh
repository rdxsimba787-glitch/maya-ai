#!/data/data/com.termux/files/usr/bin/env bash
# MAYA AI - Termux setup. Checks the environment, installs what Termux can provide, reports what is missing.
# Usage:  cd ~/MAYA_AI && bash termux/setup.sh
ROOT="$(cd "$(dirname "$0")/.." && pwd)"
RED=$'\e[31m'; GRN=$'\e[32m'; YLW=$'\e[33m'; RST=$'\e[0m'
ok(){ echo "${GRN}[ OK ]${RST} $*"; }; warn(){ echo "${YLW}[WARN]${RST} $*"; WARNS=$((WARNS+1)); }; bad(){ echo "${RED}[FAIL]${RST} $*"; FAILS=$((FAILS+1)); }
FAILS=0; WARNS=0
echo "== MAYA AI setup =="; echo "Project: $ROOT"

# 1. Termux?
if [ -n "$TERMUX_VERSION" ] || [ -d /data/data/com.termux/files/usr ]; then ok "Termux detected ${TERMUX_VERSION:-}"; IN_TERMUX=1
else warn "This does not look like Termux. Package installation is skipped; only checks are done."; IN_TERMUX=0; fi
echo "CPU: $(uname -m)"

# 2. storage
if [ "$IN_TERMUX" = 1 ]; then
  if [ -d "$HOME/storage/downloads" ]; then ok "Storage access granted (~/storage)"; else warn "No storage access. Run: termux-setup-storage  (then re-run this script)"; fi
fi

# 3. packages
need=""
for c in java unzip zip git wget; do command -v $c >/dev/null 2>&1 || need="$need $c"; done
if [ -n "$need" ]; then
  if [ "$IN_TERMUX" = 1 ]; then
    echo "Installing missing tools:$need"
    pkg update -y >/dev/null 2>&1; pkg install -y openjdk-17 unzip zip git wget >/dev/null 2>&1 || warn "pkg install had problems"
  else bad "Missing commands:$need"; fi
fi
if [ "$IN_TERMUX" = 1 ]; then command -v gradle >/dev/null 2>&1 || { echo "Installing gradle..."; pkg install -y gradle >/dev/null 2>&1; }
  command -v aapt2 >/dev/null 2>&1 || { echo "Installing aapt2 (Termux build of the Android resource compiler)..."; pkg install -y aapt2 >/dev/null 2>&1 || warn "aapt2 package not available"; }
fi
for c in java unzip zip git; do command -v $c >/dev/null 2>&1 && ok "$c found" || bad "$c missing"; done
command -v gradle >/dev/null 2>&1 && ok "gradle found: $(gradle --version 2>/dev/null | grep -m1 '^Gradle')" || warn "gradle not found (the wrapper needs it once, or download Gradle 8.9 manually)"
command -v aapt2 >/dev/null 2>&1 && ok "aapt2 found ($(command -v aapt2))" || warn "aapt2 not found: the official Gradle aapt2 binary does not run on Android ARM; install the Termux 'aapt2' package"

# 4. Java version
if command -v java >/dev/null 2>&1; then
  JV=$(java -version 2>&1 | head -1 | sed -E 's/.*"([0-9]+)[."].*/\1/')
  if [ "${JV:-0}" -ge 17 ] 2>/dev/null; then ok "Java $JV"; else bad "Java 17+ required, found: ${JV:-unknown}. Run: pkg install openjdk-17"; fi
fi

# 5. Android SDK
SDK="${ANDROID_HOME:-$ANDROID_SDK_ROOT}"
if [ -n "$SDK" ] && [ -f "$SDK/platforms/android-34/android.jar" ]; then ok "Android SDK platform 34 at $SDK"
  echo "sdk.dir=$SDK" > "$ROOT/local.properties"; ok "local.properties written"
else
  bad "Android SDK (platform android-34) not found. Termux does NOT ship it."
  echo "      Options: (a) set ANDROID_HOME to an SDK you installed for ARM (platforms/android-34, build-tools 34.0.0)"
  echo "               (b) RECOMMENDED: build in the cloud with GitHub Actions - see docs/TERMUX_GUIDE.md"
fi

# 6. Gradle wrapper
if [ -f "$ROOT/gradle/wrapper/gradle-wrapper.jar" ]; then ok "gradle-wrapper.jar present"
elif command -v gradle >/dev/null 2>&1; then
  echo "Creating Gradle wrapper (needs internet)..."; (cd "$ROOT" && gradle wrapper --gradle-version 8.9 >/dev/null 2>&1) && ok "wrapper created" || warn "could not create wrapper (offline?). ./gradlew will fall back to 'gradle' on PATH"
else warn "gradle-wrapper.jar missing and gradle not installed"; fi

# 7. project files
for f in settings.gradle.kts build.gradle.kts app/build.gradle.kts app/src/main/AndroidManifest.xml app/src/main/java/com/mrluma/maya/MainActivity.kt; do
  [ -s "$ROOT/$f" ] && ok "$f" || bad "missing/empty: $f"; done
chmod +x "$ROOT/gradlew" "$ROOT"/termux/*.sh 2>/dev/null

echo; echo "== Summary: $FAILS blocker(s), $WARNS warning(s) =="
if [ "$FAILS" -gt 0 ]; then echo "${RED}Fix the [FAIL] items above, then run setup again.${RST}"; exit 1; fi
echo "${GRN}Ready. Next: bash termux/build.sh${RST}"
