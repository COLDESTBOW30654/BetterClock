**Language**: [简体中文](../PLAN.md) | English

# BetterClock — implementation plan

> This document records the foundational architecture decisions and rationale inherited from upstream [`makiolaj/clockula`](https://gitea.jeanlucmakiola.de/makiolaj/clockula/) (MIT licence). Additions introduced in BetterClock (default Miuix theme, liquid glass, smart holidays and lunar calendar, Scratch 3.0 rule blocks, global alarm rules, Room v6, Backup v4) are tracked in [`../../README.en.md`](../../README.en.md), [`../../CHANGELOG.en.md`](../../CHANGELOG.en.md) and [`BACKUP.md`](BACKUP.md).

An Android **clock** app supporting Miuix (default) and Material 3 Expressive (project name **BetterClock**,
display name **Clock** / **时钟**): alarms, timers, stopwatch, world clock and a visual rule engine.
Maintained by **白鹿原嚒**
([`COLDESTBOW30654`](https://github.com/COLDESTBOW30654)).

Identifiers: `applicationId = io.github.coldestbow30654.betterclock` (internal
Kotlin `namespace` remains `de.jeanlucmakiola.clockula`), project name
**BetterClock**, app display name **Clock** (**时钟** in Simplified Chinese),
licence GPL-3.0, `minSdk 29` / `targetSdk 36` / `compileSdk 37`.

---

## 0. The thesis — and the honest asterisk

The ideal design goal is *a nice M3-Expressive front end over open backends, no
reinvented storage or sync*.

**BetterClock cannot do that, and pretending otherwise would be a lie.** There is
no open provider behind a clock. Alarms, timers and laps are the app's own data,
and BetterClock therefore **owns its own storage by design**, not as a fallback
posture.

So the open-standards commitment is *relocated*, not dropped. BetterClock
honours it in three concrete places:

1. **The platform alarm contract.** BetterClock implements
   `android.provider.AlarmClock` in full (§6), so Assistant, automation apps and
   anything else that speaks the standard intent vocabulary can drive it. That
   contract *is* the open interface for clocks on Android. Being a good citizen
   of it is the thesis, applied.
2. **IANA tzdata.** World clocks are IANA zone IDs, not a bespoke city table (§5).
3. **Your data leaves whenever you want.** A documented, versioned JSON backup
   format via SAF (§7). Data you can't take with you isn't really yours.

### The one rule that keeps this honest

BetterClock owns storage, but **nothing above the data layer knows Room exists**.
The app talks to `AlarmRepository` / `TimerRepository` / `WorldClockRepository` /
`StopwatchRepository`; only the DAOs and one data source per aggregate touch Room
entities. Domain models are plain Kotlin. **Never let a Room entity or a
`@Query` string leak above the data layer**. That layering discipline ensures
storage can be swapped cleanly without touching the UI.

---

## 1. Locked decisions

| # | Decision | Why |
|---|---|---|
| 1 | **Four surfaces in v1**: alarms, timers, stopwatch, world clock. | The complete stock-clock feature set. Anything less reads as a toy next to the app it wants to replace. |
| 2 | **Home-screen widgets (next alarm, running timer, clock) are in v1, in M10.** The initial plan excluded QS tiles, screensaver, and bedtime. | Widgets are the cheapest way to make the live pill's promise ("a running timer is never invisible") reach past the app itself, and M10 already touches every piece of state a widget reads. The other three were excluded from the initial v1 scope to keep it manageable; see `ROADMAP.md` and `ARCHITECTURE.md` for subsequent additions and current status. |
| 3 | **Full `AlarmClock` intent contract** + next-alarm publishing via `setAlarmClock`. | §6. This is the thesis. |
| 4 | **Room + DataStore + JSON export.** | Repeat rules, per-alarm overrides and lap history want a real schema. Prefs stay DataStore. Backup is an open documented format. |
| 5 | **Maximum alarm reliability**, including a self-check diagnostics screen. | §4. An alarm that doesn't ring is a dead app. This is the whole value proposition, not a nice-to-have. |
| 6 | **Seed `#6B7A5C`** (muted sage). | §8. |
| 7 | **Four tabs + a live pill.** | §9. Stock-familiar navigation; the pill fixes the stock clock's worst flaw. |
| 8 | **GitHub-canonical.** | §10. Repository, issues, PRs, tags, and releases live on `github.com/COLDESTBOW30654/BetterClock`. |
| 9 | **`floret-kit` consumed as a submodule**, with shared preferences and DI helpers extracted into library modules (`core-prefs` + `core-di`). | §3. Reuses shared UI components and core utilities via a Gradle composite build. |

---

## 2. Foundation & tooling

The project uses the following layering and infrastructure setup:

| Area | Setup |
|---|---|
| Gradle setup, version catalog, `settings.gradle.kts`, repro rules | Android Gradle project with Room + KSP + Hilt |
| Release pipeline | `.github/workflows/release.yml` (§10) |
| Store metadata & community templates | `fastlane/metadata/android/`, `.github/ISSUE_TEMPLATE/`, `.github/PULL_REQUEST_TEMPLATE.md` |
| Crash reporting & locale switching | `core-crash` wiring, `core-locale` + `locales_config.xml` |
| Theme structure | `ui/theme/Color.kt` + `Theme.kt` over `FloretExpressiveTheme`, seed `#6B7A5C` |
| Settings composition | `GroupedSurface` / `GroupedRow` / `OptionPicker` for clock-specific settings |
| Export via SAF | `data/export`, `DocumentFile`, JSON format |
| Test stack | JUnit 5 + Truth + Turbine |

**Deliberately kept app-local:** the alarm and reminder *scheduler*. Schedulers
stay inside the app because exact alarms, full-screen intents, a ringing
foreground service, and DST-correct recurrence are tightly coupled to clock
semantics.

---

## 3. floret-kit

Consumed as a git submodule + Gradle composite build:
`includeBuild("floret-kit")`, `implementation("de.jeanlucmakiola.floret:<module>")`,
with a gitignored `floret-kit/local.properties` locally and `ANDROID_HOME` in CI.

**Core modules used:** `identity` (theme factory + motion + predictive back),
`components` (`GroupedSurface`/`GroupedRow`, `CollapsingScaffold`, `OptionPicker`,
`OptionCard`, `DialogControls`, `AboutCard`, `LanguagePickerRow`, `pastelize`),
`core-locale`, `core-crash`, `core-time`.

**Extracted utility modules:** `core-prefs` (`ThemeMode`, `dynamicColor`, the
typed DataStore wrapper, `toEnum()`) and `core-di` (`@IoDispatcher` + provider),
alongside `core-backup`, `core-android`, `glance`, and `ring` as consumed by the
current app build.

**Deliberately deferred:** `core-notification`. BetterClock's notification needs
(full-screen intents, ringing services, media-session-grade audio focus) are
heavier than general-purpose apps, so notification logic stays app-local rather
than risking a leaky shared abstraction.

---

## 4. The alarm engine — the hard part

Everything else in this app is a readout. This is the engineering.

### Scheduling

- An alarm stores a **local time-of-day + a repeat-day set**, never an absolute
  instant. The next fire time is *resolved* against the device's current zone
  every time it is scheduled.
- Re-resolve on: fire, snooze, edit, enable/disable, `BOOT_COMPLETED`,
  `TIME_SET`, `TIMEZONE_CHANGED`, and `MY_PACKAGE_REPLACED`. DST transitions are
  handled by this re-resolution, not by arithmetic on stored millis. A 02:30
  alarm on a spring-forward night has a defined, tested behaviour.
- Scheduled with `AlarmManager.setAlarmClock()`, not `setExactAndAllowWhileIdle`.
  `setAlarmClock` is the only variant the system treats as a user-visible alarm:
  it is doze-exempt, and it populates `getNextAlarmClock()`, which is what draws
  the status-bar alarm icon and the lockscreen line. Permission is
  `USE_EXACT_ALARM` (install-granted for apps whose core function is an alarm
  clock) with a `SCHEDULE_EXACT_ALARM` fallback path.
- Only the **single next** alarm is registered with `AlarmManager` at a time;
  firing re-resolves and registers the following one. Registering all of them
  invites drift and quota trouble.

### Ringing

`AlarmManager` → `BroadcastReceiver` → foreground service (which owns audio +
vibration and survives the receiver's 10-second window) → full-screen-intent
notification whose content intent is the ring activity.

- Full-screen intent on Android 14+ needs `USE_FULL_SCREEN_INTENT`; check
  `canUseFullScreenIntent()` and deep-link to the grant screen when denied. A
  denied FSI must degrade to a high-priority heads-up notification that still
  rings, never to silence.
- Gradual volume ramp, per-alarm ringtone (system `RingtoneManager` URIs, so the
  user's existing sounds work), vibration pattern, `AudioAttributes` with
  `USAGE_ALARM` so DND's alarm exemption applies.
- Snooze with a configurable interval and a snooze limit; dismiss; an optional
  dismiss challenge (maths / hold) that must never be able to strand the user.
- The ring activity shows over the lockscreen (`setShowWhenLocked`,
  `setTurnScreenOn`) and holds a wake lock for the ring duration only.
- A ringing alarm survives process death and reboot mid-ring.

### Diagnosability (the self-check screen)

A "**Why might my alarm not ring?**" screen that reports actual device state, not
generic advice: exact-alarm permission, notification permission, full-screen-intent
permission, battery-optimisation exemption, **whether DND currently blocks alarms**
(read via `NotificationManager.getCurrentInterruptionFilter()`; the self-check never
changes DND itself, it only reports what the user already has. The one place Clock
touches DND is the opt-in bedtime mode, which needs the user to grant
`ACCESS_NOTIFICATION_POLICY` by hand and always lets alarms through; see
`ARCHITECTURE.md` §18), whether the OEM has the app under an aggressive app-killer,
and the next scheduled fire time as the system sees it (`getNextAlarmClock()`),
compared against the next fire BetterClock itself computed. Where possible each
row deep-links to the exact settings page. This screen is a v1 feature, not a
support afterthought.

---

## 5. Data model

Room, schema exported and version-controlled, migrations tested from v1.

- **`alarms`**: id, hour, minute, label, enabled, repeat-day mask, ringtone URI,
  vibrate, snooze minutes, snooze limit, volume-ramp seconds, dismiss challenge,
  `skipNextOccurrence`, timestamps.
- **`timers`**: id, label, duration, state (idle/running/paused/expired), the
  elapsed-realtime anchor it resolves against, ringtone, sort order. Multiple
  concurrent timers are first-class.
- **`world_clocks`**: id, IANA zone ID, optional custom label, sort order.
- **`stopwatch_laps`**: id, index, split, cumulative. The stopwatch's running
  state lives in DataStore (a single record), its laps in Room so they survive
  process death.

Running timers and the stopwatch anchor on **`SystemClock.elapsedRealtime()`**,
never wall-clock: a user changing the time must not warp a running timer. Alarms
are the opposite: wall-clock by definition. This distinction is the single
easiest thing to get wrong in a clock app; it is tested both ways.

World clocks are IANA zone IDs, with display names and city labels resolved
through ICU (`android.icu`) so they localise with the app language. No bundled
city database to rot.

---

## 6. System interop — the `AlarmClock` contract

BetterClock handles, in full:

| Intent | Behaviour |
|---|---|
| `ACTION_SET_ALARM` | `EXTRA_HOUR`, `EXTRA_MINUTES`, `EXTRA_MESSAGE`, `EXTRA_DAYS`, `EXTRA_RINGTONE`, `EXTRA_VIBRATE`, `EXTRA_SKIP_UI`. Honours `SKIP_UI` only when the extras fully specify the alarm. |
| `ACTION_SET_TIMER` | `EXTRA_LENGTH`, `EXTRA_MESSAGE`, `EXTRA_SKIP_UI`. |
| `ACTION_SHOW_ALARMS` / `ACTION_SHOW_TIMERS` | Deep-link to the tab. |
| `ACTION_DISMISS_ALARM` / `ACTION_SNOOZE_ALARM` | Act on the firing or next alarm, with the documented search-mode extras. |

Plus `getNextAlarmClock()` participation via `setAlarmClock`, so the system
status bar and lockscreen show the app's next alarm like any stock clock.

**Every extra is untrusted input from another app.** Hours, minutes, day sets,
lengths and URIs are validated and clamped at the intent boundary before they
reach a repository, and a malformed intent opens the editor pre-filled rather
than writing anything. `SKIP_UI` never means "skip validation".

---

## 7. Backup format

`betterclock-backup-v1.json`, written to a user-chosen folder via SAF
(`DocumentFile`). Top-level
`{ "format": "betterclock-backup", "version": 1, "exportedAt": …, "alarms": […],
"timers": […], "worldClocks": […], "settings": {…} }`. The schema is **documented
in the repo** ([`BACKUP.md`](BACKUP.md)), versioned, and import is tolerant of
unknown fields (ignored, at any level) and strict about known ones (a malformed
known field rejects the whole file, so nothing is imported half-way). Ringtone
URIs are exported as-is with a documented fallback when the target device can't
resolve them.

Import is **whole-state replacement**, not a merge: the user is shown exactly
that before confirming. Alarm and timer records carry only configuration. Ring
state (`alarm_states`, a timer's running anchors) is never exported and never
touched by an import; an imported timer always lands `IDLE`. Record field names
mirror the Room column vocabulary (§5), so the schema, the exported Room schema
and the backup all read the same words.

---

## 8. Identity

Seed **`#6B7A5C`**, a muted sage/olive.

Theming uses `FloretExpressiveTheme` from `floret-kit`'s `identity` module, with
dynamic colour on by default, the seed-derived scheme as the fallback, and
hand-tuned light/dark `ColorScheme`s in `ui/theme/Color.kt`.

Design principles (non-negotiable):
- **Expressive ≠ big or bold.** Refinement comes from shape, colour, space and
  motion, never from enlarging text or upping weight.
- Content lives **on surfaces**, not as bare text on the background.
- `MaterialShapes` / `androidx.graphics.shapes` morphs are for the genuinely
  clock-specific surfaces (the analog face, the ring screen, timer progress),
  not sprinkled everywhere.

A clock app is mostly one enormous number. That readout is where the design
lives, and it is the thing to get right before anything else.

---

## 9. Navigation

Four tabs (Alarm, Timer, Stopwatch, World clock) in an M3 navigation bar, with
a **live pill** floating above it whenever a timer or the stopwatch is running:
current value plus pause and stop, reachable from any tab.

This is the one deliberate departure from the stock model, and it exists because
the stock clock's worst flaw is that a running timer is invisible unless you are
standing on its tab.

Adaptive: navigation rail on wide layouts, per M3 adaptive guidance.

### Home-screen widgets (M10)

Jetpack Glance app widgets, each a read-only mirror of state that already exists
(no widget owns data): **next alarm** (day, time, label), **timer** (the live
pill's subject timer, same selection logic, with pause/resume/reset), and
**clock** (local time, growing to world clocks at larger sizes). Tapping a widget
opens the matching tab through the same `MainActivity` intents the `AlarmClock`
contract (§6) already uses. A widget is just another caller of that door, not a
second entry point. Refresh is event-driven (`updatePeriodMillis = 0`): widgets
update when the state they mirror changes, not on a timer.

---

## 10. Repository & pipeline

**GitHub is canonical**: git, issues, PRs, tags and releases live at
[`https://github.com/COLDESTBOW30654/BetterClock`](https://github.com/COLDESTBOW30654/BetterClock).

Automation and community templates:

- `.github/workflows/release.yml`: build & release workflow.
  - Pushing a bumped stable `versionName` (`X.Y.Z`) to `main` checks whether the
    tag already exists, runs unit tests, pins `versionCode`, builds the release
    APK, generates a SHA-256 checksum and release notes
    (`scripts/release_notes.sh`), and creates the `vX.Y.Z` tag and GitHub Release
    (attaching `BetterClock-v<version>.apk`, `.sha256`, and R8 `mapping.txt`)
    when signing secrets are configured. Without signing secrets, it uploads an
    unsigned APK as a workflow artifact.
  - Pushing a beta `versionName` (`X.Y.Z-beta.N`) to `release/**` builds and
    publishes a GitHub pre-release.
  - `workflow_dispatch` runs a manual build with an optional `publish_release`
    input to publish if the tag does not yet exist.
- `.github/ISSUE_TEMPLATE/` and `.github/PULL_REQUEST_TEMPLATE.md`: issue and PR
  templates.
- `fastlane/metadata/android/`: store listing metadata tree (validated by
  `scripts/check_store_listing.py`).

Reproducibility rules remain load-bearing: **no foojay toolchain resolver
anywhere** (not even in a comment), `vcsInfo { include = false }` on release,
`submodules: recursive` in checkout, and `scripts/check_reproducible_release.sh`
scanning both the root project and the `floret-kit` submodule Gradle scripts.

---

## 11. Upstream source and licence boundary

BetterClock's actual upstream repository is **[`makiolaj/clockula`](https://gitea.jeanlucmakiola.de/makiolaj/clockula/)** by Jean-Luc Makiola (**MIT** licence, copyright notice preserved in [`../../licenses/MIT.txt`](../../licenses/MIT.txt)), together with the `floret-kit` (MIT) and `floret-kit/floret-core` (Apache-2.0; `dav/` is MPL-2.0) submodules.

> Note: BetterClock is **not** forked from the archived, unmaintained Apache-2.0 project `PranshulGG/ClockMaster`. Modifications made in BetterClock and the combined derivative work as a whole are distributed under **GNU General Public License v3.0** ([`../../LICENSE`](../../LICENSE)), while unmodified upstream and third-party components retain their original licences.

- **Dependency compatibility**: any new third-party dependency must be GPL-3.0 compatible (Apache-2.0, MIT, BSD, MPL-2.0, etc.) and recorded in [`PROVENANCE.md`](PROVENANCE.md); full texts live under `licenses/` (including `MIT.txt` and `Apache-2.0.txt`).
- **Engineering posture**: changes to scheduling, Direct Boot or foreground-service lifecycles build on upstream `clockula`'s pure-domain boundaries and test seams, and must continue to pass `ArchitectureRulesTest` and `ManifestRulesTest`.
- **Historical context**: during initial planning, upstream `clockula` mentioned `ClockMaster` only as a read-only reference (no code, always-on foreground service, Pomodoro feature or UI dependencies were adopted), using Google Clock as the interaction reference. BetterClock continues independently from the `makiolaj/clockula` baseline.

---

## 12. Testing posture

JUnit 5 + Truth + Turbine. Non-negotiable unit coverage:

- Next-fire resolution across DST spring-forward and fall-back, every repeat-day
  configuration, `skipNextOccurrence`, and snooze interaction with the next
  occurrence.
- Elapsed-realtime vs wall-clock behaviour for timers and the stopwatch under a
  simulated user clock change.
- Intent-extra validation at the `AlarmClock` boundary, including hostile input.
- Backup round-trip: export → import → identical state, plus forward-compatible
  handling of unknown fields.
- Room migrations, from v1 onward.
