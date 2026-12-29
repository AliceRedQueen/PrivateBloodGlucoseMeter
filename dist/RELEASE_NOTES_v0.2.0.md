# Private Blood Glucose Meter 0.2.0

A tiny, open-source Android app that reads the stored readings from a Bluetooth glucose meter and keeps
them **on your phone** — no account, no internet, no tracking.

**Not a medical device. Do not use it for treatment decisions — the meter's own display is the reference.**

## What's new in 0.2.0
- **Time ranges on the graph** — 1 day, 1 week, 2 weeks, 1 month, 3 months, or all readings.
- **Pinch to zoom and drag to pan** the graph's time axis.
- **Colour zones** behind the line — low / in range / high — drawn from thresholds **you set** (the app
  still gives no medical advice; the thresholds are your own choice).
- **Settings screen** with a built-in colour picker, so you can choose the zone and line colours and how
  solid the bands look.
- **Optional time-in-zone chart** beside the readings — a donut, a stacked bar, or per-zone shares, with a
  switch to change the view and a checkbox to hide it.

## Downloads
- **`PrivateBloodGlucoseMeter-0.2.0-api33.apk`** — Android 13 or newer (most people).
- **`PrivateBloodGlucoseMeter-0.2.0-api31.apk`** — Android 12 only.

Same app, built from the same source; pick the one for your Android version.

## Install
Open the APK on your phone, allow "install unknown apps" when prompted, install, and open Private Blood Glucose Meter.
Step-by-step install and usage are in the README.

## Verify the signature (recommended)
```
apksigner verify --print-certs PrivateBloodGlucoseMeter-0.2.0-api33.apk
```
Certificate SHA-256 — unchanged from 0.1.0, so you can trust the update comes from the same source:
```
692c8e262a1d9c427d7abee1511cfad1386afbe7ce0104aaf0269f1ef5a90844
```

## What it does
- Connects over the standard Bluetooth Glucose Service (`0x1808`) and imports the readings stored on the meter.
- Shows them as a list and a graph; export to CSV when you want.
- **Only two permissions:** `BLUETOOTH_SCAN` and `BLUETOOTH_CONNECT`. No `INTERNET` permission, so it cannot send your data anywhere.

## Known limitations
- **No other meters tested yet** — the target is the Contour Next Gen.
- The Android 12 (`api31`) build compiles and passes the test suite but has **not** been verified on real Android 12 hardware.
- Read-only: it never changes the meter's clock, settings, or records.
- The time-in-zone chart reflects the selected range button, not the live pinch/pan window.

## Build from source
JDK 17 + Android SDK (`platforms;android-36`, `build-tools;36.0.0`), then run `build.ps1`. Details in the README.

## License
[WTFPL](LICENSE.txt). Not affiliated with any meter manufacturer.
