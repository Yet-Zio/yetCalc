# Changes in this source variant

Based on yetCalc 2.1.0.

## Removed

- Programmer mode, its calculator implementation, activity, view model, layouts, preferences, shortcut artwork and unused programmer icon.
- Currency conversion, its conversion fragment/list, currency-specific persistence, unit group entries, backup handling and unused currency-formatting helpers.
- User-selectable themes and appearance controls, including alternate palette resources and theme preferences.
- Non-English Android resource translations.
- Age and playback-length tools from Date & time, including their UI and dedicated calculator code.
- Donation preference, strings, artwork and donation document.
- Android `INTERNET` and `ACCESS_NETWORK_STATE` permissions, along with unused network-availability helpers.
- Routine console output and stack-trace printing. The floating-window warning remains because it reports a real permission/window failure.
- EvalEx, which was used only by the removed programmer calculator.
- Unused dependencies `androidx.navigation.ui.ktx` and `android-dynamic-toasts`.

## Kept and adjusted

- Basic/scientific calculator, standard offline unit conversion, ingredients/custom units, date differences and date addition/subtraction, time zones, history, backups, floating calculator and Quick Settings shortcuts.
- One black theme with red text/accent colors, white expression text, gray secondary text, and light status/navigation icons appropriate for a dark surface. Both normal and night resource variants use this palette.
- English-only app resources with an explicit English default locale.
- Existing installations migrate obsolete theme/currency/programmer preferences; unsupported translated start-mode values reset to Calculator. Legacy currency pin data is discarded. Old programmer launcher shortcuts are disabled.
- Shared unit/ingredient row backgrounds were retained and renamed so they no longer carry currency-specific names.
- Country-flag formatting remains for the offline world-clock city picker; currency-only formatting code was removed.
- F-Droid-sensitive mXparser and AboutLibraries versions and the mXparser licence correction were retained.

## Verification

- Source references were checked before removing the currency-only helpers and programmer-only artwork/icon. The country flag helper was preserved because the world-clock city picker still uses it.
- Nunito Sans remains used by calculator and world-clock UI. The Northern Lights image remains used by its Easter-egg view. The area-chart and speed icons remain used by the unit converter.
- GitHub Actions now runs Android Lint, unit tests and a debug APK build on each push.
- A previous Actions attempt failed during Android SDK setup, before Gradle tasks started; it did not report a source compilation or test failure. A successful build and device runtime test are still required.
- Minimum supported Android version remains Android 9 (API 28).
