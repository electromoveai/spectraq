# SpectraQ

SpectraQ is an Android app for car workshops. It connects to a car through an OBD-II Bluetooth adapter and shows live engine data, fault codes and graphs, and keeps a record of each session.

## What it does

- Connects to an ELM327-style OBD-II adapter over classic Bluetooth.
- Live dashboard, all sensors, live graph, and fault codes (DTC) with health status.
- Records a session per car. The demo report works in demo mode. Reports from a real car need a knowledge pack that is not included in this repo.
- Works offline. The upload server is not part of this repo; the app works without it (see below).

## Screenshots

Demo mode (no car or adapter needed: tap "Use Virtual Demo"). All data is simulated.

<p>
<img src="docs/screenshots/1-gauges.png" width="24%" alt="Live gauges">
<img src="docs/screenshots/live-graph-drive.gif" width="24%" alt="Live graph during a simulated city drive">
<img src="docs/screenshots/3-fault-code.png" width="24%" alt="Fault code with health status">
<img src="docs/screenshots/5-likely-causes.png" width="24%" alt="Likely causes and what to check">
</p>

## Download

Get the signed APK (Android 9 and newer) from the [latest release](https://github.com/electromoveai/spectraq/releases/latest).

## Build

Requirements: JDK 17 and the Android SDK (compile SDK 36, runs on Android 9 / API 28 and newer).

```bash
./gradlew :app:assembleDebug
./gradlew :app:testDebugUnitTest
```

The debug APK is written to `app/build/outputs/apk/debug/`.

## Settings

Server address and PINs are build settings, not part of the code. See [LOCAL-BUILD.md](LOCAL-BUILD.md).
With no settings, the app uses the demo PIN `000000` and no remote server.

## Contributing

Issues and pull requests are welcome. Please run the unit tests before you open a pull request.

## License

Apache License 2.0. See [LICENSE](LICENSE).
