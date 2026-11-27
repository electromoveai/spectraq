# SpectraQ

SpectraQ is an Android app for car workshops. It connects to a car through an OBD-II Bluetooth adapter and shows live engine data, fault codes and graphs, and keeps a record of each session.

## What it does

- Connects to an ELM327-style OBD-II adapter over classic Bluetooth.
- Live dashboard, all sensors, live graph, and fault codes (DTC) with health status.
- Records a session per car and builds a report at sign-off.
- Works offline. A server for uploads is optional (see below).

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
