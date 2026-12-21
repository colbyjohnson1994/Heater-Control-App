# Tools Shopping List

Everything below is for **your** machine. Nothing here has been installed by
me — the project is ready, but this computer currently has no Java, no Android
SDK, and no Android Studio.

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
   - (optional) Android Virtual Device / emulator system image, e.g.
     "Pixel 7 – API 34", if you want to try the app without a phone

2. **JDK 17** — only needed if you want to build from the command line
   instead of inside Android Studio. Android Studio bundles its own JDK,
   so this is optional:
   ```
   winget install EclipseAdoptium.Temurin.17.JDK
   ```

## Already present on this machine

- **Git** — the project is already committed locally
- **PowerShell / winget**

## Nice-to-have (not required)

- A physical Android phone running Android 8+ (API 26+) with USB debugging,
  or the emulator from step 1 above.
- Your ESP8266 controller on the local network (only needed when you turn
  off mock mode in the app's Settings).

## First run checklist

1. Install Android Studio (+ SDK Platform 34 via SDK Manager).
2. Open `C:\Projects\Garage-Heater-App` in Android Studio.
3. Wait for the first Gradle sync to finish (downloads Gradle 8.10.2).
4. Run the app — it starts in mock mode, no hardware needed.
5. When ready for the real device: Settings → turn off "Mock device",
   enter host/user/password → Apply → Test connection.