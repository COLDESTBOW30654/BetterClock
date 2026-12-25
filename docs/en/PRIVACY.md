---
title: Privacy Policy — Clock
description: What Clock (BetterClock) does with your data. Core features run offline with no personal data collection; network access is strictly limited to update checks and release notes.
updated: 2026-12-22
---

<!--
  THIS FILE IS THE ENGLISH PRIVACY POLICY FOR BETTERCLOCK (CLOCK).
  Keep it in sync with docs/PRIVACY.md (Simplified Chinese).
  This comment is HTML so that it does not render.
-->

**Language**: [简体中文](../PRIVACY.md) | English

**Last updated:** 22 December 2026  
Applies to the Android app **Clock** (repository `BetterClock`, package
`io.github.coldestbow30654.betterclock`), all versions and all distribution
channels.

## In short

Clock (BetterClock) collects no personal data, has no user accounts, and
contains no telemetry, analytics or ads. Your alarms, timers and world clocks
stay on your device, and all core features work fully offline. Network access
is strictly limited to user-initiated or explicitly enabled static holiday JSON
sync (default `NateScarlet/holiday-cn` or custom HTTPS URL) and update checks,
without sending personal data.

## 1. Developer & Contact

Author: 白鹿原嚒 (GitHub: `COLDESTBOW30654`)  
Issues: [GitHub Issues](https://github.com/COLDESTBOW30654/BetterClock/issues)  
Source repository: [https://github.com/COLDESTBOW30654/BetterClock](https://github.com/COLDESTBOW30654/BetterClock)

## 2. No data collection

Clock contains no analytics, tracking, advertising, crash-reporting SDK or
third-party service of any kind. It creates no user profile and generates no
identifier, and it shares or sells no data to anyone.

The app declares `android.permission.INTERNET` strictly for user-initiated or
explicitly enabled static holiday JSON sync (default `NateScarlet/holiday-cn`
or a custom HTTPS URL) and update checks, and declares the optional runtime
permission `android.permission.READ_CALENDAR` strictly to snapshot events from
system calendar(s) you explicitly select for Smart Workday / Rest Day alarms.
It never sends alarms, timers, cities, labels or device profiles to the
developer or any third party. You can check this yourself in the permission
list of any released APK, or in the
[source code](https://github.com/COLDESTBOW30654/BetterClock).

## 3. Data Clock keeps on your device

Everything below is processed locally on your device. None of it is
transmitted, and the developer never receives or stores any of it.

### Alarms, timers, stopwatch and world clocks

Clock keeps its own database in the app's private storage. It holds your alarms
(time, repeat days, label, sound and similar options), your timers and their
labels, the stopwatch and its laps, and the list of cities you added as world
clocks. No other app can read this database. Uninstalling Clock deletes it.

World clock times are calculated from the time zone data built into Android.
Adding a city does not look anything up online.

### Other apps setting alarms

Clock supports Android's standard alarm interface, so a voice assistant or
automation app can set, show or dismiss alarms and timers in Clock. Android
only lets apps that declare the `SET_ALARM` permission do this. Clock receives
what that app sends (for example a time and a label) and stores it like an
alarm you created yourself. It sends nothing back beyond the result of the
request.

### Alarm and timer sounds

You can choose one of the ringtones that come with your device, or pick your
own audio file through Android's system file picker. Clock can then read
exactly that file, so it can play it when the alarm rings. It has no access to
your other files.

You can also let a music app on your device play the alarm. Clock then sees
which installed apps share their music library through Android's standard media
interface, and nothing else about your installed apps. When you browse one,
Clock reads the folder and track names that app chooses to share and stores the
item you pick. When the alarm rings, Clock asks that app to play it. The music
app plays it with its own permissions and under its own privacy policy. If it
streams the music, the music app opens that connection, not Clock. Clock
never uploads your media selections.

### Notifications and the lock screen

Alarms, timers and the running stopwatch appear as local notifications, and a
ringing alarm can show a full-screen view over the lock screen. Android also
shows your next alarm in the status bar and on the lock screen. None of this
uses a push service.

### Home-screen widgets

The widgets show data from Clock's own database, such as your next alarm, a
running timer or the stopwatch. Each widget's style and settings are stored on
your device.

### Update checks and release notes (network scope)

When you manually check for updates or enable online update checking, Clock
requests GitHub Releases directly to retrieve the latest version number and
release notes. Only standard HTTP request metadata (such as your IP address and
User-Agent) is sent, processed by GitHub under its own privacy statement. Clock
never attaches alarms, timers, city lists, labels, accounts or device
identifiers.

### Backup files

Clock can export your alarms, timers, world clocks and settings to a
`betterclock-backup-v1.json` file in a folder you pick, and import such a file
again. The app reads and writes only the folder or file you select through
Android's system file picker. The file contains your alarm and timer labels, so
treat it like any other personal file when you move or share it.

### App settings

Your preferences (theme, language, snooze length, default sounds and similar)
are stored on your device and are removed when you uninstall the app.

## 4. Android backup

If Android Auto Backup is turned on for your device, Android may back up
Clock's database and settings to your own Google account, under Google's terms.
The developer has no access to that backup. You can turn Auto Backup off in
your device's system settings.

## 5. Crash reports: the only case where data can leave your device

If Clock crashes, it offers to report the problem. It never sends anything on
its own. The report is copied to your clipboard manually so you can open the
project's [GitHub Issues](https://github.com/COLDESTBOW30654/BetterClock/issues)
page to create an issue. You can read the full report, edit it, or discard it,
and nothing is submitted unless you paste and submit it yourself on GitHub.

The report contains:

- the app version,
- the Android version,
- the device manufacturer and model,
- your device language,
- the time of the crash,
- and the technical stack trace.

It contains no alarms, timers, labels or other personal data.

If you submit it, the report becomes a public issue on the project's issue
tracker on GitHub, which GitHub, Inc. operates. Their privacy statement applies
to that submission.

## 6. External links

The settings screen links to the source repository, the licence and the issue
tracker (GitHub Issues). The "Why might my alarm not ring?" check can also link
to dontkillmyapp.com, which explains battery restrictions for your phone's
manufacturer. Opening any of these links starts your browser and leaves the
app, and the privacy policy of that website applies from then on. Clock only
opens the address and sends no data of yours with it.

## 7. Permissions and why they exist

- `USE_EXACT_ALARM`, `SCHEDULE_EXACT_ALARM`: ring alarms and timers at the
  exact time.
- `RECEIVE_BOOT_COMPLETED`: schedule the next alarm again after the phone
  restarts.
- `USE_FULL_SCREEN_INTENT`: show the ringing alarm over the lock screen.
- `POST_NOTIFICATIONS`, `POST_PROMOTED_NOTIFICATIONS`: show alarm, timer and
  stopwatch notifications, including the live timer in the status bar.
- `FOREGROUND_SERVICE`, `FOREGROUND_SERVICE_SYSTEM_EXEMPTED`,
  `FOREGROUND_SERVICE_SPECIAL_USE`: keep a ringing alarm, a running timer or the
  stopwatch going while the app is in the background.
- `WAKE_LOCK`: keep the phone awake while an alarm or timer rings.
- `VIBRATE`: vibrate when an alarm or timer rings.
- `ACCESS_NOTIFICATION_POLICY`: only used if you turn on Bedtime and allow
  Clock Do Not Disturb access yourself. Clock then adds one Do Not Disturb mode
  of its own and turns it on and off on your schedule. It does not read your
  notifications.
- `SYSTEM_ALERT_WINDOW`: only used if you turn on "Ring screen over other apps"
  and grant it yourself. A ringing alarm or timer then opens its ring screen
  over the app you're using. Clock draws nothing else over other apps.
- `INTERNET`: used strictly for user-initiated or opted-in static holiday JSON
  sync (default `NateScarlet/holiday-cn` or custom HTTPS URL) and update checks,
  never for telemetry, ads or uploading personal data.
- `READ_CALENDAR` (optional runtime permission): used only when you choose to
  snapshot holiday and makeup-workday events from selected system calendars into
  local device-protected storage for offline Smart Workday / Rest Day alarms.
- `ACCESS_NETWORK_STATE`: added by the Android library that updates the
  home-screen widgets (WorkManager) to check whether a network connection exists.

## 8. Distribution channels

Clock is distributed through the project's repository and releases on
[GitHub](https://github.com/COLDESTBOW30654/BetterClock). When you download or
update the app, GitHub processes data such as your IP address under its own
privacy statement. The developer has no control over this, and it is separate
from what the app itself does.

## 9. Children

Clock is suitable for all ages. It collects no data from anyone, children
included.

## 10. Your rights

The developer processes no personal data of yours, so there is no stored data
to which the rights of access, rectification, erasure, restriction, data
portability or objection (Art. 15–21 GDPR) could apply. You can still contact
the developer via [GitHub Issues](https://github.com/COLDESTBOW30654/BetterClock/issues)
above with any question, and you have the right to lodge a complaint with a
supervisory authority.

## 11. Changes to this policy

If a change to the app affects how it handles data, this policy will be updated
and the date at the top changed. The history of this file is public in the
project's repository.
