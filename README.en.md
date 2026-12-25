<div align="center">

<img src="fastlane/metadata/android/en-US/images/icon.png" width="112" alt="Clock app icon">

<h1>Clock (BetterClock)</h1>

<p><strong>Language</strong>: <a href="README.md">简体中文</a> | English</p>

<p><strong>An Android clock app supporting both Miuix (default) and Material 3 Expressive.</strong><br>
Alarms, timers, stopwatch, world clock and a visual rule engine. No account, core features work offline, network strictly scoped to holiday sync and update checks.</p>

<p>
<img src="https://img.shields.io/badge/Android-10%2B-3DDC84?logo=android&logoColor=white" alt="Android 10+">
<img src="https://img.shields.io/badge/Kotlin-Compose-7F52FF?logo=kotlin&logoColor=white" alt="Kotlin + Compose">
<img src="https://img.shields.io/badge/UI-Miuix%20%26%20MD3-4285F4" alt="Miuix & MD3">
<a href="LICENSE"><img src="https://img.shields.io/badge/License-GPL--3.0-green" alt="GPL-3.0 License"></a>
</p>

</div>

**BetterClock** (launcher display name: **Clock** / **时钟**) is initiated and maintained by **白鹿原嚒** ([`COLDESTBOW30654`](https://github.com/COLDESTBOW30654)). Simplified Chinese is the default language, with full English support included.

> **Development note**: This project is **AI-led and developed by AI agents** (architecture, implementation, tests, documentation and localization are produced primarily by AI agents; the maintainer handles product direction, key decisions and on-device verification).

## Features

### Alarms and smart holidays

- Scheduled as real alarm clocks: exempt from Doze, Direct Boot aware (rings before first unlock after reboot), and shown on the lock screen and in the status bar
- Re-resolved against your current time zone whenever it changes, so DST and travel don't shift them
- Repeat schedules, one-shot dates, pause ranges, skip next, snooze, custom ringtones, vibration, volume ramp, volume-button actions and dismiss challenges (math or hold)
- **Smart workdays and rest days**: ships with offline 2025-2027 Chinese statutory holiday and makeup workday tables (`NateScarlet/holiday-cn`), resolved with four-tier priority: **manual override > online cache > system calendar snapshot > built-in table > Mon-Fri fallback**
- **Offline Chinese lunar calendar and 24 solar terms**: pure-Kotlin 1900-2100 solar/lunar converter (with leap months, month-end and traditional festivals) plus 24 solar terms, with no network or ICU dependency
- Tap any date in the upcoming preview to apply a quick rest or makeup-workday override
- Built-in self-check screen that reads your device's actual settings and opens the relevant settings page when something could stop an alarm from ringing

### Scratch 3.0 rule block editor and global alarm rules

- **Authentic Scratch 3.0 visual system**: hat, C-container, E-branch, hexagonal boolean, pill reporter and stack notch shapes across 9 saturated light/dark category palettes
- **Three-mode workbench**: losslessly switch between structured blocks, a free 2D zoom/pan canvas (0.5x-1.8x zoom, magnetic snap glow, trash-can delete, auto-arrange, fit), and a read-only expression tree
- **Rich conditions and expressions** (limits: depth `8`, `120` nodes, `16` variables):
  - Logic and control: `AND`, `OR`, `NOT`, `XOR`, `At least N`, `If...then...else...`, relative date offset (`-30..+30` days)
  - Consecutive streaks and periods: first/last/Nth/reverse-Nth day and length of consecutive workday or rest-day runs, week/month workday ordinals (forward and reverse), workday + weekday (`ON_DAY` / `RUN_CONTAINS`)
  - Calendar and lunar rules: every N days/weeks/months, exact dates/ranges, month days/end/days-from-end, Nth weekday of month, odd/even ISO week, quarter, leap year, day-of-year range, yearly date, lunar dates/leap mode/traditional festivals, solar terms and offsets
  - Operators and variables: nested overflow- and divide-by-zero-safe math/date-metric expressions, numeric comparisons, and user-defined boolean/number variables
- **Global alarm rules** (Alarms top-bar shortcut, Settings -> Alarms -> Global alarm rules, or Alarm editor):
  - Hat block `When evaluating an alarm` manages all alarms dynamically with time, label, repeat-kind and ID filters
  - 14 actions: skip, mute only, shift time (`-180..+180` minutes monotonically across midnight), disable until re-enabled (executed strictly at actual fire time), override label/vibration/volume ramp/snooze length and limit/challenge/ringtone/auto-silence/volume buttons, and stop matching
  - Per-rule priority (`FORCE_OVERRIDE` or `IF_UNSET`); each alarm can opt out via its toggle, with row badges showing shifts, mutes, rule-disabled state and matched rules
- Ships with 9 single-alarm presets and 3 global presets, a **read-only sandbox tester** (day streak facts, per-block evaluation trace and final variables), and `betterclock-rule` JSON clipboard import/export

### Timers, stopwatch, world clock and bedtime

- 5-tab adaptive shell: **Alarms / Timers / Stopwatch / World clock / Settings** (switches to a navigation rail on tablets and foldables)
- Multiple timers at once with keypad or text-field input, saved presets, notification controls, and independent vibration and volume-ramp settings
- Stopwatch with laps (fastest/slowest highlighted, notification controls, zero wake locks)
- World clocks using Android's built-in IANA time-zone database, Han substring search, automatic local-time row while travelling, optional seconds and compact home clock
- A live pill keeps a running timer or stopwatch visible on every tab
- Optional bedtime mode (uses user-granted Do Not Disturb access and always lets alarms through)

### Widgets and Quick Settings tiles

- Six home-screen widgets: next alarm, timer, digital clock, analog clock, stopwatch and quick timer
- Per-widget theme selection or dynamic wallpaper colours
- Next-alarm and quick-timer Quick Settings tiles

### Dual design system, liquid glass and polish

- **Miuix (default, HyperOS-inspired)**: collapsible large-title top bar, rounded preference cards, native wheel pickers and HyperOS-stroke vector icons; supports light, dark, pure black (AMOLED) and an independent dynamic-color switch (**off by default**)
- **Liquid glass (Miuix, Android 13 / API 33+ only)**: off by default. Uses `Kyant0/AndroidLiquidGlass` 3-layer optics on the floating bottom navigation bar (supports both tap and continuous drag), live pill and FAB; honours Reduce motion and prevents self-sampling (disabled on ringing screens for legibility)
- **Material 3 Expressive**: switchable in Settings -> Appearance, keeping its independent dynamic-color default (on), layout density, expressive button shapes and reduce-motion settings
- Edge-aware predictive back animations (bottom bar stays fixed while pages scale with damped translation and corner rounding)
- Plain clock launcher icon by default, with an alternate flower icon option in Settings -> Appearance
- Per-app language setting with Simplified Chinese (`values/` and `values-zh/`) and English (`values-en/`)

### Interop and backup

- Implements Android's standard `AlarmClock` intents in full (deep-link scheme: `betterclock://`)
- Exports and imports alarms, timers, world clocks, settings, rule templates, manual holiday overrides and the global alarm program as `betterclock-backup-v1.json` (format **v4**, backward compatible with v1-v3; see [`docs/en/BACKUP.md`](docs/en/BACKUP.md))
- Open-source license, privacy policy and changelog are readable offline inside the app

## Build from source

```sh
git clone --recurse-submodules https://github.com/COLDESTBOW30654/BetterClock.git
cd BetterClock
./gradlew assembleDebug
```

`floret-kit` is a submodule built from source as a Gradle composite build, so `--recurse-submodules` is required. Set `ANDROID_HOME`, or add `sdk.dir=...` to a gitignored `local.properties` / `floret-kit/local.properties`. See [CONTRIBUTING.en.md](CONTRIBUTING.en.md) for tests and lint.

## Branches and releases

Daily development happens on local `dev` without pushing every change. Pushing a bumped stable `versionName` (`X.Y.Z`) with a strictly `+1`-incremented `versionCode` to `main` triggers [`.github/workflows/release.yml`](.github/workflows/release.yml) on JDK 25 to run checks, unit tests and R8 release builds, then sign and publish the `vX.Y.Z` GitHub Release (attaching `universal`, `arm64-v8a`, `armeabi-v7a`, `x86` and `x86_64` APKs, `.sha256`, `SHA256SUMS.txt`, `release-meta.json` and `mapping.txt`, with the full SHA-256 table in the release notes). Optional dev pre-releases (`X.Y.Z-dev.N`) can be cut manually via `workflow_dispatch`. See the [Releasing guide](docs/en/RELEASING.md).

## Documentation

- [Contributing](CONTRIBUTING.en.md): workflow, build and architectural rules
- [Plan](docs/en/PLAN.md): spec and design rationale
- [Roadmap](docs/en/ROADMAP.md): completed milestones and future scope
- [Architecture](docs/en/ARCHITECTURE.md): layers and implementation details
- [Backup format](docs/en/BACKUP.md): JSON export schema (v4)
- [Releasing](docs/en/RELEASING.md): release runbook
- [Privacy policy](docs/en/PRIVACY.md): source privacy policy
- [Provenance](docs/en/PROVENANCE.md): upstream and third-party notices and licenses
- [Changelog](CHANGELOG.en.md): released and unreleased changes

## Contributing

Bug reports, ideas and patches are welcome on [GitHub Issues](https://github.com/COLDESTBOW30654/BetterClock/issues). Read [CONTRIBUTING.en.md](CONTRIBUTING.en.md) before writing code.

## Localization (i18n)

Simplified Chinese is the default and fallback language:

- `app/src/main/res/values/`: Simplified Chinese (default fallback)
- `app/src/main/res/values-zh/`: Simplified Chinese (prevents `[zh-CN, en-US]` system lists from matching English)
- `app/src/main/res/values-en/`: English

Run `python3 scripts/check_translations.py` after editing string resources.

## Privacy

This app contains no analytics, tracking, ads, crash-reporting SDK or third-party tracking services. Your alarms, timers, world clocks and custom rules always remain in private on-device (and Direct Boot device-protected) storage.

Network usage is strictly scoped to user-initiated or explicitly enabled static holiday JSON sync (default `NateScarlet/holiday-cn` or a custom HTTPS URL) and update checks (sending only standard HTTP request metadata, never alarms, timers, labels or user profiles). The optional runtime `READ_CALENDAR` permission is requested only when you select system calendars to snapshot holiday events locally in device-protected storage. Crash reports stay local unless you manually copy and submit them to GitHub Issues.

See [`docs/en/PRIVACY.md`](docs/en/PRIVACY.md).

## Licence

This project (and the derivative work as a whole) is licensed under the [GNU General Public License v3.0 (GPLv3)](LICENSE).

This project is derived from [`makiolaj/clockula`](https://gitea.jeanlucmakiola.de/makiolaj/clockula/) by Jean-Luc Makiola (originally licensed under the MIT License; full text and copyright notice preserved in [`licenses/MIT.txt`](licenses/MIT.txt)). Third-party assets and submodule licences are documented in [`docs/en/PROVENANCE.md`](docs/en/PROVENANCE.md).
