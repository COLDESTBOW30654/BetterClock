# Provenance

Third-party material carried in the Clockula tree, and the licence it is under.
Everything not listed here is Clockula's own and MIT-licensed (`../LICENSE`).
`PLAN.md` §11 explains why this file exists and when something may be added
to it.

| Path | What it is | Source | Licence |
|---|---|---|---|
| `app/src/main/res/raw/timer_expire.ogg` | The "Timer expired" sound, offered in the ringtone picker | AOSP DeskClock, [`res/raw/timer_expire.ogg`](https://android.googlesource.com/platform/packages/apps/DeskClock/+/refs/heads/main/res/raw/timer_expire.ogg), unmodified | Apache-2.0, © The Android Open Source Project ([`../licenses/Apache-2.0.txt`](../licenses/Apache-2.0.txt)) |

## Notes

- **`timer_expire.ogg`.** The default timer sound in Google Clock and in AOSP
  DeskClock's forks, such as [BlackyHawky/Clock](https://github.com/BlackyHawky/Clock).
  It is bundled with the app, not a system ringtone, so `RingtoneManager` never
  lists it. Users asked for it in issue #14. The copy here is byte-identical to
  AOSP's (SHA-256 `a82f24b8…a95a2a`).
