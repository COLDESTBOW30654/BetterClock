# Changelog

**Language**: [简体中文](CHANGELOG.md) | English

All notable changes to Clock are documented here.

The format is based on [Keep a Changelog](https://keepachangelog.com/en/1.1.0/),
and this project adheres to [Semantic Versioning](https://semver.org/spec/v2.0.0.html).
Tag sections feed the release notes; see [`docs/en/RELEASING.md`](docs/en/RELEASING.md).

## [Unreleased]

### Added
- **Dual design system & native Miuix UI**: added default `Miuix` (HyperOS-inspired) theme alongside switchable `MD3` (Material 3 Expressive); adapted all main tabs, settings, editors, standalone activities, native wheel pickers and 21 HyperOS-stroke vector icons. `Miuix` dynamic colour defaults to off, stored independently from `MD3`.
- **Liquid glass optics (API 33+)**: opt-in `Kyant0/AndroidLiquidGlass` 3-layer refraction on the floating bottom tabs, live pill and FAB in `Miuix` mode; respects Reduce motion and prevents feedback self-sampling (disabled on ringing screens).
- **Smart holidays, lunar calendar & solar terms**: bundled 2025-2027 Chinese statutory holiday tables (`NateScarlet/holiday-cn`) with four-tier priority (manual override > optional HTTPS sync cache > optional `READ_CALENDAR` snapshot > built-in > Mon-Fri fallback); pure-Kotlin offline 1900-2100 solar/lunar converter (with leap months and festivals) and 24 solar terms.
- **Scratch 3.0 visual rule block editor**: hat, C, E, hexagonal boolean, pill reporter and stack notch shapes with 9 saturated palettes; three-mode lossless workbench (blocks, 2D zoom/pan canvas with magnetic snap/trash/auto-arrange/fit, and expression tree); raised limits to depth `8`, `120` nodes and `16` variables; added consecutive workday/rest-day streaks, week/month workday ordinals, workday + weekday, `XOR`/`AtLeastN`/`IfThenElse`, date offset, week parity, quarter, leap year, day-of-year range, month days from end, yearly date, lunar special days, solar term offsets and nested math expressions.
- **Global alarm rules & sandbox**: added hat block `When evaluating an alarm` workbench (time/label/kind/ID filters, 14 actions, `-180..+180` minute monotonic shifts across midnight, fire-time-only disable action, `FORCE_OVERRIDE` / `IF_UNSET` priorities, per-alarm opt-out and row badges), 9 single-alarm and 3 global presets, read-only sandbox tester, and `betterclock-rule` JSON import/export.
- **Predictive back & offline legal docs**: enabled `enableOnBackInvokedCallback` with edge-aware damped scale/corner transitions (bottom bar stays fixed); bundled license, privacy policy and changelog locally.
- **Database & backup upgrades**: migrated Room to v6 (v4 -> v5 -> v6 in device-protected storage) and backup format to v4 (`betterclock-backup-v1.json`, backward compatible with v1-v3).
- **Rebrand, localization & GitHub migration**: migrated workflows to GitHub Actions under GPLv3 (preserving required third-party notices), unified display name to Clock / 时钟, added `values-zh/` mirror, `zh-CN` store listing and bilingual docs.

### Fixed
- Fixed liquid glass bottom tabs ignoring taps (drag-only) by removing the transparent clickable layer inside `tabsBackdrop`.
- Fixed `RepeatRuleCodec` and `GlobalAlarmProgramCodec` omitting default fields (`"v":2` and `"format":"betterclock-rule"`), enabling lossless rule export/import round-trips.
- Fixed `DialogProperties` `NoSuchMethodError` crash by aligning `material3` to `1.5.0-alpha29` to match `floret-kit`.

### Removed
- Removed screen saver UI, service and preference entry (legacy backup keys are ignored on import).
- Removed Forgejo / Gitea / Renovate / F-Droid configs and legacy upstream brand switching.

## [1.0.0] - 2026-12-12

The first release of Clock: alarms, timers, a stopwatch and a world clock.

### Added
- **Alarms.** Alarms are scheduled as real alarm clocks, exempt from
  battery saving and shown on the lock screen and in the status bar. They
  survive a reboot, a process kill and a change of the device's clock, and
  daylight-saving nights neither skip nor double one. If the full-screen or
  notification permission is denied, an alarm still rings, and when no sound
  can play it vibrates.
- Alarms ring after a reboot even before the phone has been unlocked once.
  Clock keeps its data in device-protected storage, which a clock that
  rings before the first unlock needs. Data from a beta moves there by itself
  on first launch.
- An alarm list that shows when each alarm will ring and marks the next one.
  Changes apply as you make them, with no Save button.
- Changing a switched-off alarm's time switches it back on, as picking a date
  does.
- Setting an alarm, switching it on or changing its time or repeat days says
  how long until it rings, such as "Alarm set for 7 hours and 12 minutes from
  now", so an AM/PM or wrong-day slip shows at once.
- Swipe an alarm away to delete it, or use its Delete action with a screen
  reader. Deleting an alarm, or a timer from its card, doesn't ask first:
  Undo brings it back with all its settings, and a snoozed alarm comes back
  snoozed.
- Repeat days that start on your locale's first day of the week, or on any
  day you pick under "Week starts on" in Settings › Clock, and a "skip next
  alarm" switch so you can sleep in once without turning the alarm off.
- An "Upcoming alarm" notification two hours before an alarm rings, with a
  Dismiss button, so you can turn off today's alarm when you're already awake.
  A repeating alarm skips just that once; a one-time alarm is switched off.
  The same Dismiss shows on the alarm in the list. The notification is silent,
  and turning it off in the system settings doesn't affect the alarm.
- Schedule a one-off alarm for a date, such as a flight next Thursday, and
  pause a repeating alarm for a range of days, such as a holiday. The list
  shows "Scheduled for Wed, Oct 28" or "Paused Oct 26 – 28", and a pause ends
  on its own.
- Per-alarm sound, vibration, gradual volume, snooze length and limit, and a
  dismiss challenge (a quick sum or a two-second hold). Each one can follow the
  app default, so changing a default later still reaches it.
- Your own sounds: the device's alarm tones, the "Timer expired" sound from
  Android's own Clock, a file you pick, Silent (which still vibrates), or
  music from an app that shares its library, such as VLC or AntennaPod. If
  the music can't play, or might not be heard, the alarm rings with the
  default sound instead.
- A ring screen over the lock screen with snooze and dismiss. The dismiss
  challenge always gives you a way out, works with a screen reader, and Back
  can't silence an alarm. It also opens when the alarm or a timer goes off
  while you're using Clock, and with "Ring screen over other apps" turned
  on it opens over any app instead of a notification.
- The ring screens have large stacked buttons that are easy to hit half
  awake: Dismiss over Snooze for an alarm, Stop over +1 min for a timer. A
  finished timer counts up how long ago it ended, such as "+0:42".
- Choose what the volume buttons do while an alarm rings: change the volume,
  snooze, dismiss or nothing. Dismiss still respects the dismiss
  challenge by snoozing instead, and a snooze press with no snoozes left
  changes the volume rather than ending the alarm. It works while the ring
  screen is showing.
- **Timers.** Run several at once, each with its own label, length and sound,
  set from a keypad with saved presets. Pause, resume, reset and +1 min work
  from the timer, from the live pill and from the notification. A finished
  timer turns the screen on and opens over the lock screen with Stop and
  +1 min. Timers keep counting through a reboot and aren't affected by changes
  to the clock.
- Each timer's controls stay where they are whatever the timer is doing: a
  small Stop on the left, Start, Pause, Resume or Restart beside it, and
  −1 min and +1 min together on the right. Stop has an Undo, so a stray tap
  doesn't cost a countdown. The notification offers Pause or Resume and
  +1 min, and Stop once the timer is paused.
- Type a timer's hours, minutes and seconds on your keyboard, like an alarm's
  time: choose "Text fields" under Settings › Timers › Set timers with. The +
  button then opens them, and an empty Timers tab shows a short message where
  the keypad would be. The keypad is the default, and the setting is included
  in backups.
- Timers have their own vibration switch and optional gradual volume, set
  separately from the alarms'. A kitchen timer can just beep while alarms
  still vibrate, and a silent timer still vibrates. Timer vibration starts out
  matching the alarm setting.
- **Stopwatch** with laps, the fastest and slowest marked, and Lap and Pause
  in the notification. It keeps counting while the app is closed.
- **World clock.** An analog face for your own time, plus cities from the
  device's time-zone database, searchable in your language. Each city shows
  the offset from your time and whether it's a different day there. Reorder
  them by dragging or with a screen reader, and set a home time zone or follow
  the device. "Display time with seconds" in Settings › Clock adds seconds to
  every time on the tab and a second hand to the face, and "Compact home
  clock" swaps the face for a row like the other cities'.
- An automatic local clock while travelling. When you've set a home time zone
  and your device is somewhere the time differs, the World clock tab adds a
  "Local time" row under the home face. It goes away again once you're back
  on home time, and stays hidden if one of your cities already shows that
  time. It's Google Clock's "automatic home clock" turned round: Clock's
  face already shows home, so the clock that goes missing on a trip is the
  local one. Turn it off in Settings › Clock.
- A live pill that shows whatever is counting from every tab.
- Swipe between tabs on phones. Tablets and foldables get a side rail.
- Other apps can set, show, snooze and dismiss alarms and timers through
  Android's standard alarm intents, so assistants and automation apps work
  with Clock. A voice-set alarm cleans up after itself once dismissed.
- Settings: theme, dynamic colour, language, and the defaults every new alarm
  and timer inherits.
- A Black theme next to Light and Dark: dark with pure black backgrounds,
  navigation bar included, for AMOLED screens.
- The launcher shows the app as "Clock", with a
  choice of a plain (default) or flower icon.
- Three more Appearance settings for layout and motion: a
  Compact density with shorter rows, top-bar buttons drawn as expressive
  shapes, and Reduce motion, which makes screens fade instead of slide and
  keeps the ring screen's pulse and the world clock's dial still. All three
  travel in a backup.
- Choose how long a ringing alarm or a finished timer keeps going before it
  stops on its own: 1, 5, 10, 15, 20 or 25 minutes, or Never, separately for
  alarms and timers. Ten minutes stays the default, and Never still stops
  after an hour so a phone left at home can't ring its battery flat.
- Back up alarms, timers, world clocks and settings to a JSON file, and restore
  them on this device or another one.
- "Why might my alarm not ring?", a self-check that reads your device's real
  state: permissions, battery optimisation, Do Not Disturb, alarm volume, and
  whether the system has Clock's next alarm. It links straight to the
  setting that fixes each problem.
- **Bedtime**, under Settings: Clock can turn on a Do Not Disturb mode of
  its own at bedtime and off at your wake-up time, on the nights you choose,
  with an optional reminder before it starts. On Android 15 and later it is a
  real mode in Settings › Modes and can also turn the screen grayscale, dim the
  wallpaper, switch to the dark theme and hide the always-on display. It needs
  Do Not Disturb access, which the screen helps you grant, and it always lets
  alarms through. It is separate from Digital Wellbeing's own Bedtime mode,
  which apps can't turn on.
- Home-screen widgets: next alarm, timer (with controls), a quick timer, and
  analog and digital clocks that show your world clocks at larger sizes. Each
  widget can follow the system theme or stay light or dark, and choose what a
  tap opens.
- **Screen saver.** A full-screen digital or analog clock with the date and
  your next alarm, for a phone on a charger or a dock. Night mode turns it
  very dim for a dark bedroom, and the clock moves a little every minute so
  nothing burns into the screen. Pick it in Android's screen saver settings,
  or open it any time from the menu on each tab. Its settings are in Settings
  › Clock and are included in backups.
- Quick Settings tiles: "Next alarm" shows the day and time of your next alarm
  and opens the Alarms tab, and "Quick timer" starts a timer with one tap,
  shows when it ends, and resets it on a second tap. Long-press the quick
  timer tile to choose its length.
