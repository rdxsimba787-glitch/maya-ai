# Termux guide

## Reality check
Termux has Java and Gradle, but **no Android SDK**, and the aapt2 that Gradle downloads is built for x86 Linux, not ARM Android. A native build inside Termux therefore works only if you set up an ARM SDK yourself (platform 34, build-tools 34.0.0) and use Termux's `aapt2`. `termux/build.sh` checks for all of this and tells you exactly what is missing. It never prints BUILD SUCCESSFUL unless an APK file really exists.

## Route A - Cloud build (recommended, works from a phone browser)
1. Create a free GitHub account and a new **private** repository.
2. Upload the *contents* of the MAYA_AI folder (the website lets you upload many files; or use Termux: `pkg install git`, `git init`, `git add .`, `git commit`, `git remote add origin ...`, `git push`).
3. Open the repo → **Actions** → *Build MAYA AI APK* → **Run workflow**. Wait 8-15 minutes.
4. Open the finished run → **Artifacts → MAYA_AI_APK** → download, unzip, install `app-debug.apk`.
5. If it fails, open the red step, copy the error and paste it into any AI or MAYA's *Diagnose log*.

## Route B - Termux
```
termux-setup-storage
cd ~/storage/downloads && unzip MAYA_AI_SOURCE.zip -d ~
cd ~/MAYA_AI
bash termux/setup.sh      # checks storage, java, gradle, aapt2, SDK, project files
bash termux/build.sh      # builds in ~/maya_build (no spaces) and copies the APK
```
Success prints `BUILD SUCCESSFUL` and the path `~/MAYA AI/MAYA_AI.apk`. Install with `bash termux/install-guide.sh`.
Set up an SDK first, for example `export ANDROID_HOME=$HOME/android-sdk` (must contain `platforms/android-34/android.jar`).

## Moving projects made inside the app to Termux
The Code/Website/APK builders export `Download/MAYA/<name>.zip`. In Termux: `unzip -o ~/storage/downloads/MAYA/<name>.zip -d ~/projects`. The app can do this for you through *Termux Integration*:
1. In Termux: `termux-setup-storage`, then `echo "allow-external-apps=true" >> ~/.termux/termux.properties`, then `termux-reload-settings`.
2. In MAYA: Permissions → *Run commands in Termux* → Enable.
3. Every command shows a confirmation dialog before it is sent. MAYA cannot read your Termux files.
