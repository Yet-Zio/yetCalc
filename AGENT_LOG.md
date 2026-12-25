# Agent log

Short record of changes made with AI agents, newest first. See [AGENTS.md](AGENTS.md) for what may be recorded here.

## 2026-12-25: Issues #225 to #228 and #3

**Model:** Claude Opus 5.6

**Changes**

- #228: percentages after + or - are relative to the value before them (`component/Percentage.kt`). A setting keeps the strict
  behaviour.
- #227, #3: new Date mode with date difference, age, and adding or subtracting time. It is also available as start mode and
  shortcut.
- #226: history entries can be deleted by swiping or selecting them, with undo.
- #225: the signing certificate hash is in `README.md`.
- The mode menu is now built from one list in `CalcBaseActivity`.

**Checked**

- Unit tests, and each feature on an Android 15 emulator.

## 2026-12-25: Issues #234, #235 and #236

**Model:** Claude Opus 5.6

**Changes**

- #236: errors such as division by zero show a message, and = no longer puts `NaN` into the input. Calculations run through
  the new `ResultLoader`, so late results cannot overwrite newer input.
- #235: a number typed after = starts a new calculation. A setting brings back the old behaviour.
- #234: unfinished expressions in Calculator and Programmer mode are kept across mode switches and restarts. Back still
  leaves the app.
- Fixed RAD being calculated as DEG after rotation, and Programmer mode replacing the expression on rotation.

**Checked**

- Unit tests, and each point on an Android 15 emulator, including very fast key presses.

**Notes for developers**

- The permanent `NaN` from #236 could not be reproduced. The fix covers the causes found in the code.

## 2026-12-25: v2.0.9 upgrade

**Model:** Claude Opus 5.6

**Changes**

- Upgraded to Gradle 9.9.4, AGP 9.5.3 and Kotlin 2.5.0, with `compileSdk` 37. `targetSdk` stays at 36.
- Upgraded the AndroidX, Material, coroutines, Gson and EvalEx libraries to their latest stable versions. mXparser and
  AboutLibraries stay pinned.
- Set `android.newDsl=false` so that the pinned AboutLibraries plugin still generates its JSON on AGP 9.
- Merged pull requests #211 (translations), #224 (disable scientific notation) and #230 (currency rate fallback).
- Follow-ups to those: currency requests have timeouts and keep working after a failure, large negative whole numbers are
  no longer clamped, and saved theme and start mode survive a language or translation change.
- Fixed a crash on the currency screen when the app language has no country, for example plain French.
- Added `AGENTS.md`, this log and new questions in `HELP.md`. Updated the licence year.

**Checked**

- Debug and release builds and unit tests pass on Java 25.
- The generated licence JSON has every library it had before the upgrade, plus three new transitive ones.
- On an Android 15 emulator: upgrading from 2.0.8 with saved settings, English, French, Russian and Turkish, the
  settings and licence screens, and each currency source with the ones before it blocked.

**Notes for developers**

- The Gradle and AGP pair was chosen because an app published on F-Droid already builds with it.
- AGP 10 removes `android.newDsl=false`. The AboutLibraries setup needs a new solution before moving to it.
