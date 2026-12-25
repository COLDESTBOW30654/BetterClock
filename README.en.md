<div align="center">

<img src="fastlane/metadata/android/en-US/images/icon.png" width="112" alt="Clock app icon">

<h1>Clock (BetterClock)</h1>

<p><strong>Language</strong>: <a href="README.md">简体中文</a> | English</p>

<p><strong>A Material 3 Expressive clock app for Android.</strong><br>
Alarms, timers, stopwatch and world clock. No account, core features work offline, network used only for update checks.</p>

<p>
<img src="https://img.shields.io/badge/Android-10%2B-3DDC84?logo=android&logoColor=white" alt="Android 10+">
<img src="https://img.shields.io/badge/Kotlin-Compose-7F52FF?logo=kotlin&logoColor=white" alt="Kotlin + Compose">
<img src="https://img.shields.io/badge/Material%203-Expressive-4285F4" alt="Material 3 Expressive">
<a href="LICENSE"><img src="https://img.shields.io/badge/License-GPL--3.0-green" alt="GPL-3.0 License"></a>
</p>

</div>

**BetterClock** (launcher display name: **Clock** / **时钟**) is maintained by **白鹿原嚒** ([`COLDESTBOW30654`](https://github.com/COLDESTBOW30654)). Simplified Chinese is the default language, with full English support included.

## Features

### Alarms

- Repeat schedules, snooze, custom ringtones and per-alarm settings
- Scheduled as real alarm clocks: exempt from Doze, and shown on the lock screen and in the status bar
- Re-resolved against your current time zone whenever it changes, so DST and travel don't shift them
- Built-in self-check screen that reads your device's actual settings and opens the relevant settings page when something could stop an alarm from ringing

### Timers, stopwatch and world clock

- Several timers at once, controllable from the notification shade
- Stopwatch with laps
- World clocks from the IANA time-zone database built into Android, with Han substring search for Chinese cities
- A running timer or stopwatch stays reachable from every tab

### Widgets and Quick Settings tiles

- Six home-screen widgets: next alarm, timer, digital clock, analog clock, stopwatch and quick timer
- Per-widget theme selection or dynamic wallpaper colours
- Next-alarm and quick-timer Quick Settings tiles

### Works with other apps

- Implements Android's standard `AlarmClock` intents in full (deep-link scheme: `betterclock://`)
- Exports and imports alarms, timers, world clocks and settings as `betterclock-backup-v1.json` (see [`docs/en/BACKUP.md`](docs/en/BACKUP.md))

### Design and privacy

- Material 3 Expressive throughout, with dynamic colour on Android 12+, light/dark/black themes, and expressive motion and shapes
- Uses the plain clock icon by default, with an alternate flower icon option in Settings → Appearance
- Per-app language setting with Simplified Chinese (`values/` and `values-zh/`) and English (`values-en/`)
- Core features (alarms, timers, stopwatch, world clock, backup and legal pages) work fully offline on device
- No telemetry, no analytics and no ads; network access is strictly limited to checking for updates and fetching GitHub Releases notes (no personal data uploaded)

## Build from source

```sh
git clone --recurse-submodules https://github.com/COLDESTBOW30654/BetterClock.git
cd BetterClock
./gradlew assembleDebug
```

`floret-kit` is a submodule built from source as a Gradle composite build, so `--recurse-submodules` is required. Set `ANDROID_HOME`, or add `sdk.dir=…` to a gitignored `floret-kit/local.properties`. See [CONTRIBUTING.en.md](CONTRIBUTING.en.md) for tests and lint.

## Releases

Pushing a stable version (`X.Y.Z`) to `main` or a beta (`X.Y.Z-beta.N`) to `release/**` triggers [`.github/workflows/release.yml`](.github/workflows/release.yml) to build and publish a GitHub Release (or upload an unsigned APK artifact if signing secrets are not yet configured).

## Documentation

- [Contributing](CONTRIBUTING.en.md): workflow, build and architectural rules
- [Plan](docs/en/PLAN.md): spec and design rationale
- [Roadmap](docs/en/ROADMAP.md): completed milestones and future scope
- [Architecture](docs/en/ARCHITECTURE.md): layers and implementation details
- [Backup format](docs/en/BACKUP.md): JSON export schema
- [Releasing](docs/en/RELEASING.md): release runbook
- [Privacy policy](docs/en/PRIVACY.md): source privacy policy
- [Provenance](docs/en/PROVENANCE.md): upstream and third-party notices and licenses

## Contributing

Bug reports, ideas and patches are welcome on [GitHub Issues](https://github.com/COLDESTBOW30654/BetterClock/issues). Read [CONTRIBUTING.en.md](CONTRIBUTING.en.md) before writing code.

## Localization (i18n)

Simplified Chinese is the default and fallback language:

- `app/src/main/res/values/`: Simplified Chinese (default fallback)
- `app/src/main/res/values-zh/`: Simplified Chinese (prevents `[zh-CN, en-US]` system lists from matching English)
- `app/src/main/res/values-en/`: English

Run `python3 scripts/check_translations.py` after editing string resources.

## Privacy

This app contains no analytics, tracking, ads, crash-reporting SDK or third-party tracking services. Your alarms, timers and world clocks always remain in private on-device storage.

Network usage is strictly scoped to user-initiated or explicitly enabled static holiday JSON sync (default `NateScarlet/holiday-cn` or a custom HTTPS URL) and update checks (sending only standard HTTP request metadata, never alarms, timers, labels or user profiles). The optional runtime `READ_CALENDAR` permission is requested only when you select system calendars to snapshot holiday events locally in device-protected storage. Crash reports stay local unless you manually copy and submit them to GitHub Issues.

See [`docs/en/PRIVACY.md`](docs/en/PRIVACY.md).

## Licence

This project (and the derivative work as a whole) is licensed under the [GNU General Public License v3.0 (GPLv3)](LICENSE).

This project is derived from Clockula by Jean-Luc Makiola (originally licensed under the MIT License; full text and copyright notice preserved in [`licenses/MIT.txt`](licenses/MIT.txt)). Third-party assets and submodule licences are documented in [`docs/en/PROVENANCE.md`](docs/en/PROVENANCE.md).
