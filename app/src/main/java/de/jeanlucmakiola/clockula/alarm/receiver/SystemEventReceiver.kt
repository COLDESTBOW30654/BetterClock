package de.jeanlucmakiola.clockula.alarm.receiver

import android.content.Context
import android.content.Intent
import androidx.glance.appwidget.updateAll
import dagger.hilt.android.AndroidEntryPoint
import de.jeanlucmakiola.clockula.alarm.AlarmEngine
import de.jeanlucmakiola.clockula.bedtime.BedtimeEngine
import de.jeanlucmakiola.clockula.data.storage.DeviceStorage
import de.jeanlucmakiola.clockula.stopwatch.StopwatchEngine
import de.jeanlucmakiola.clockula.tile.requestAllTileUpdates
import de.jeanlucmakiola.clockula.timer.TimerEngine
import de.jeanlucmakiola.clockula.widget.AnalogClockWidget
import de.jeanlucmakiola.clockula.widget.MidnightRefresh
import de.jeanlucmakiola.clockula.widget.NextAlarmWidget
import de.jeanlucmakiola.floret.di.ApplicationScope
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.launch
import javax.inject.Inject

/**
 * Everything that invalidates a registration: a reboot clears AlarmManager, an
 * app update clears it too, and a clock or zone change moves what "07:00" means.
 * All four are answered the same way — re-resolve from now. So is the user
 * granting "Alarms & reminders" again, which turns an inexact registration
 * back into an exact one.
 *
 * Both engines are told, in that order, and the bedtime schedule after them. For the timers a clock change
 * reschedules nothing (their slot is elapsed-realtime anchored); it re-anchors
 * the wall-clock fallback, which is what the notification's chronometer counts
 * to and what a reboot would fall back on.
 *
 * Direct-boot aware (#37): storage is device-protected, so
 * `LOCKED_BOOT_COMPLETED` re-registers the alarms before the first unlock.
 * While still locked only the alarm engine is told anything — the timer and
 * stopwatch services, bedtime and the widgets are not direct-boot aware and
 * catch up at `BOOT_COMPLETED`, which follows the unlock.
 */
@AndroidEntryPoint
class SystemEventReceiver : HiltBroadcastReceiver() {

    @Inject
    lateinit var engine: AlarmEngine

    @Inject
    lateinit var timerEngine: TimerEngine

    @Inject
    lateinit var stopwatchEngine: StopwatchEngine

    @Inject
    lateinit var bedtimeEngine: BedtimeEngine

    @Inject
    @ApplicationScope
    lateinit var scope: CoroutineScope

    override fun onReceive(context: Context, intent: Intent) {
        super.onReceive(context, intent)

        val action = intent.action ?: return
        val locked = !DeviceStorage.isUserUnlocked(context)
        // Only an install whose storage could not move yet — first run since
        // the update, before the first unlock — has nothing to read; its
        // alarms wait for the unlock, as they did before #37.
        if (!DeviceStorage.prepare(context)) return
        val pendingResult = goAsync()
        scope.launch {
            try {
                if (locked) {
                    onLocked(action)
                    return@launch
                }
                when (action) {
                    // Also arrives once the user is unlocked (no secure lock
                    // screen, or late); BOOT_COMPLETED does the rest.
                    Intent.ACTION_LOCKED_BOOT_COMPLETED -> engine.onBootCompleted()

                    Intent.ACTION_BOOT_COMPLETED -> {
                        engine.onBootCompleted()
                        timerEngine.onBootCompleted()
                        stopwatchEngine.onBootCompleted()
                        // A clock or zone change before the first unlock told
                        // only the alarm engine (see [onLocked]); the rest of
                        // its pass is caught up here. Idempotent: with no
                        // change it writes nothing and redraws what boot would.
                        clockChangedBeyondAlarms(context)
                    }

                    Intent.ACTION_MY_PACKAGE_REPLACED -> {
                        engine.onPackageReplaced()
                        // An app update clears AlarmManager for the timers too.
                        timerEngine.resync()
                        // And it took the stopwatch's service with it.
                        stopwatchEngine.resync()
                    }

                    ACTION_EXACT_ALARM_PERMISSION_CHANGED -> {
                        engine.reschedule()
                        timerEngine.resync()
                    }

                    Intent.ACTION_TIME_CHANGED,
                    Intent.ACTION_TIMEZONE_CHANGED,
                    -> {
                        engine.onSystemTimeOrZoneChanged()
                        clockChangedBeyondAlarms(context)
                    }
                }
            } finally {
                // Last, and on its own: every one of these events can move or
                // clear the bedtime slot too, but nothing bedtime does may
                // delay or break the alarm and timer passes above, and a
                // failure up there must not cost bedtime its pass either.
                if (!locked) runCatching { bedtimeEngine.resync() }
                pendingResult.finish()
            }
        }
    }

    /** Everything a clock or zone change asks of all but the alarm engine. */
    private suspend fun clockChangedBeyondAlarms(context: Context) {
        // **Not** to reschedule anything: the expiry slot is on the
        // elapsed-realtime base, so a clock change cannot move it. What does
        // move is `endsAtWallClock` — the notification's chronometer base and
        // the reboot fallback, and the one wall-clock value in the timer path
        // — so it is re-anchored from the monotonic one before the resync
        // (M6 D4, D19).
        timerEngine.onSystemTimeOrZoneChanged()
        // The stopwatch writes nothing at all here: its reading is monotonic,
        // so it cannot move. The call exists so the notification re-posts with
        // a freshly derived chronometer base (M7 D4, D17).
        stopwatchEngine.onSystemTimeChanged()
        // The analog faces' date is drawn for the old day or zone, and the
        // midnight redraw armed for the old one.
        AnalogClockWidget().updateAll(context)
        NextAlarmWidget().updateAll(context)
        MidnightRefresh.schedule(context)
        // Both tiles show a wall-clock time in the zone they were drawn in,
        // and the instant behind it need not have changed, so no write may
        // reach `WidgetSync`.
        requestAllTileUpdates(context)
    }

    /**
     * Before first unlock: the alarms only. The timers', stopwatch's, widgets'
     * and tiles' part of a clock change waits for `BOOT_COMPLETED`, which
     * replays it after the unlock.
     */
    private suspend fun onLocked(action: String) {
        when (action) {
            Intent.ACTION_LOCKED_BOOT_COMPLETED,
            Intent.ACTION_BOOT_COMPLETED,
            -> engine.onBootCompleted()

            Intent.ACTION_TIME_CHANGED,
            Intent.ACTION_TIMEZONE_CHANGED,
            -> engine.onSystemTimeOrZoneChanged()

            ACTION_EXACT_ALARM_PERMISSION_CHANGED -> engine.reschedule()
        }
    }

    private companion object {
        /** `AlarmManager.ACTION_SCHEDULE_EXACT_ALARM_PERMISSION_STATE_CHANGED`, API 31+. */
        const val ACTION_EXACT_ALARM_PERMISSION_CHANGED =
            "android.app.action.SCHEDULE_EXACT_ALARM_PERMISSION_STATE_CHANGED"
    }
}
