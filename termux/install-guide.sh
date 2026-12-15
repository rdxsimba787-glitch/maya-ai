#!/data/data/com.termux/files/usr/bin/env bash
# Shows how to install the APK. Opens the installer if the APK exists and termux-open is available.
APK="$HOME/MAYA AI/MAYA_AI.apk"
cat <<TXT
== Install MAYA AI ==
1. The APK must exist at:  $APK
2. Open it with your file manager, or run:  termux-open "$APK"
3. If Android blocks it: Settings -> Apps -> Special access -> Install unknown apps -> allow for the app you opened it from.
4. Open MAYA AI, then Menu -> API Key and paste your Gemini/OpenRouter key.
5. Menu -> Permissions: enable what you want (microphone first).
TXT
if [ -s "$APK" ]; then echo; echo "APK found ($(du -h "$APK" | cut -f1))."; command -v termux-open >/dev/null 2>&1 && termux-open "$APK"
else echo; echo "APK not found yet. Run: bash termux/build.sh"; fi
