# yetCalc — offline black/red build

This is a modified source build of [yetCalc](https://github.com/Yet-Zio/yetCalc), based on version 2.1.0.

## Included features

- Basic and scientific calculator with live results, precision settings, angle modes and history.
- Offline unit converter, including ordinary measurement groups, ingredients and user-defined units.
- Date and time tools, including date differences, age calculations, time zones and playback-length calculations.
- Optional floating calculator and Quick Settings tiles.
- Local backup and restore for supported settings, pinned units and optional calculation history.

## This build's configuration

- One fixed black theme with red accents.
- English resources only.
- No programmer mode or currency conversion.
- No Android Internet or network-state permission; the retained calculator and conversion features work offline.
- Minimum Android version: Android 9 (API 28). Android 11 (API 30), including the Redmi Note 10 5G, is above the minimum supported API level.

The theme is fixed in the app and is not user-selectable. Existing installations have obsolete theme, currency and programmer preferences discarded; an unsupported translated start-mode value is reset to Calculator.

## Build from source

Use JDK 17 or newer and configure the Android SDK in `local.properties`.

```sh
./gradlew :app:assembleDebug
./gradlew :app:testDebugUnitTest
./gradlew :app:assembleRelease
```

## License and upstream

This project retains the upstream license and F-Droid-sensitive dependency configuration. See [LICENSE](LICENSE), [upstream repository](https://github.com/Yet-Zio/yetCalc), and [DONATE.md](DONATE.md).
