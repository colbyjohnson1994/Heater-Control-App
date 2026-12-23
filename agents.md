# agents.md

Guidance for AI coding agents working in this repository. Read this before
changing anything; it records the toolchain, the verified workflows, and the
traps that have already been paid for once.

## What this project is

Android app (`com.colby.garageheater`) controlling a user-owned ESP8266 garage
heater via its local HTTP API. Kotlin + Jetpack Compose, no simulation layer
(the mock API was removed deliberately — do not reintroduce one). Companion
firmware repo (not in this workspace): `C:\Projects\Garage-Heater-Controller`.
Remote: `https://github.com/colbyjohnson1994/Heater-Control-App.git` (`gh` CLI
is authenticated; releases exist and are published with debug-signed APK
assets named `GarageHeater-vX.Y.Z-debug.apk`).

## Toolchain — do not "upgrade" casually

- Gradle wrapper **9.6.0**, AGP **9.5.3**, Kotlin **2.2.10** (+ compose
  compiler plugin), Compose BOM `androidx.compose:compose-bom:2023.10.01`.
- compileSdk/targetSdk **34**, minSdk **26**, namespace
  `com.colby.garageheater`. `buildConfig = true` is on — the update checker
  reads `BuildConfig.VERSION_NAME/VERSION_CODE`.
- CLI builds must pin JDK 17 (AGP 9.5 refuses newer defaults):

  ```powershell
  $env:JAVA_HOME='C:\Program Files\Eclipse Adoptium\jdk-17.0.21.10002-hotspot'
  .\gradlew.bat assembleDebug --console=plain *> build.log
  ```

  then grep `build.log` for `^e: ` and `BUILD (SUCCESSFUL|FAILED)`.
- Known-broken on this toolchain: `androidx.compose.ui.util.ColorUtils` and
  `Color.toArgb()` fail to resolve even though the classes are on the
  classpath. `ui/theme/Theme.kt` already hand-rolls luminance/argb math —
  never reintroduce those imports.

## Build & verify loop

- **Emulator**: AVD `Medium_Phone_API_37.0`. Headless start:
  `emulator.exe -avd Medium_Phone_API_37.0 -no-window -no-audio -gpu swiftshader`
  (Start-Process, detached), wait for `sys.boot_completed`, then set
  `settings put system stay_on_while_plugged_in 3`. adb serial `emulator-5554`.
- **adb**: `C:\Users\colby\AppData\Local\Android\Sdk\platform-tools\adb.exe`.
  Install with `install -r`; downgrades need `-r -d`. All builds share the
  debug keystore, so sideload updates install cleanly.
- **Screenshots**: `screencap -p /sdcard/x.png` then `pull`. Never use
  PowerShell `>` redirection on binary output — it corrupts PNGs. A ~15 KB
  black PNG means the screen is off; wake with `input keyevent 224`.
- **UI state**: `uiautomator dump` writes a single giant line; parse with
  regex over `text="..."` / `bounds="[x,y][x,y]"`. Dumps can be stale —
  re-dump after the screen settles. System dialogs (permissions, ANRs,
  Play Protect) stack on top of the app; handle them before trusting taps.
- **Never uninstall the app on a real device**: controller host/credentials
  live in its prefs. `install -r` preserves them.
- **Pixel 7 Pro** wireless adb serial (only while the user has wireless
  debugging enabled):
  `adb-28141FDH3000M7-fE0rwx._adb-tls-connect._tcp`. The phone sleeps/locks
  often: install and verify via `dumpsys package`, never drive its UI or
  attempt unlock gestures.

## Commit & release conventions

- Conventional commits: `type(scope): summary`, blank line, then a
  why-paragraph. One logical change per commit (icon / refactor / feature /
  bump are separate commits).
- Never commit `build.log`, `*.png`, `ui*.xml`, or scratch dirs.
- Release flow: bump `versionCode`/`versionName` in `app/build.gradle.kts` →
  commit → push main → `git tag -a vX.Y.Z` + push tag → copy
  `app-debug.apk` to `GarageHeater-vX.Y.Z-debug.apk` →
  `gh release create vX.Y.Z <apk> --title … --notes …` (user-facing bullets)
  → delete the local copy.
- Publish without being asked: the user authorized a release after every
  feature/fix batch ("I trust your test for this non-critical app so please
  do everything even if I don't ask") — emulator verification is trusted
  evidence; never stop before the tagged release exists.
- Bumping the version matters: the update checker compares release tags
  against `BuildConfig.VERSION_NAME` semver-style.

## Architecture map

- `vm/HeaterViewModel.kt` — polling loop (restarted via `apiGeneration` when
  settings change), commands, `latestRelease`/`releaseChecked` flows,
  `scheduleBackgroundCheck()` (WorkManager unique periodic work, clamped to
  ≥15 min), and `Notifier.evaluate(...)` on every successful poll.
- `util/Notifier.kt` — channel `heater-alerts`; notification ids 101–104
  (freeze / setpoint / still-on / update) + 105 (test). Latches live in prefs
  `heater_alerts` (keys `freeze`, `lastEnabled`, `onSince`, `setpoint`,
  `stillOn`, `notifiedTag`), so in-app and background evaluation dedupe.
- `work/HeaterCheckWorker.kt` — CoroutineWorker: one status sample + one
  release poll per run; `Result.retry()` on exception.
- `data/ReleaseChecker.kt` — blocking GitHub `releases/latest` check
  (public repo, no auth); returns `ReleaseCheckOutcome(checked, latest)`.
- `data/RealHeaterApi.kt` — OkHttp with `followRedirects(false)` + session
  cookie (the firmware's `/login` redirect quirk); wraps failures in
  `HeaterApiException`.
- `data/AppSettings.kt` — prefs `garage_heater`; `accentColorFlow` drives the
  theme; `systemAccentFlow` (`system_accent`) switches the theme to the
  phone's Material You palette; `maxOnMinutes`, `bgCheckMinutes`,
  `pollIntervalSec`, etc.
- `ui/components/Charts.kt` — Canvas line/bar charts with reveal animation
  and touch scrubbing: `pointerInput` + `awaitPointerEventScope` track press
  or drag into `selectedIdx`, drawn as a guide line, dots and native-paint
  readouts (values + timestamp). The event scope restarts after every
  release, so each tap moves the marker instead of freezing it.
  `pointGlyphs` draws a per-point emoji above each sample (the forecast
  chart's weather codes, mapped like the firmware's web UI).
- Splash screen: `android:windowBackground` comes from `res/values/themes.xml`
  plus `values-night/themes.xml` with matching `colors.xml` per variant, so
  the launch background follows the device's dark/light mode.
- `ui/screens/SettingsScreen.kt` — cards: Connection, Theme color, App
  update, Alerts & background, Energy pricing, Controller actions, Device
  info. The update button downloads on `Dispatchers.IO` (OkHttp on the main
  dispatcher throws `NetworkOnMainThreadException` — this crashed v0.4.0 once)
  then hands the cached APK to the installer via FileProvider
  (`${applicationId}.update`, paths in `res/xml/update_paths.xml`,
  cache-path `updates`).
- `ui/theme/Theme.kt` — `accentColorScheme` derives every slot from one
  accent; `GarageHeaterTheme(followSystem = true)` swaps in the phone's
  Material You `dynamicDark/LightColorScheme` on Android 12+.
- `MainActivity.kt` — requests `POST_NOTIFICATIONS` at launch on API 33+.
  Manifest also declares `REQUEST_INSTALL_PACKAGES` for the update flow.
  Also handles notification navigation: `EXTRA_NAV_TAB` extras (set by
  `Notifier` PendingIntents) are read in onCreate/onNewIntent into a
  `navSignal` state that `AppShell` consumes to jump tabs — heater alerts
  open the Dashboard, update alerts open Settings.
- Launcher icon: adaptive icon with a **monochrome layer** (the same white
  glyph), so Android 13+ launchers with themed icons enabled tint it to the
  phone's theme. Android does not let an app repaint the real launcher icon
  at runtime (the launcher draws it in its own process from the APK), so the
  Settings Theme card shows a live Compose preview badge (accent-colored tile
  + white glyph) as the in-app mirror of the themed icon.

## Update-install reality

Android will never install silently. The supported path (and the one
implemented) is: detect → download → FileProvider intent → user confirms. On
top of that, first sideload from a given source hits two one-time OS gates:
the *Install unknown apps* toggle and a Play Protect scan. These are expected
device behavior, not bugs — don't try to route around them.

## Traps already paid for once

- `awaitPointerEvent` is a member of `AwaitPointerEventScope`, not of
  `PointerInputScope`: inside a `pointerInput { }` block the awaiting loop
  must be wrapped in `awaitPointerEventScope { … }` or the call (and
  everything downstream of it) fails to resolve.
- The edit tool aborts a file's remaining edits after one failed anchor:
  always re-read the file after a failure and retry with exact text.
- Files on disk can differ from earlier reads in this session (external
  edits): re-read before anchoring, never trust a remembered snapshot.
- PowerShell: `$pid` is read-only; git's stderr surfaces as cosmetic
  `NativeCommandError` (pushes still succeed); `Set-Content` rewrites line
  endings to CRLF — if that dirties `git status`, `git checkout --` the file.
- An emulator restarted after `emu kill` can boot a stale `/data` (old APK
  state): reinstall explicitly after any emulator restart.
- Device prefs on test devices point at `https://garage.cjdesign.page` with a
  custom password — that is the user's real controller; keep it working.

## Definition of done

Feature work is done when: `assembleDebug` succeeds, the behavior was
verified on the emulator with screenshots or logcat/dumpsys evidence, the
tree is committed (clean `git status`), main is pushed, and — when the user
asked for it — a tagged GitHub release with the APK asset exists.