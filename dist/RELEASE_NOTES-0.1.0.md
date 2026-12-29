# Private Blood Glucose Meter 0.1.0

First public release. A tiny, open-source Android app that reads the stored readings from a Bluetooth
glucose meter and keeps them **on your phone** — no account, no internet, no tracking.

**Not a medical device. Do not use it for treatment decisions — the meter's own display is the reference.**

## Downloads
- **`PrivateBloodGlucoseMeter-0.1.0-api33.apk`** — Android 13 or newer (most people).
- **`PrivateBloodGlucoseMeter-0.1.0-api31.apk`** — Android 12 only.

Same app, built from the same source; pick the one for your Android version.

## Install
Open the APK on your phone, allow "install unknown apps" when prompted, install, and open Private Blood Glucose Meter.
Step-by-step install and usage are in the README.

## Verify the signature (recommended)
```
apksigner verify --print-certs PrivateBloodGlucoseMeter-0.1.0-api33.apk
```
Certificate SHA-256 — identical on every future release, so you can trust updates come from the same source:
```
692c8e262a1d9c427d7abee1511cfad1386afbe7ce0104aaf0269f1ef5a90844
```

## What it does
- Connects over the standard Bluetooth Glucose Service (`0x1808`) and imports the readings stored on the meter.
- Shows them as a list and a graph; export to CSV when you want.
- **Only two permissions:** `BLUETOOTH_SCAN` and `BLUETOOTH_CONNECT`. No `INTERNET` permission, so it cannot send your data anywhere.

## Known limitations
- **No meters tested yet** — the target is the Contour Next Gen. Feedback welcome.
- The Android 12 (`api31`) build compiles and passes the test suite but has **not** been verified on real Android 12 hardware.
- Read-only: it never changes the meter's clock, settings, or records.

## Build from source
JDK 17 + Android SDK (`platforms;android-36`, `build-tools;36.0.0`), then run `build.ps1`. Details in the README.

## License
[WTFPL](LICENSE.txt). Not affiliated with any meter manufacturer.
