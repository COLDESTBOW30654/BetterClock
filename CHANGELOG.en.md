# Changelog

**Language**: [简体中文](CHANGELOG.md) | English

All notable changes to Clock (BetterClock) are documented here.

The format is based on [Keep a Changelog](https://keepachangelog.com/en/1.1.0/),
and this project adheres to [Semantic Versioning](https://semver.org/spec/v2.0.0.html).
Tag sections feed the release notes; see [`docs/en/RELEASING.md`](docs/en/RELEASING.md).

## [Unreleased]

## [1.0.0] - 2026-12-26

The first stable release of Clock (BetterClock): an Android clock app with dual Miuix (default) and Material 3 Expressive design systems, alarms, timers, stopwatch, world clock and a Scratch 3.0 visual rule engine.

### Added
- **Alarms & reliability**: scheduled as real alarm clocks (Doze exempt, Direct Boot aware so alarms ring before first unlock after reboot, DST- and time-zone-safe); supports one-shot dates, pause ranges, skip next, upcoming-alarm notices, per-alarm overrides (ringtone, vibration, volume ramp, snooze length/limit, math or hold dismiss challenge), volume-button actions, custom audio/media-library tones and auto-silence; built-in self-check screen; swipe-to-delete with Undo; auto-enable when editing time or picking a date.
- **Smart holidays, Chinese lunar calendar & 24 solar terms**: bundled offline 2025-2027 statutory holiday and makeup workday tables (`NateScarlet/holiday-cn`) with four-tier priority (manual override > optional HTTPS sync cache > optional `READ_CALENDAR` snapshot > built-in table > Mon-Fri fallback); pure-Kotlin offline 1900-2100 solar/lunar converter (with leap months and festivals) and 24 solar terms; quick rest/work overrides from the alarm preview.
- **Scratch 3.0 visual rule block editor**: authentic hat, C, E, hexagonal boolean, pill reporter and stack notch shapes across 9 saturated light/dark palettes; lossless 3-mode workbench (blocks, free 2D 0.5x-1.8x zoom/pan canvas with magnetic snap/trash/auto-arrange/fit, and read-only expression tree); raised limits (depth `8`, `120` nodes, `16` variables); consecutive workday/rest-day streaks (first/last/Nth/reverse-Nth/length), week/month workday ordinals, workday + weekday, `XOR`/`AtLeastN`/`IfThenElse`, relative date offsets, odd/even ISO weeks, quarters, leap years, day-of-year ranges, days from month end, yearly dates, lunar special days, solar term offsets and nested math/metric expressions.
- **Global alarm rules & sandbox**: hat block `When evaluating an alarm` workbench with time/label/kind/ID filters, 14 actions (skip, mute only, `-180..+180` minute monotonic shifts across midnight, fire-time-only disable action, overrides and stop matching), `FORCE_OVERRIDE` / `IF_UNSET` priorities, per-alarm opt-out and row badges, 9 single-alarm and 3 global presets, read-only sandbox tester and `betterclock-rule` JSON import/export.
- **Dual design system & native Miuix UI**: default `Miuix` (HyperOS-inspired collapsible top bar, rounded cards, native wheel pickers and 21 custom HyperOS-stroke vector icons; dynamic colour off by default) alongside switchable `MD3` (Material 3 Expressive with independent dynamic colour, compact density, expressive button shapes and reduce motion).
- **Liquid glass optics (API 33+)**: opt-in `Kyant0/AndroidLiquidGlass` 3-layer refraction on the floating bottom tabs (tap and continuous drag), live pill and FAB in `Miuix` mode; respects Reduce motion and stays disabled on ringing screens for legibility.
- **Timers, stopwatch, world clock & bedtime**: 5-tab adaptive shell and live pill; multiple timers (keypad or text fields, presets, independent vibration and volume ramp, notification controls); stopwatch with laps (fastest/slowest marked, zero wake locks); IANA world clocks (Han substring search, automatic travel local time, seconds toggle, compact home clock); optional Do Not Disturb bedtime mode; six home-screen widgets and two Quick Settings tiles.
- **Interop, predictive back & offline compliance**: full `AlarmClock` intent contract (`betterclock://` deep links); enabled `enableOnBackInvokedCallback` with edge-aware scale/corner predictive back transitions (bottom bar stays fixed); offline in-app license, privacy policy and changelog pages; Simplified Chinese default with `values-zh/` mirror, English resources and `zh-CN` store metadata.
- **Storage & backup**: device-protected Room v6 database (lossless migrations v1 -> v6) and backup format v4 (`betterclock-backup-v1.json`, backward compatible with v1-v3, including templates, manual holiday overrides and the global alarm program).
- **Licensing & CI**: migrated to GitHub Actions under GNU GPL v3.0 (preserving required upstream `makiolaj/clockula` MIT and third-party notices).

### Fixed
- Fixed liquid glass bottom tabs ignoring taps (drag-only) by removing the transparent clickable layer inside `tabsBackdrop`.
- Fixed `RepeatRuleCodec` and `GlobalAlarmProgramCodec` omitting default fields (`"v":2` and `"format":"betterclock-rule"`) by enabling `encodeDefaults = true`.
- Fixed `DialogProperties` `NoSuchMethodError` crash by aligning `material3` to `1.5.0-alpha29` to match `floret-kit`.

### Removed
- Removed screen saver UI, service and preference entry (legacy backup fields are safely ignored on import).
- Removed Forgejo / Gitea / Renovate / F-Droid configs and legacy upstream brand switching.
