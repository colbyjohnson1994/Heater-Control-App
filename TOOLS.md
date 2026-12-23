# Tools Shopping List

Everything below is for **your** machine. The project itself is ready to open;
these are the pieces it needs installed.

## Required

1. **Android Studio** (includes the Android SDK, Gradle support, emulator,
   and a bundled JDK):
   ```
   winget install Google.AndroidStudio
   ```
   Or download it from https://developer.android.com/studio

   After installing, on first launch let the SDK Manager install:
   - Android SDK Platform 34 (the app targets API 34)
   - Android SDK Build-Tools
   - (optional) an emulator system image if you want to try the app without
     a phone, e.g. "Medium Phone – API 37"

2. **JDK 17** — only needed for command-line builds; Android Studio bundles
   its own JDK:
   ```
   winget install EclipseAdoptium.Temurin.17.JDK
   ```

## Already present on this machine

- **Git** — the project is committed and pushed
- **PowerShell / winget**

## Nice-to-have (not required)

- A physical Android phone running Android 8+ (API 26+).
- Your ESP8266 controller on the local network — the app talks only to the
  real firmware, so live data needs it.

## First run checklist

1. Install Android Studio (+ SDK Platform 34 via SDK Manager).
2. Open `C:\Projects\Garage-Heater-App` in Android Studio.
3. Wait for the first Gradle sync to finish (downloads Gradle 9.6.0).
4. Run the app, then in **Settings → Connection** enter the controller's
   host / username / password → **Apply** → **Test connection**.