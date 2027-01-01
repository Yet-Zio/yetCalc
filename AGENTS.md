# AGENTS.md

Guide for AI coding agents working on yetCalc. Read this before changing anything, and add an entry to
[AGENT_LOG.md](AGENT_LOG.md) when you finish.

## What this is

yetCalc is a free and open source Android calculator written in Kotlin with XML views (no Compose). It has a
basic/scientific calculator, a unit and currency converter and a programmer mode. It is published on
[F-Droid](https://f-droid.org/packages/yetzio.yetcalc/) and GitHub Releases. F-Droid builds it from source, so every
change has to keep that build working.

## Layout

Single module, `:app`, package `yetzio.yetcalc`. Under `app/src/main/java/yetzio/yetcalc/`:

| Path | Contents |
| --- | --- |
| `engine/` | The calculation engine, plain Kotlin without Android: parser, evaluator, equations, derivatives and integrals |
| `component/` | `Calculator` (uses the engine), `ProgrammerCalculator` (EvalEx), `UnitConv`, history, preference keys (`SharedPrefs.kt`) |
| `graph/` | Graphing mode without Android: reading lines, sampling curves, analysis. `widget/GraphView` draws it |
| `extension/` | Extensions without Android code where possible: file format, checks, storage, and the catalogue of themes and extensions |
| `tools/` | Tools mode: templates, reading sentences with rules (`Ask`), saved tools, questions to the language model (`Thinker`) |
| `model/` | The optional language model: GGUF files, tokenizer, calculation, download. Plain Kotlin, no native code |
| `views/` | Activities; `views/fragments/` has one fragment per converter group, `views/preferences/` the settings screens |
| `config/` | `CalcBaseActivity` (theme setup), shortcuts, activity tracking |
| `widget/` | Custom views and preferences |
| `models/`, `adapters/`, `dialogs/`, `enums/`, `utils/` | Supporting code |

Dependency versions live in `gradle/libs.versions.toml`. Store text is in `fastlane/metadata/android/`.

## Build and test

JDK 17 or newer is needed; Android Studio's bundled JDK works. The SDK path goes in `local.properties`, which is not
committed.

```
./gradlew :app:assembleDebug
./gradlew :app:testDebugUnitTest
./gradlew :app:assembleRelease
```

On Windows use `gradlew.bat`. Run all three before calling a dependency or build change done: F-Droid builds the
release variant.

## Rules for dependencies

Nothing is pinned.

- Use stable releases only. No alpha, beta or RC versions.
- Only add libraries with a FOSS licence. No trackers, ads, analytics or Google Play Services.
- Upgrade AGP, Gradle and Kotlin together. Before raising AGP or Gradle, check that F-Droid can build that pair. Good
  evidence is an app whose latest build in [fdroiddata](https://gitlab.com/fdroid/fdroiddata) already uses it.
- AGP 9 compiles Kotlin itself. Do not apply `org.jetbrains.kotlin.android` in `app/build.gradle.kts`.
- After any build tooling change, check that the generated `aboutlibraries.json` still lists the libraries. `LibrariesFragment` shows it. The
  plugin works offline, so licence texts are in `app/config/licenses/`.
- Release builds are shrunk by R8. Classes that are only found by reflection or annotations need a rule in `app/proguard-rules.pro`. Always start the
  release build once: a missing rule only shows as a crash.

## Things that are easy to break

- **The engine is exact as long as it can be.** Fractions stay fractions (`Rational`), everything else has the digits of the setting Precision. `Fast`
  calculates with ordinary numbers and is only for graphs and searches. Long loops have to notice that their thread is interrupted.
- **Keys get their fill from `layout_keyRole`** (number, operator or equals), which the key styles set. `KeypadLayout` computes the shades from the
  theme, so do not set key backgrounds in layouts.
- **Lists that open from a box use `ChoiceAdapter`**, not `ArrayAdapter`, which Android filters down to the current choice.
- **Settings screens are drawn as cards by `SettingsCards`.** Custom preference layouts need their own padding and no background.
- **Do not give calculator keys fixed sizes.** `KeypadLayout` sizes them for every screen. Check a small phone, a large system font and
  a tablet after layout changes.
- **Theme and start mode are saved as translated text.** `chosenTheme` and `prefmodekey` hold the value of a string
  resource such as `R.string.dark_theme`. Only modes of extensions are saved with their id.
  `component/LocalizedPrefs.kt` converts values saved in another language at startup. When adding a language, add its tag to the list there.
- **The night mode is set in `YetCalc.onCreate`**, before the first screen exists. Set later, Android drops it when another screen opens, and views that are made
  after that get the colors of the phone. Test themes with the phone in the opposite mode, and after coming back from the settings.
- **Backups only contain known settings.** Add every new preference key to `component/Backup.kt`.
- **= must finish before the next key is handled.** Fast typing breaks otherwise. Use `ResultLoader` for calculations
  instead of starting coroutines directly.
- **Some strings are used as keys, not only as labels.** Search for usages before changing or removing a string.
- **Translations come from [Toolate](https://toolate.othing.xyz/engage/yetcalc/) (Weblate).** Add new strings to
  `values/strings.xml` only, and do not hand-edit other languages unless a build or a crash requires it.
- **F-Droid compares its build with the APK on GitHub.** Both must be identical, so text files that go into the APK as they are need fixed line ends in
  `.gitattributes`.
- **The licence notes and `dependenciesInfo`/`vcsInfo` settings exist for F-Droid.** Leave them in place.
- **Themes made of a few colors** use the style `ColorTheme`. A new festive theme needs its colors, a style, an icon and an entry in `FestiveTheme`; the unit
  test checks that it is readable. Do not use fixed colors in layouts, they ignore the theme.
- **Graphs are prepared on one background thread** by `SceneMaker`, and only the newest request waits. `GraphView` moves the finished drawing until
  the next one is there, so do not calculate curves in `onDraw`.
- **A new mode** has to be added to `CalcBaseActivity.modes`, `HomeActivity`, `LocalizedPrefs`, `ShortcutManager`, `HomePreference` and its layout.
- **Imported themes replace the `custom_*` colors at runtime** with `ColorResourcesOverride`, a restricted class of the Material library. Check that they
  still work after every update of that library. The keys in theme files (`ColorRole.key`) must not change.
- **The floating calculator is optional.** Only ask for its permission when someone opens it, and do not use that permission elsewhere.
- **Internet access is only for currency rates, the two catalogues and downloading a model**, each only after the user opened or asked for it. Nothing
  about the user is sent. Do not add other network calls. New sources need a mention in `HELP.md` and the store text.
- **Extensions are data, never code.** They are checked by `parseExtension` before they are stored. The format is described in `FORMAT.md` of the
  extension repository. Raise `EXTENSION_FORMAT` only for changes that older versions cannot read.
- **Extensions choose icons by name** from `EXTENSION_ICONS`. The names are part of the format: never rename or remove one, and add new ones also to `ICONS` in
  `scripts/catalog.py` and to `FORMAT.md` of the extension repository. Unknown names show a puzzle piece.
- **The catalogues need `index.json`, whose hashes must fit the files.** The repositories build it with a script. Download numbers come from GitHub
  releases, the app does not count anything.
- **The language model stays optional.** No model in the APK, no download without the sheet that explains size and phone. `MODEL_OFFERS` has fixed versions
  with hashes and only free licences. The model writes formulas, the engine calculates, and `readAnswer` rejects answers that skip or invent numbers.
- **The sentence reader takes its words from `ask_*` strings.** They are lists, not texts, so their comments explain the format to translators.
- `minSdk` is 28. Newer APIs need a version check.

## Workflow

- Work on a version branch such as `v2.1.0`, created from `main`. Do not commit directly to `main`.
- Merge contributor pull requests with a merge commit, so that authorship is kept.
- Keep changes focused. Match the style of the file you are editing.
- For a release, raise `versionCode` and `versionName` in `app/build.gradle.kts`, update the version shown on the About
  screen (`VERSION_NUM` and `VERSION_NAMEANDNUM` in every `values*/strings.xml`) and add
  `fastlane/metadata/android/en-US/changelogs/<versionCode>.txt` (500 characters at most).
- A larger release can get a new code name: change `VERSION_NAMEANDNUM` and `back_nin_naction` in every `values*/strings.xml`, and the picture of the
  hidden version screen (`BloomView`).
- Update `HELP.md` when users will notice the change. The app shows it in Settings > About > Help, so only use what `HelpText.kt` can read:
  sections with `##`, numbered questions, indented answers, numbered lists, links and inline code. `HelpTextTest` checks this.
- Do not push, tag, publish or change signing unless the maintainer asks.

## Agent log

Add one short entry per piece of work to the top of `AGENT_LOG.md`: date, model, what changed, how it was checked, and
anything the next developer should know.

Never record:

- prompts, chat content or quotes from anyone
- names, emails, usernames, local paths or machine details
- keys, tokens, signing details or unpublished security problems
- criticism of people or their work
