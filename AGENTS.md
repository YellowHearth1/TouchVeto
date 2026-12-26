# Working on TouchVeto

TouchVeto is an Android app that blocks ghost touches of a damaged touchscreen: an accessibility service lays invisible
windows over the damaged spots and swallows the touches there. See [README.md](README.md) for what it does and cannot do.

**Somebody has a phone that presses itself and wants help?** Follow
[.claude/skills/diagnose-ghost-touches/SKILL.md](.claude/skills/diagnose-ghost-touches/SKILL.md). No code has to change.

## Build and test

```sh
./gradlew :app:testDebugUnitTest :app:lintDebug
./gradlew :app:assembleRelease -PdebugKey   # an APK for your own phone; publishing: docs/SIGNING.md
python3 -m unittest discover -s tools
```

Needs JDK 17 or newer, the Android SDK (`ANDROID_HOME`) with platform 37.2 and build tools 37.0.0; Python 3.10 or newer
for the tools.

## Layout

| Path | What lives there |
|---|---|
| `app/src/main/kotlin/…/GuardService.kt` | the service: windows over the spots, closing the shade |
| `…/CoverTouch.kt` | one touch on a window: when the window steps aside so that the shade cannot take the touch |
| `…/CoverPlan.kt` | what is covered now: the pure rules that keep the person from being locked out |
| `…/PressSign.kt` | the sign on the lock screen that the screen has pressed itself: how long it stays, how it looks |
| `…/AndroidVersion.kt` | what each version of Android can do, from 7.0 (API 24) on; every branch by version asks here |
| `…/Zone.kt` | rectangles in fractions of the upright screen, joining, the limit |
| `…/TouchRecord.kt`, `TouchJournal.kt` | the journal and the guess whether a touch is false |
| `…/MainScreen.kt`, `SpotActivity.kt`, `ScanActivity.kt`, `JournalScreen.kt` | the screens, Compose with Material 3 |
| `tools/touchscreen.py` | parsing and judging `getevent` and `dumpsys` output, no phone needed |
| `tools/touch_doctor.py` | the command line that talks to a phone through adb |
| `tools/make_signing_key.py` | makes the key of published builds once, see [docs/SIGNING.md](docs/SIGNING.md) |

## Rules that must not break

- **Nobody may be locked out of their phone.** Spots take at most 20 % of the screen. At least one navigation button stays free
  in every rotation: two thirds of the bar on a phone, all of it from a smallest width of 600 dp on. On the lock screen and in the app itself only the status bar is blocked, or the camera strip when
  the phone is on its side. A change here needs a test in `CoverPlanTest` or `ZoneTest`.
- **Never rename `GuardService` or the application ID.** Android remembers an allowed accessibility service by its name:
  after an update with another name the protection would be off for everybody, without a word.
- **No exported way to change the spots.** No broadcast, activity extra or provider: any app could use it to block the
  screen. The tools tell the person what to press instead.
- **Android 7.0 (API 24) is the oldest version.** Compose needs it, and only from there on can the service read its spots
  before the first unlock. A new difference between versions goes into `AndroidVersion` with a test.
- **No permissions and no internet.** The service asks for no events and cannot read window content.
- Spots are stored as fractions of the upright screen, so they survive rotation and a change of resolution.
- The tools ask before they change anything on a phone, put settings back, work only with the chosen device and never
  assume a model, a size or an address.

## Conventions

- Code and comments in English; interface texts in `values/` (English) and `values-uk/` (Ukrainian), always both.
- Material 3 components as they are; no new dependencies without a strong reason.
- Commit messages in Ukrainian, one line about the change.
- Nothing private in files, commits, issues or pictures: no real addresses, serial numbers, home paths, names of people or
  quoted messages. Notes of that kind belong in `.private/`, which git ignores.
- Third-party code, icons and fonts are named in [THIRD-PARTY-NOTICES.md](THIRD-PARTY-NOTICES.md) as their licence asks.
- Examples and test data use invented devices and addresses from `192.0.2.0/24`.
