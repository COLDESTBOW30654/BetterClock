package de.jeanlucmakiola.clockula.alarm.receiver

import android.content.Context
import android.content.Intent
import dagger.hilt.android.AndroidEntryPoint
import de.jeanlucmakiola.clockula.alarm.AlarmEngine
import de.jeanlucmakiola.floret.di.ApplicationScope
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.launch
import javax.inject.Inject

/**
 * Everything that invalidates a registration: a reboot clears AlarmManager, an
 * app update clears it too, and a clock or zone change moves what "07:00" means.
 * All four are answered the same way — re-resolve from now.
 *
 * `LOCKED_BOOT_COMPLETED` is deliberately not handled: the database and
 * DataStore live in credential-encrypted storage, unreadable before first unlock.
 */
@AndroidEntryPoint
class SystemEventReceiver : HiltBroadcastReceiver() {

    @Inject
    lateinit var engine: AlarmEngine

    @Inject
    @ApplicationScope
    lateinit var scope: CoroutineScope

    override fun onReceive(context: Context, intent: Intent) {
        super.onReceive(context, intent)

        val action = intent.action ?: return
        val pendingResult = goAsync()
        scope.launch {
            try {
                when (action) {
                    Intent.ACTION_BOOT_COMPLETED -> engine.onBootCompleted()

                    Intent.ACTION_MY_PACKAGE_REPLACED -> engine.onPackageReplaced()

                    Intent.ACTION_TIME_CHANGED,
                    Intent.ACTION_TIMEZONE_CHANGED,
                    -> engine.onSystemTimeOrZoneChanged()
                }
            } finally {
                pendingResult.finish()
            }
        }
    }
}
