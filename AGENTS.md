# AGENTS.md

Guide for AI coding agents working on yeetCalc. Read this before changing anything, and add an entry to
[AGENT_LOG.md](AGENT_LOG.md) when you finish.

## What this is

yeetCalc is this branch's renamed, debloated offline variant of yetCalc, a free and open source Android calculator written in Kotlin with XML views (no Compose). It retains the basic/scientific calculator, an offline standard-unit converter, and date/time calculations, and is designed to run on Android 9 and later.

The variant keeps the upstream application ID and F-Droid-sensitive dependency configuration, but this branch is a separate source variant rather than an F-Droid release. The upstream package is published on [F-Droid](https://f-droid.org/packages/yetzio.yetcalc/) and GitHub Releases.

## Layout

Single module, `:app`, package `yetzio.yetcalc`. Under `app/src/main/java/yetzio/yetcalc/`:

| Path | Contents |
| --- | --- |
| `component/` | `Calculator` (mXparser), `UnitConv`, history, backup and preference keys (`SharedPrefs.kt`) |
| `views/` | Activities; `views/fragments/` has one fragment per converter group, `views/preferences/` the settings screens |
| `config/` | `CalcBaseActivity` (fixed black/red theme), shortcuts |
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

**Do not upgrade these:**

| Dependency | Pinned to | Why |
| --- | --- | --- |
| `org.mariuszgromada.math:MathParser.org-mXparser` | `4.4.3` | Later major versions are not under a FOSS licence, which would remove the app from F-Droid |
| AboutLibraries (libraries **and** Gradle plugin) | `11.3.0-rc02` | Newer versions do not generate the `R.raw.aboutlibraries` JSON that `YetLibsActivity.fixIncorrectLicenseNotes()` reads and corrects |

For everything else:

- Use stable releases only. No alpha, beta or RC versions.
- Only add libraries with a FOSS licence. No trackers, ads, analytics or Google Play Services.
- Upgrade AGP, Gradle and Kotlin together. Before raising AGP or Gradle, check that F-Droid can build that pair. Good
  evidence is an app whose latest build in [fdroiddata](https://gitlab.com/fdroid/fdroiddata) already uses it.
- AGP 9 compiles Kotlin itself. Do not apply `org.jetbrains.kotlin.android` in `app/build.gradle.kts`.
- Keep `android.newDsl=false` in `gradle.properties`. The pinned AboutLibraries plugin needs the legacy variant API, and
  without it `R.raw.aboutlibraries` is not generated. AGP 10 removes this option, so stay on AGP 9.x until that is solved.
- After any build tooling change, check that the generated `aboutlibraries.json` still lists the libraries,
  including mXparser.

## Things that are easy to break

- **Keys get their fill from `layout_keyRole`** (number, operator or equals), which the key styles set. `KeypadLayout` computes the shades from the
  theme, so do not set key backgrounds in layouts.
- **Settings screens are drawn as cards by `SettingsCards`.** Custom preference layouts need their own padding and no background.
- **Do not give calculator keys fixed sizes.** `KeypadLayout` sizes them for every screen. Check a small phone, a large system font and
  a tablet after layout changes.
- **This build is English-only and has one fixed black/red theme.** The retained start-mode preference stores one of the English labels. `component/LocalizedPrefs.kt` clears obsolete theme, currency, and programmer-mode preferences during upgrade.
- **Backups only contain known settings.** Add every new preference key to `component/Backup.kt`.
- **= must finish before the next key is handled.** Fast typing breaks otherwise. Use `ResultLoader` for calculations
  instead of starting coroutines directly.
- **Some strings are used as keys, not only as labels.** Search for usages before changing or removing a string.
- **F-Droid compares its build with the APK on GitHub.** Both must be identical, so text files that go into the APK as they are need fixed line ends in
  `.gitattributes`.
- **The licence notes and `dependenciesInfo`/`vcsInfo` settings exist for F-Droid.** Leave them in place. The generated `R.raw.aboutlibraries` must remain available and the mXparser licence correction must keep working. Do not use fixed colors in layouts; they ignore the theme.
- **The floating calculator is optional.** Only ask for its permission when someone opens it, and do not use that permission elsewhere.
- **This build is intentionally offline.** Do not add network permissions or network calls.
- `minSdk` is 28. Newer APIs need a version check.

## Workflow

- Work on a version branch such as `v2.1.0`, created from `main`. Do not commit directly to `main`.
- Merge contributor pull requests with a merge commit, so that authorship is kept.
- Keep changes focused. Match the style of the file you are editing.
- For a release, raise `versionCode` and `versionName` in `app/build.gradle.kts`, update the version shown on the About
  screen (`VERSION_NUM` and `VERSION_NAMEANDNUM` in every `values*/strings.xml`) and add
  `fastlane/metadata/android/en-US/changelogs/<versionCode>.txt` (500 characters at most).
- A larger release can get a new code name: change `VERSION_NAMEANDNUM` and `back_nin_naction` in every `values*/strings.xml`, and the picture of the
  hidden version screen (`NorthernLightsView`).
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
