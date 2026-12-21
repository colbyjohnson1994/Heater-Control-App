# Garage Heater App

A modern Android app (Kotlin + Jetpack Compose) for controlling an ESP8266
garage heater controller. It runs **100% on mock data by default** — a
physics-flavored simulator that behaves just like the real firmware — so you
can explore the whole UI before ever wiring it to the actual device.

## Features

- **Dashboard** — animated glowing temperature card (pulses while heating),
  power button, weather strip, setpoint/hysteresis sliders, auto-shutdown
  timer (off / 15 / 30 / 60 / 120 min), today & lifetime runtime/cost stats.
- **History** — animated line charts of indoor vs outdoor temperature
  (6h / 12h / 24h windows), 12-hour forecast chart, and an hourly runtime
  bar chart. Charts "draw themselves" with a reveal animation on every update.
- **Schedule** — weekly 7×24 hour grid editor (tap cells to toggle),
  presets, enable/disable switch, saves to the controller.
- **Settings** — mock-device toggle, host/user/password, simulation speed
  (1× to 3600×), poll interval, energy pricing, weather refresh, controller
  reboot (with confirm dialog), JSON backup export, device info.

## Building

See `TOOLS.md` for the tools to install first. Then:

1. Open the project folder in Android Studio.
2. Let it sync (it downloads Gradle 8.10.2 and dependencies automatically).
3. Run on an emulator or a physical device (Android 8+ / API 26+).

Or from the command line, once a JDK is installed:

```
.\gradlew.bat assembleDebug
```

## Mock vs. real device

- **Mock mode (default):** `MockHeaterApi` simulates temperature physics,
  hysteresis control, the weekly schedule, 24 h of history, weather, forecast,
  runtime/cost tracking, and network latency. Simulation speed is adjustable
  in Settings so you can watch a full heating cycle in seconds.
- **Real mode:** turn off "Mock device" in Settings and enter the controller's
  host/user/password. The app then talks the firmware's HTTP API:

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

## Project layout

```
app/src/main/java/com/colby/garageheater/
├── MainActivity.kt          — entry point, wires ViewModel + theme
├── data/                    — models, AppSettings, MockHeaterApi, RealHeaterApi
├── vm/HeaterViewModel.kt    — polling loop, commands, state flows
└── ui/
    ├── AppShell.kt          — top bar, bottom nav, snackbar host
    ├── theme/Theme.kt       — colors (heat orange / cool blue), light+dark
    ├── components/          — animated charts, glow card, stat tiles
    └── screens/             — Dashboard, History, Schedule, Settings
```