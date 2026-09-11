package de.jeanlucmakiola.clockula.ui.ring

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.lifecycle.lifecycleScope
import dagger.hilt.android.AndroidEntryPoint
import de.jeanlucmakiola.clockula.R
import de.jeanlucmakiola.clockula.alarm.AlarmEngine
import de.jeanlucmakiola.clockula.alarm.RingCoordinator
import de.jeanlucmakiola.clockula.domain.alarm.RingSession
import de.jeanlucmakiola.clockula.ui.theme.ClockulaTheme
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.launch
import javax.inject.Inject

/**
 * The ring screen's **plumbing only** — the window flags that cannot wait, and
 * finishing when the ring ends. M4 owns what it looks like; what is here is a
 * deliberately plain placeholder so the milestone ships a working path from a
 * fired alarm to a dismissed one without pre-empting M4's design.
 */
@AndroidEntryPoint
class AlarmRingActivity : ComponentActivity() {

    @Inject
    lateinit var engine: AlarmEngine

    @Inject
    lateinit var ring: RingCoordinator

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        showOverLockScreen()

        lifecycleScope.launch {
            val session = engine.ringSession()
            // Nothing ringing: dismissed from the notification while the screen
            // was coming up, or a stale showIntent from the status bar.
            if (session == null) {
                finish()
                return@launch
            }
            setContent {
                ClockulaTheme { RingPlaceholder(session, ::snooze, ::dismiss) }
            }
            // The ring ending is what closes this screen, whoever ended it. The
            // coordinator is seeded null in a fresh process, so storage — not
            // memory — is what settles whether the ring is really over.
            ring.ringing.collectLatest { alarmId ->
                if (alarmId == null && engine.ringSession() == null) finish()
            }
        }
    }

    private fun snooze() {
        lifecycleScope.launch {
            engine.snooze(sessionAlarmId())
            finish()
        }
    }

    private fun dismiss() {
        lifecycleScope.launch {
            engine.dismiss(sessionAlarmId())
            finish()
        }
    }

    private suspend fun sessionAlarmId(): Long = engine.ringSession()?.alarm?.id ?: 0L

    /**
     * Shown over the lock screen with the display turned on: an alarm the user
     * has to unlock to silence is not an alarm. `minSdk` is 29, so the
     * pre-API-27 window flags are not needed.
     */
    private fun showOverLockScreen() {
        setShowWhenLocked(true)
        setTurnScreenOn(true)
    }
}

/** Stands in for M4's ring screen. No challenge, no motion, no ViewModel — by design. */
@Composable
private fun RingPlaceholder(
    session: RingSession,
    onSnooze: () -> Unit,
    onDismiss: () -> Unit,
) {
    Surface(Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.surface) {
        Column(
            modifier = Modifier.fillMaxSize().padding(24.dp),
            verticalArrangement = Arrangement.Center,
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Text(
                text = "%02d:%02d".format(session.alarm.time.hour, session.alarm.time.minute),
                style = MaterialTheme.typography.displayLarge,
                color = MaterialTheme.colorScheme.primary,
            )
            Text(
                text = session.alarm.label.ifBlank { stringResource(R.string.alarm_notification_title) },
                style = MaterialTheme.typography.titleMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Row(
                modifier = Modifier.padding(top = 32.dp),
                horizontalArrangement = Arrangement.spacedBy(16.dp),
            ) {
                if (session.canSnooze) {
                    OutlinedButton(onClick = onSnooze) {
                        Text(stringResource(R.string.alarm_action_snooze))
                    }
                }
                Button(onClick = onDismiss) {
                    Text(stringResource(R.string.alarm_action_dismiss))
                }
            }
        }
    }
}
