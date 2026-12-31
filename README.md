# yeetCalc — offline black/red build

A debloated source variant of [yetCalc](https://github.com/Yet-Zio/yetCalc), based on version 2.1.0.

## Included features

- Basic and advanced scientific calculator with live results, exact arithmetic where supported, configurable precision, angle modes, variables and history.
- Trigonometric and hyperbolic functions, combinatorics, numerical calculus, equation solving, statistics and special functions.
- Offline unit converter with measurement groups, ingredients and user-defined units.
- Date differences, date addition/subtraction and world time zones.
- Optional floating calculator, Quick Settings tiles, and local backup/restore.

## This build's configuration

- One fixed black theme with red accents.
- English resources only.
- No programmer mode or currency conversion.
- No Android Internet or network-state permission; retained calculator, converter and date/time features work offline.
- Minimum Android version: Android 9 (API 28).
- Optimized release builds use R8 code shrinking, resource shrinking and English-only resource packaging.

The theme is fixed and not user-selectable. Existing installations discard obsolete theme, currency and programmer preferences; unsupported translated start-mode values reset to Calculator. Age and playback-length tools have also been removed from Date & time.

## Build from source

Use JDK 17 or newer and configure the Android SDK in `local.properties`.

```sh
./gradlew lintDebug testDebugUnitTest assembleDebug assembleRelease --no-daemon
```

GitHub Actions runs lint, unit tests, and both APK builds on pushes. Download the `yeetCalc-optimized-release-apk` artifact for the smaller sideload build. That CI APK is signed with the runner's Android debug key for testing, not for publishing; sign a public distribution with your own private release key.

## License and upstream

This project retains the upstream license and F-Droid-sensitive dependency configuration. See [LICENSE](LICENSE) and the [upstream repository](https://github.com/Yet-Zio/yetCalc).
