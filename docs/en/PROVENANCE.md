# Provenance

**Language**: [简体中文](../PROVENANCE.md) | English

Third-party and upstream material carried in the tree, and the licence it is under.
Modifications made in this fork and the derivative/combined work as a whole are
distributed under the GNU General Public License v3.0 (`../../LICENSE`), while
unmodified upstream and third-party components retain their original licences.
`PLAN.md` §11 explains why this file exists and when something may be added
to it.

| Path | What it is | Source | Licence |
|---|---|---|---|
| Upstream Clockula files (unmodified) | Original Clockula application code and docs | [`clockula`](https://gitea.jeanlucmakiola.de/makiolaj/clockula) by Jean-Luc Makiola | MIT, © 2026 Jean-Luc Makiola ([`../../licenses/MIT.txt`](../../licenses/MIT.txt)) |
| `floret-kit` (submodule) | Shared UI/support library | [`floret-kit`](https://codeberg.org/jlmakiola/floret-kit) by Jean-Luc Makiola | MIT, © 2026 Jean-Luc Makiola (`../../floret-kit/LICENSE`) |
| `floret-kit/floret-core` (nested submodule) | Shared core library (includes vendored `dav4jvm` 2.2.1 under `dav/`) | [`floret-core`](https://codeberg.org/jlmakiola/floret-core) | Apache-2.0 (`../../floret-kit/floret-core/LICENSE`, see `NOTICE`); `dav/` is MPL-2.0 (`../../floret-kit/floret-core/dav/LICENSE`) |
| `app/src/main/res/raw/timer_expire.ogg` | The "Timer expired" sound, offered in the ringtone picker | AOSP DeskClock, [`res/raw/timer_expire.ogg`](https://android.googlesource.com/platform/packages/apps/DeskClock/+/refs/heads/main/res/raw/timer_expire.ogg), unmodified | Apache-2.0, © The Android Open Source Project ([`../../licenses/Apache-2.0.txt`](../../licenses/Apache-2.0.txt)) |
| `top.yukonga.miuix.kmp:miuix-{ui,preference,icons}` (`0.9.4`) | Miuix (HyperOS-style) Compose UI components (Gradle dependency) | [`compose-miuix-ui/miuix`](https://github.com/compose-miuix-ui/miuix) | Apache-2.0 ([`../../licenses/Apache-2.0.txt`](../../licenses/Apache-2.0.txt)) |
| `io.github.kyant0:backdrop` (`2.0.1`) | Liquid Glass blur & refraction modifier library (Gradle dependency) | [`Kyant0/AndroidLiquidGlass`](https://github.com/Kyant0/AndroidLiquidGlass) | Apache-2.0 ([`../../licenses/Apache-2.0.txt`](../../licenses/Apache-2.0.txt)) |
| `io.github.kyant0:shapes` (`1.2.1`) | Continuous-curvature capsule shape library (already a runtime dependency of `backdrop`, declared explicitly for `Capsule()`) | [`Kyant0/Capsule`](https://github.com/Kyant0/Capsule) | Apache-2.0 ([`../../licenses/Apache-2.0.txt`](../../licenses/Apache-2.0.txt)) |
| `app/src/main/assets/holidays/*.json` | Bundled 2025–2027 Chinese statutory holiday and makeup-workday schedules | [`NateScarlet/holiday-cn`](https://github.com/NateScarlet/holiday-cn) (compiled from State Council notices) | MIT |
| `ChineseLunarCalendar.kt` | Pure Kotlin offline lunar calendar (with leap months) and 24 solar terms calculator | Original implementation (GB/T 33661-2017 and Meeus astronomical equations, zero dependencies) | GPL-3.0-or-later ([`../../LICENSE`](../../LICENSE)) |

## Notes

- **`timer_expire.ogg`.** The default timer sound in Google Clock and in AOSP
  DeskClock's forks, such as [BlackyHawky/Clock](https://github.com/BlackyHawky/Clock).
  It is bundled with the app, not a system ringtone, so `RingtoneManager` never
  lists it. Users asked for it in issue #14. The copy here is byte-identical to
  AOSP's (SHA-256 `a82f24b8…a95a2a`).
