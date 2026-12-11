# Snack Nudge

A tiny Android app that sends a gentle "hungry, or just habit?" check-in every 30 minutes (adjustable) during the hours you choose.

## Get it on your phone

**Option A: Android Studio (easiest)**
1. Unzip this folder and open it in Android Studio (File > Open).
2. Let Gradle sync finish (it downloads what it needs on the first run).
3. Plug in your phone with USB debugging on and press Run, or use Build > Build App Bundle(s) / APK(s) > Build APK(s) and copy `app/build/outputs/apk/debug/app-debug.apk` to your phone.

**Option B: no Android Studio**
Push this folder to a GitHub repo. The included workflow builds the APK; download it from the Actions tab (artifact "SnackNudge-apk") and open it on your phone (allow "install unknown apps").

## Using it
- Turn on "Nudges on" and allow notifications when asked.
- Pick the interval (15/30/45/60/90 min) and active hours (default 09:00–22:00).
- "Send a test nudge" shows one immediately.

## Notes
- Some phones (Xiaomi, Oppo, Vivo, Samsung, OnePlus) kill background alarms aggressively. If nudges stop, go to Settings > Apps > Snack Nudge > Battery and choose "Unrestricted" / disable battery optimisation, and allow Autostart.
- Timing is approximate (a few minutes either way) so the phone can save battery.
- Edit the messages in `app/src/main/res/values/strings.xml`.
