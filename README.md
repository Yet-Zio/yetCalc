# yeetCalc

An offline-focused variant of [yetCalc](https://github.com/Yet-Zio/yetCalc) for Android. It keeps the core calculator and local tools while removing features that require a broader set of dependencies or network access.

## Features

- Basic and scientific calculations, with history, variables, configurable precision and angle modes.
- Offline unit conversion, including ingredients and custom units.
- Date differences, date arithmetic and world time zones.
- Optional floating calculator and Quick Settings shortcuts.
- Local backup and restore.

## Build configuration

- Fixed black theme with red accents.
- English-only app resources.
- No Internet or network-state permission; the included features work offline.
- Minimum Android version: Android 9 (API 28).
- Package ID remains `yetzio.yetcalc`.
- Release builds use R8 and resource shrinking, with English-only resource packaging.

## Build from source

Install JDK 17 or newer and the Android SDK, then set the SDK location in `local.properties`.

Run the checks and build both APK variants:

```sh
./gradlew lintDebug testDebugUnitTest assembleDebug assembleRelease --no-daemon
```

GitHub Actions runs the same checks on pushes. The `yeetCalc-optimized-release-apk` artifact is signed with the runner's debug key for testing and sideloading. Sign builds with your own private release key before distributing them.

## License and upstream

This fork retains the upstream BSD 3-Clause license; see [LICENSE](LICENSE). The original project is maintained at [Yet-Zio/yetCalc](https://github.com/Yet-Zio/yetCalc).
