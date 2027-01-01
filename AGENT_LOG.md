# Agent log

Short record of changes made with AI agents, newest first. See [AGENTS.md](AGENTS.md) for what may be recorded here.

## 2027-01-02: Nano (XNO) in the currency converter

**Model:** Claude Opus 5.5

**Changes**

- Added `XNO` (Nano) to `currencies_one`. The rate source (fawazahmed0 exchange-api) already serves `xno`, but the list did not offer it.
- It is at the end of the array rather than in alphabetical order, because `getUnitsList` fills a shorter translated array from the end of the English one. Translations that have not added it yet still show it.

**Checks**

- `strings.xml` parses. The live `usd.json` of the first API URL contains `xno`, and the list now holds every code that file offers except EURC, MBX, ORDI, PI, POL, XCG and ZWG.
- No Gradle build or emulator run was done.

**Notes**

- Codes that are newly offered by the API can be appended the same way.

## 2027-01-01: Live result after changing modes, animations in the catalogues

**Model:** Claude Opus 5.6

**Changes**

- The calculator calculates an unfinished expression again when it is opened from the list of modes. Before, only the expression came back. After a
  rotation, the solutions of an equation can be opened again (`onPostCreate` in `CalculatorActivity`).
- While the lists of themes and extensions load, the small calculator of the AI model is shown with icons or paint around it (`LoadingRow`, `ThinkingView.around`).
- The button of an entry fills with waves while it is installed and ends with a check mark (`InstallingView`). Only the button is drawn again, not the list.
- Leaving the screen during an installation no longer leaves the entry marked as installing.

**Checks**

- Unit tests, debug and release builds, and an Android 15 emulator with a slow network, without a network, with animations turned off, and in dark and light themes.

**Notes**

- The files are very small, so installing is shown for at least 0.9 seconds, and the end for 0.75. Without animations there is no waiting.

## 2027-01-01: Version 2.2.1, complete lists in the calculator

**Model:** Claude Opus 5.6

**Changes**

- On some phones the list of function modes only showed the current one. Android filters such lists by the text in the box when that text is set again,
  which `setSingleLine()` in `fitModeName` can do. That call is gone, and `ChoiceAdapter` never filters. All lists of this kind use it.
- The calculator applies settings and extensions that were changed from another mode while it was still open. It compares the settings when it comes back
  (`settingsOnPause` in `CalculatorActivity`), instead of waiting for the result of its own settings button.
- Version code 27, version name 2.2.1 and changelog. The code name stays.

**Checks**

- Unit tests, debug and release builds, and the lists on an Android 15 emulator: first start, both orientations and after the settings.
- An extension turned off and on and a setting changed from Graphing, with the calculator open behind it.
- The problem did not appear on the emulator by itself. With the text set again on purpose, the old list had one entry and the new one all of them.

**Notes**

- `ResultLoaderTest` depends on time and can fail while the computer is very busy.

## 2027-01-01: Order of the help

**Model:** Claude Opus 5.6

**Changes**

- Tools and Extensions come before Other in `HELP.md`, so Other is the last section. The text is the same.

**Checks**

- Unit tests, which include the reader of the help text.

## 2027-01-01: Picture for the thinking AI model

**Model:** Claude Opus 5.6

**Changes**

- While the AI model works, a drawn calculator thinks along in a ring that shows the progress (`ThinkingView`, `ThinkingDialog`). The progress is measured
  while the model reads (`LanguageModel.onRead`), and estimated while it writes.
- In landscape the text is next to the picture, so `dialog_thinking.xml` exists twice.
- The picture draws 25 times a second at most, because the model needs the processor. It stands still if animations are turned off.

**Checks**

- Unit tests, debug and release builds, and questions to a real model on an Android 15 emulator, in dark and light themes and in landscape.

## 2027-01-01: Mode list, tool search and dark theme

**Model:** Claude Opus 5.6

**Changes**

- The list of modes is made again when extensions changed in the settings (`CalcBaseActivity.onResume`).
- Words like "of" no longer find a tool. Tools that only fit a part of a question are shown together with an offer to ask the AI model.
- The arrow in Tools only looks for calculations and tools. The AI model has its own button and card, which open the page of the models if there is none.
- The AI model can answer questions without numbers, like the volume of a cuboid. The values are examples then, only the formula is checked.
- With the app in a dark theme and the phone in light mode, new views had light colors after coming back from the settings. The night mode is set earlier now.

**Checks**

- Unit tests, debug and release builds, two of the offered models with questions, and the list of modes and themes on an Android 15 emulator.

## 2026-12-31: Modes of extensions as start mode

**Model:** Claude Opus 5.6

**Changes**

- Preferred Mode also lists the modes of extensions. They are saved with their id in `prefmodekey`, not as translated text like the other modes. The
  calculator starts if the extension is gone or turned off. Backups keep the choice.
- The page about Keep Android Open and the README compare installing apps on phones and computers.

**Checks**

- Unit tests, debug and release builds, and starting with a mode of an extension, also after turning the extension off, on an Android 15 emulator.

## 2026-12-31: Fixes after trying 2.2.0 on a phone

**Model:** Claude Opus 5.6

**Changes**

- Tools finds templates, own tools and tools of extensions by words, like tax or discount, while typing (`tools/Search.kt`). Text with digits stays a question.
- The download of a model has its own row with a circle (`DownloadRow`). It is changed in place, because drawing the list every second flashed.
- Equations: `;` is a key of the function mode 10TH (instead of a second x) and on a long press of the comma key.
- The list of modes keeps the name of its own screen, so it is right after going back. Names of function modes fit on one line on small phones.
- The buttons of the licence dialog are readable in all themes, more space above fields in sheets, clearer text about the AI model.
- Settings > About and the README explain the campaign Keep Android Open and link to it.

**Checks**

- Unit tests, debug and release builds, and all changes on an Android 15 emulator at 360 dp width, including a real model download.

**Notes**

- The text about Google's developer verification names dates (`keep_open_what_text` and README). Check it when the plans change.

## 2026-12-31: Donation links and sponsors

**Model:** Claude Opus 5.6

**Changes**

- GitHub Sponsors replaces Patreon in `FUNDING.yml`, the README and `DONATE.md`.
- A daily workflow (`sponsors.yml`) draws the public monthly sponsors from $25 as `sponsors.svg` and puts it on the branch `sponsors`. The README shows
  that picture, so new sponsors need no commit on `main`.

**Checks**

- Choosing and drawing were tested with made-up sponsors. The workflow itself has not run yet.

**Notes**

- The workflow needs the secret `SPONSORS_TOKEN`, and runs only from the default branch.

## 2026-12-31: Code name Full Bloom

**Model:** Claude Opus 5.6

**Changes**

- The code name of 2.2.0 is Full Bloom, translated in all languages. The hidden version screen shows a meadow at dusk (`BloomView`), whose flowers are the
  rose curves of the graphing mode. It is drawn by code and replaces the northern lights and their picture.
- The front phone of the feature graphic uses the default dark theme.

**Checks**

- Unit tests, debug and release builds, and the version screen of both on an Android 15 emulator, also in landscape.

## 2026-12-31: New store pictures

**Model:** Claude Opus 5.6

**Changes**

- New phone screenshots 1 to 8 (1080 x 1920) and a new feature graphic (1024 x 500) with the modes, themes and extensions of 2.2.0. The README describes
  each picture in its alt text. Every screenshot has its own arrangement of phones and background.
- README: a section about community themes and extensions.

**Checks**

- The screens in the pictures were taken from the app on an Android 15 emulator. Sizes and format were checked, all pictures are opaque PNG files.

**Notes**

- Exchange rates in the pictures are examples of one day. Google Play accepts at most eight phone screenshots.

## 2026-12-31: Version 2.2.0

**Model:** Claude Opus 5.6

**Changes**

- Version code 26, version name 2.2.0, changelog and store text. The code name changed later, see above.

**Checks**

- Unit tests, debug and release builds.

## 2026-12-31: Icons for extensions

**Model:** Claude Opus 5.6

**Changes**

- Extensions, their tools and their modes can name an `icon` from a fixed list (`extension/Icons.kt`). It appears in the catalogue, the settings, the list of
  modes, Tools and graph examples. The new `ic_ext_*` drawings were made for the app.
- The search in the catalogues ignores accents.

**Checks**

- Unit tests, debug and release builds, and the catalogues of a local server on an Android 15 emulator.

## 2026-12-31: Community themes, extensions, tools and an optional language model

**Model:** Claude Opus 5.6

**Changes**

- Community themes and extensions are lists in their own repositories (`extension/Catalog.kt`, `CatalogFragment`). The address can be changed on the screen.
  Files are checked with a hash. Popularity comes from the download numbers of GitHub releases.
- Extensions (`extension/`) are JSON files with functions, constants, function keys, tools, modes, units and graph examples.
- New mode Tools (`ToolsActivity`, `tools/`): templates, a sentence reader with rules, saved tools and own tools from formulas.
- Optional language model (`model/`): reads GGUF files of Llama, Qwen2 and Qwen3 models in plain Kotlin. The download service of Android loads the file.
  The model writes a formula with named numbers, and the engine calculates it. What the model read before the question is saved in a file.
- The language model is excluded from system backups.

**Checks**

- Unit tests, debug and release builds, and an Android 15 emulator. The catalogues were tested with a local server, because their repositories are not public yet.
- Model answers were compared with known results for 16 questions. Speed on real phones was not measured.

**Good to know**

- The loops over byte arrays in `LanguageModel` are simple on purpose: Android turns them into vector instructions on ARM64, but not on x86 emulators.
- Models are slow in debug builds, use the release build to try them.
- Until the two catalogue repositories are public, their screens say that the list could not be loaded.

## 2026-12-31: Graphing mode

**Model:** Claude Opus 5.6

**Changes**

- New mode after Date & time (`views/GraphActivity.kt`, `widget/GraphView.kt`, `graph/`). It draws functions, equations, inequalities, polar and
  parametric curves and points, with sliders, a movable point on curves, analysis, tables, curve fitting and saved graphs.
- `dialogs/Sheet.kt` builds bottom sheets with rows, switches and fields. Use it for new sheets.
- A `FileProvider` shares pictures of graphs. It only gives access to `cache/shared`.

**Checks**

- Unit tests, debug and release builds, and an Android 15 emulator: both orientations, light and dark, a small screen with a large font.

**Good to know**

- Rows in the list share their ids, so saving their view state is turned off. Everything is in the view model.

## 2026-12-31: New calculation engine and equations

**Model:** Claude Opus 5.6

**Changes**

- The calculator uses its own engine (`engine/`) instead of a library. It keeps fractions exact, calculates everything else with 10 to 300 digits
  (setting Precision), solves equations, systems and inequalities, and simplifies, factors, derives and integrates formulas.
- The keys of the function modes are data now (`component/KeyMode.kt`), and there are 17 modes instead of 9. They have mathematical symbols.
- Long press on = types an equals sign. Solutions open in a sheet (`dialogs/SolutionsSheet.kt`).
- AboutLibraries is up to date and only used as a build plugin. `LibrariesFragment` shows its list, so `android.newDsl=false` is gone.
- Release builds are shrunk with R8, without obfuscation: 4.4 MB instead of 17.4 MB (unsigned APK).
- Removed the settings for rounding and strings that nothing used anymore.

**Checks**

- Unit tests with known values for all functions, debug and release builds. The shrunk release build ran on an Android 15 emulator.

**Good to know**

- -2^2 is -4 now. A negative result gets brackets when it is continued with a power.
- EvalEx reads annotations of the programmer operators at runtime, so they need their rules in `proguard-rules.pro`.

## 2026-12-31: Sign key, programmer history and text size

**Model:** Claude Opus 5.6

**Changes**

- The calculator has a ± key in the row with the brackets (issue #239). `component/SignChange.kt` finds the value before the cursor and changes its
  sign. The floating calculator and programmer mode do not have the key.
- Programmer mode has its own history in `pghistory.json`. It uses `HistoryActivity` with an extra, entries keep their number system, and backups
  include them as `programmerHistory`. Older backup files can still be read.
- Settings > Programmer has its own text size. `migrateTextSize()` copies the size of the calculator once, so nothing changes after the update.
- The example in Date History Format failed in languages and regions that write AM and PM differently. It no longer reads the date from English text.

**Checks**

- Unit tests, debug and release builds, and an Android 15 emulator: both orientations, a small screen with a large font, and four languages.

## 2026-12-25: Icons for the calculator settings

**Model:** Claude Opus 5.6

**Changes**

- Settings that shared an icon have their own now: text size, canonical rounding, scientific notation, typing after a result, fractions,
  percentages and the recently used unit. Long titles of settings wrap instead of being cut off.
- The description of Show Fractions said below instead of above.

**Checks**

- Unit tests, debug and release builds, and an Android 15 emulator.

## 2026-12-25: Help inside the app

**Model:** Claude Opus 5.6

**Changes**

- Settings > About > Help shows `HELP.md` as questions that open when tapped (`HelpFragment`, `component/HelpText.kt`). The Gradle task `copyHelp`
  puts the file into the app, so it works offline and matches the version. There is no new dependency and no network access.
- `.gitattributes` keeps the line ends of `cities.txt` and `HELP.md`. A checkout on Windows changed them, and the APK would have differed from the
  build of F-Droid.

**Checks**

- Unit tests (the whole `HELP.md` is parsed), debug and release builds, and an Android 15 emulator.

## 2026-12-25: New look for the keypads, converter, history and settings

**Model:** Claude Opus 5.6

**Changes**

- Keys have a visible fill by role (number, operator, equals) and become squarer while pressed. The shades come from the theme (`KeypadLayout`,
  `layout_keyRole`).
- Converter: one card for each side with a swap button between them. History entries and groups of settings are cards (`SettingsCards`).
- The mode selector is filled. The = key in the Abyss theme is lighter, and the precision slider shows the filled part in the accent color.
- Festive themes have their own icon in the list (`FestiveTheme.icon`) instead of three colored circles.
- Imported themes are shown as a circle split into their colors (`ThemePreview`).
- The code name of 2.1.0 is Northern Lights. The hidden version screen shows moving northern lights (`NorthernLightsView`). Its picture was
  generated with a script and replaces a 2.4 MB image.
- No key, setting or function was moved or removed.

**Checks**

- Unit tests, debug and release builds.
- Android 15 emulator: light, dark, Abyss, Material You, Christmas and a custom theme, landscape, a small screen with large font, quick key taps,
  number bases, converting and swapping, selecting and deleting history, and the floating calculator.
- Not tested on a real phone or on Android 9 and 10.

**Notes**

- `segmented_pref_theme` exists in three folders (`layout`, `layout-v28`, `layout-v31`). Change all of them.

## 2026-12-25: Time zones and a new look for Date & time

**Model:** Claude Opus 5.6

**Changes**

- Date & time uses cards, large numbers and rounded fields, and results can be shared.
- Time zones (`TimeZonesFragment`, `component/TimeZones.kt`): a clock for 24 hours, a map that is swiped to change the time, and the hours of
  each place. The places are part of backups.
- The fields in Date & time had a black outline. `boxStrokeColor` needs a color state list: a single color is only used while the field has
  the focus, and Material draws black otherwise.
- More space below Material You in the theme settings, and selected chips have a border, because they looked like the others in Abyss.

**Checked**

- Unit tests, release build, and all themes, rotation, a small screen and a large font on an Android 15 emulator.

**Good to know**

- `res/raw/cities.txt` has names and coordinates from Natural Earth. Its zones are not reliable, so they were taken from the tz database for
  each country. Use older zone names there, like `Europe/Kiev`, because Android 9 does not know the new ones.
- Cities whose zone is unknown to the device are left out.

## 2026-12-25: v2.1.0, themes and Android 17

**Model:** Claude Opus 5.6

**Changes**

- The version is now 2.1.0 instead of 2.0.9, which was never published. It keeps version code 25.
- Festive themes, with a Christmas theme, and themes imported from a commented JSON template (`component/ColorThemes.kt`, `component/ExtraTheme.kt`).
- `targetSdk` is 37 (Android 17).
- README, HELP, the donation QR code and the changelog were updated.

**Checked**

- Unit tests, including 3000 random themes that all have to be readable, and the release build.
- All screens, exporting, importing, wrong files, deleting and backups on Android 15 and 17 emulators.

**Good to know**

- Imported themes need Android 11, because replacing colors needs its resource loaders. Festive themes work on every version.
- Imported colors are saved as they are in the file, and corrected when they are shown.

## 2026-12-25: Issue #43

**Model:** Claude Opus 5.6

**Changes**

- Floating calculator (`floating/`): a small window above other apps, opened from a second Quick Settings tile or from the general settings.
- New permissions, only used for that window: display over other apps, and foreground service.
- `KeypadLayout` no longer loses a quick second tap on the same key while the app is busy. This affected all keypads.
- `Calculator.loadSettings()` applies the calculator settings, for the app and the window.

**Checked**

- Unit tests, release build, and the permission, tile, moving, copying, rotation, themes, a small screen and a large font on an Android 15
  emulator. Typing 1000000 quickly was right in 8 of 8 tries, before the change in 2 of 8.

**Good to know**

- The window cannot get the focus, so the app below keeps its keyboard. Do not add text fields to it.
- The notification permission is not requested. Without it Android 13 and newer do not show the notification, but the window still works.
- Apps with a system permission, like the Android settings, hide the window while they are open.

## 2026-12-25: Issue #124

**Model:** Claude Opus 5.6

**Changes**

- Ingredients group in the converter: volume to weight and back for 29 ingredients, with a density that can be changed
  (`component/Ingredients.kt`, `IngredientsFragment.kt`).
- `component/UnitGroups.kt` has the only list of groups. Groups that are new in a version are added for users with a saved order.

**Checked**

- Unit tests, and typing in both amounts, changing the density, rotation, a small screen and a large font on an Android 15 emulator.

**Good to know**

- Densities are rounded averages, so results are shown with 5 digits.

## 2026-12-25: Issues #18 and #24

**Model:** Claude Opus 5.6

**Changes**

- #18: users can add, edit and delete their own units in every group except currency (`component/CustomUnits.kt`). They are included in
  backups.
- #24: the currency picker shows flags and names, and the search finds names too. Codes without a name only show the code.
- `showUnitPicker()` returns the choice with a callback, instead of shared values in the view model.
- Pins are saved as unit ids. Pins that older versions saved as names are still read, in any language of the app.

**Checked**

- Unit tests, release build, and searching, pinning, adding, editing and deleting on an Android 15 emulator in light and dark theme.

**Good to know**

- Ids below 1000 are positions in `Units.kt`, larger ones belong to units of the user. Use `unitsOf()` to get both.

## 2026-12-25: Issue #54

**Model:** Claude Opus 5.6

**Changes**

- `component/Units.kt` has the exact size of every unit in one table and replaces `UnitConv.kt`. Results are calculated with fractions
  and only rounded for display.
- `UnitFragment` replaces 12 fragments with the same code. It converts from the field that was typed in last and keeps the text on
  rotation. Temperatures, power and angles can be negative.
- Wrong before: dBm (it is a logarithm), angles (pi was 3.14), fortnights, years, binary data sizes, ounces, grains, tons, acres, knots
  and others with rounded factors. Inches, feet and yards were cut to 4 decimals.
- The Chinese list called the 600 g catty the one of 500 g. There are now separate catties for Taiwan, China and Hong Kong.
- `getUnitsList()` adds units that a translation does not have yet. Choosing one of those and changing the language caused a crash.
- Currency amounts are calculated with decimals instead of `Float`.

**Checked**

- `UnitsTest` checks units against their definitions, using the names from `strings.xml`. All old and new factors were compared once, and
  every difference was explained.
- Typing in both fields, swapping, changing units, rotation and Chinese on an Android 15 emulator.

**Good to know**

- Add units at the end of the list in `strings.xml` and in `Units.kt`. Positions are saved.

## 2026-12-25: Issue #138

**Model:** Claude Opus 5.6

**Changes**

- Settings > Backup and restore saves the settings, pinned units and optionally the history to a file the user chooses, and loads them
  (`component/Backup.kt`, `BackupPreferenceFragment.kt`). No permission is needed.
- New history entries are saved with a fixed time format. One entry with an unreadable time no longer hides the whole history.

**Checked**

- Unit tests, release build, and on an Android 15 emulator: saving, loading, a wrong file, settings only and a fresh install.

**Good to know**

- Add new settings to the lists in `Backup.kt`, otherwise they are left out of backups. Every value is checked when it is read, because
  a wrong type or unit position would crash a screen.

## 2026-12-25: Issue #171

**Model:** Claude Opus 5.6

**Changes**

- List of more currencies below the two fields of the currency converter (`component/CurrencyList.kt`, `item_currency.xml`).
- `CurrencyFragment.loadRates()` keeps the rates of a base currency and date, instead of requesting them on every key.
- The date is now a labelled button that also shows the picked date.

**Checked**

- Unit tests, release build, and adding, removing, saving, swapping and picking a date on an Android 15 emulator, also with a small
  screen and a large font.

## 2026-12-25: Layout issues #154, #158, #169, #177, #178 and #182

**Model:** Claude Opus 5.6

**Changes**

- `widget/KeypadLayout.kt` is a grid that divides its space evenly and sizes the keys and their text to fit. The calculator and
  programmer layouts use it, so `layout` and `layout-land` are enough for all screens. The `sw407dp` and `sw447dp` copies only differed
  in sizes and are gone.
- `CalcBaseActivity.setupDisplay()` sets the text sizes of the calculation and the result. `CalcText.maxTextSize` makes long text smaller.
- #182: Text Size setting.

**Checked**

- Screenshots from 480x800 to 2560x1600 in portrait and landscape, with normal and large system fonts, in light and dark theme.

**Good to know**

- Setting the text size of a `TextView` removes its layout until the next measure pass. Use `CalcText.scrollToStart()` instead of
  reading `layout` right away.

## 2026-12-25: Issues #190, #191, #192 and #195

**Model:** Claude Opus 5.6

**Changes**

- #190: `component/ImplicitMultiplication.kt` adds the * in 4(5), (2)(3) and 2pi before the expression is calculated.
- #191: Quick Settings tile (`config/CalcTileService.kt`) that opens the preferred mode.
- #192: inHg, inH2O and mbar, and exact factors for Torr, mmHg and psi. New units go at the end of the list, because units are
  addressed by their position.
- #195: Playback tab in the Date mode, which is now called Date & time.
- The result preview also follows keys typed on a hardware keyboard.

**Checked**

- Unit tests, and each feature on an Android 15 emulator.

**Good to know**

- Android ignores a tile for a while after the app was force-stopped, for example by a test script.

## 2026-12-25: Issues #186, #197, #202, #215 and #220

**Model:** Claude Opus 5.6

**Changes**

- #186, #220: `component/ExactCalculator.kt` calculates + - * / % !, brackets and whole powers with exact fractions. It returns null
  for everything else, which is then left to mXparser. Rounded results are remembered, so 1/3 = and then *3 gives 1.
- #215: `component/ResultFormat.kt` shows up to 15 digits in full by default.
- #197: fraction after =, with a setting.
- #202: the calculator fields no longer offer an input connection to keyboards, and the keyboard is hidden on these screens.

**Checked**

- Unit tests, including random expressions compared with mXparser, and an Android 15 emulator. #202 did not happen with Gboard before
  the change either, so it still needs a check with SwiftKey.

**Good to know**

- mXparser reads -2^2 as (-2)^2. The app keeps that, because x² after a negative result needs it.
- mXparser rejects 7--10 and calculates 1+6/-(2) wrong. The exact calculator handles both.
- `CalcText` is also used in the converter and its search dialog, which need the keyboard.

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
