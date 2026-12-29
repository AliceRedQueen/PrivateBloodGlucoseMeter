# Private Blood Glucose Meter

Reads the stored results from a Bluetooth glucose meter and keeps them on your phone — nothing else.
No account, no internet, no tracking.

**Not a medical device. Do not use it for treatment decisions. The meter's own display is always the
reference.**

## Why you can trust it
- **Only two permissions:** `BLUETOOTH_SCAN` and `BLUETOOTH_CONNECT`. There is **no `INTERNET`
  permission**, so the app physically cannot send your data anywhere.
- No account, analytics, ads, or third-party libraries. Android backup and device transfer are off, so
  readings don't leave in a cloud backup either.
- Your readings leave the app only when **you** export a CSV, to a location you choose.
- It never changes the meter's clock, settings, or records — it only reads.
- Fully open source — build it yourself and compare (see *Build from source*).

It uses the public Bluetooth SIG Glucose Service (`0x1808`), so it targets any meter that follows that
standard. Not affiliated with any meter manufacturer.

### Android system pairing dialog

When you pair the meter, Android's own pairing dialog asks to **"Allow access to your contacts and call
history."** This is a standard Android Bluetooth feature shown on almost every pairing — it is your
phone offering to share *your* phonebook *out to the device* (via the Bluetooth Phone Book Access
Profile), the same thing car kits and headsets use for spoken caller-ID ("call announcements and more,"
as the text says). Android adds it to every classic-Bluetooth pairing, regardless of what the device is.

It is **off by default — leave it unchecked.** It is a setting between your phone and the meter, **not**
something Private Blood Glucose Meter requests, controls, or can use (the app declares no contacts
permission at all). It is also separate from the original manufacturer app's own contacts permission.

| Android system dialogs |   |
|---|---|
| ![Android Bluetooth device details showing the contacts & call-history toggle, off](img/BTC1s.jpg) | ![Android Bluetooth pairing dialog showing the contacts & call-history option, unchecked](img/BTC2s.jpg) |

## Install (side-load)
1. **Download the right APK** from the latest [release](../../releases):
   - `PrivateBloodGlucoseMeter-0.2.0-api33.apk` — **Android 13 or newer** (most people).
   - `PrivateBloodGlucoseMeter-0.2.0-api31.apk` — **Android 12** only.

   Same app, same source — pick the one for your Android version (Settings → About phone → Android
   version).
2. Open the downloaded file on your phone. Android will ask to **allow installing unknown apps** for
   your browser or file manager — allow it, then continue.
3. Install, then open **Private Blood Glucose Meter**.

Requires Android 12+ and a phone with Bluetooth Low Energy (nearly all phones).

## Verify the download (recommended)
Confirm the APK is the genuine signed build — the same signer is used on every future update:
```
apksigner verify --print-certs PrivateBloodGlucoseMeter-0.2.0-api33.apk
```
The certificate SHA-256 must equal:
```
692c8e262a1d9c427d7abee1511cfad1386afbe7ce0104aaf0269f1ef5a90844
```

## How to use
1. Turn on your glucose meter and make sure its Bluetooth is on / in pairing mode.
2. Open Private Blood Glucose Meter and **grant the Bluetooth permission** when prompted.
3. **Scan and connect** to your meter from the list.
4. The app imports the readings already stored on the meter and shows them as a list and a graph.
5. To get your data out, use **Export CSV** and choose where to save it.

The app only reads what is on the meter; it changes nothing on the device.

## Build from source

No Gradle, no Android Studio, no downloads during the build.

**The easy way — one command.** Install the prerequisites below, then in PowerShell run:
```powershell
powershell -ExecutionPolicy Bypass -File build.ps1
```
The signed APK appears in `build\PrivateBloodGlucoseMeter.apk`. The script also runs the tests and
**fails if the app requests any permission beyond the two listed above**, so you can confirm the build
is clean.

**Prerequisites:**
- **JDK 17** or later (Microsoft, Temurin, or Oracle — any works).
- **Android SDK** with `platforms;android-36` and `build-tools;36.0.0` installed (the command-line
  tools are enough; you don't need Android Studio). Point the script at it with
  `-Sdk "C:\path\to\android-sdk"`, or set the `ANDROID_HOME` environment variable.

**About signing.** `build.ps1` signs with a throwaway test key it creates in `local-signing/` — fine
for trying your own build. The official releases here are signed with the maintainer's private release
key (fingerprint above), which is **not** in this repository. Android only installs an update over an
existing install when the signing key matches, so keep whatever key you build with.

## Tested meters
None yet. The target is the Contour Next Gen. Reports welcome.

## About the `rd/` folder
`rd/` is a secret-free, cryptographically timestamped evidence bundle from the research behind this
app: SHA3-512 hash-commitments of the credentials embedded in the vendor app (hashes only — no
secrets), plus the exact preimage method, a verification script, and OpenTimestamps + RFC-3161
timestamp proofs. See `rd/VERIFY.md`.

## License
[WTFPL](LICENSE.txt) — do what you want with it. Not affiliated with any meter manufacturer.
