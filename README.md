# Garage Heater App

A modern Android app (Kotlin + Jetpack Compose) for controlling an ESP8266
garage heater controller over its local web API. There is no simulation layer:
the app talks only to the real firmware. Builds ship as debug-signed APKs on
GitHub releases, and the app can update itself (with your confirmation).

## Features

- **Dashboard** — animated glowing temperature card (pulses while heating),
  power button, weather strip, setpoint/hysteresis sliders, auto-shutdown
  timer (off / 15 / 30 / 60 / 120 min), today & lifetime runtime/cost stats.
- **History** — animated line charts of indoor vs outdoor temperature
  (6h / 12h / 24h windows), 12-hour forecast chart, hourly runtime bar chart.
  Charts "draw themselves" with a reveal animation on every update, and
  pressing or dragging on one pins a marker with the exact data at that
  point: per-series temperature readouts plus the timestamp on line charts,
  the seconds-on value on the runtime bars. The forecast chart also paints
  each hour's weather code as a small emoji above its point, using the same
  mapping as the controller's web dashboard.
- **Theme-aware splash** — the launch screen's background follows your
  device's dark/light mode (via `values-night` resources) instead of
  flashing white before Compose draws.
- **Schedule** — weekly 7×24 hour grid editor (tap cells to toggle), presets,
  enable/disable switch, saves to the controller.
- **Settings** — controller connection (host/user/password, poll interval),
  theme accent color (10 swatches, or follow your phone's Material You
  palette on Android 12+; live recolor of highlights and charts),
  app update card, alerts & background-check intervals, energy pricing,
  weather refresh, controller reboot (with confirm dialog), JSON backup
  export, device info including the installed app version.
- **Notifications** — four latched alerts: heater left on past your reminder
  window, setpoint reached for the first time each heating cycle, indoor temp
  dropping below freezing, and a new release available. A *Send test alert*
  button in Settings proves the wiring. Tapping an alert opens the app on
  the screen it concerns: heater alerts land on the Dashboard, the update
  alert on the Settings update card.
- **Themed icon** — the launcher icon ships a monochrome layer, so Android 13+
  launchers with themed icons enabled tint it to your phone's theme; the
  Settings theme card shows a live preview of the icon under your accent.
- **Background checks** — a WorkManager worker pulls one status sample and one
  release poll per round while the app is closed; interval is configurable in
  Settings (the platform floors periodic jobs at 15 minutes).
- **Self-update** — on launch and on demand the app polls GitHub's public
  releases/latest; a newer release shows a snackbar + notification and the
  Settings card offers to download the APK and hand it to Android's installer.
  Android never installs silently, so the final confirm tap is always yours.

## Installing

1. Grab `GarageHeater-vX.Y.Z-debug.apk` from a GitHub release.
2. Sideload it (`adb install -r …`, or download and tap on the phone).
3. First sideload on a phone hits two one-time OS gates: the *Install unknown
   apps* toggle for this source, then a Play Protect scan ("This app looks
   safe"). Both are normal for sideloading and appear once per source.

Requires Android 8+ (API 26+).

## Building

- **Android Studio** (easiest): open the project folder, let it sync, run on
  an emulator or phone. The Gradle wrapper fetches Gradle 9.6.0; the build
  uses AGP 9.5.3 and Kotlin 2.2.10.
- **Command line**: point `JAVA_HOME` at a JDK 17 (AGP 9.5 requires it), then:

```
.\gradlew.bat assembleDebug
```

Machine setup (SDK, Studio, JDK): see `TOOLS.md`.
Guidance for AI coding agents working in this repo: see `agents.md`.

## Controller API

The app speaks the ESP8266 firmware's HTTP API (cookie-session auth):

| Endpoint | Purpose |
|---|---|
| `POST /login` | cookie-session auth (`session=<token>`) |
| `GET /status` | temperature, setpoint, relay, schedule state |
| `GET /history.json` | 288 × 5-min indoor/outdoor samples |
| `GET /runtime.json` | today/lifetime runtime + cost, hourly seconds |
| `GET /forecast.json` | 12-hour outdoor forecast |
| `GET /weather` | outdoor temp, humidity, condition |
| `GET /schedule.json` / `POST /schedule.json` | weekly 24-bit day masks |
| `GET /info.json` | firmware version, MAC, IP, heap, uptime |
| `GET /toggle`, `/setpoint?sp=&hist=`, `/cost?kw=&price=` | commands |
| `GET /shutdown?min=` or `?cancel=1` | auto-shutdown timer (max 480 min) |
| `GET /weather/refresh`, `/reboot` | maintenance |
| `GET /backup.json` | full config export |

Setpoint is clamped to 35–80 °F and the hysteresis band to 1–10 °F, matching
the firmware.

## Notifications & background checks

- Channel `heater-alerts` ("Heater alerts", default importance).
- Every alert is latched in its own prefs file (`heater_alerts`) so the
  in-app poll loop and the background worker never double-post; latches reset
  when the condition clears or a new heating cycle starts.
- The worker (`HeaterCheckWorker`) is enqueued as unique periodic work and
  re-registered whenever the interval setting changes.
- `POST_NOTIFICATIONS` is requested at launch on Android 13+.

## Project layout

```
app/src/main/java/com/colby/garageheater/
├── MainActivity.kt          — entry point, theme + notification permission
├── data/                    — models, AppSettings, RealHeaterApi, ReleaseChecker
├── vm/HeaterViewModel.kt    — polling loop, commands, update-check flows,
│                              background-worker scheduling
├── util/Notifier.kt         — alert posting + latching logic
├── work/HeaterCheckWorker.kt— WorkManager background health check
└── ui/
    ├── AppShell.kt          — top bar, bottom nav, snackbar host
    ├── theme/Theme.kt       — accent-color theming (light + dark)
    ├── components/          — animated charts, glow card, stat tiles
    └── screens/             — Dashboard, History, Schedule, Settings
```