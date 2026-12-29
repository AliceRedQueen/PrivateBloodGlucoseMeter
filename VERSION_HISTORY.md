# Version history

All notable changes to Private Blood Glucose Meter. Newest first.
Each release also has full notes in `dist/RELEASE_NOTES_v<version>.md`.

## 0.2.0 — 2026-12-29
Charting and personalisation.
- Graph time ranges: 1D / 1W / 2W / 1M / 3M / All.
- Pinch-to-zoom and drag-to-pan on the graph's time axis.
- Colour zones (low / in range / high) behind the line, from user-set thresholds.
- Settings screen with a built-in HSV colour picker and a band-opacity control.
- Optional time-in-zone chart beside the readings: donut, stacked bar, or per-zone shares.
- Signing certificate unchanged from 0.1.0 (SHA-256 `692c8e26…`).

## 0.1.0 — 2026-12-29
First public release.
- Reads stored readings from a Bluetooth glucose meter over the Glucose Service (`0x1808`).
- Stores readings on the phone only — no account, no internet, no tracking.
- List and graph views; CSV export.
- Only two permissions: `BLUETOOTH_SCAN` and `BLUETOOTH_CONNECT`; no `INTERNET`.
- Builds for Android 13+ (`api33`) and Android 12 (`api31`) from the same source.
