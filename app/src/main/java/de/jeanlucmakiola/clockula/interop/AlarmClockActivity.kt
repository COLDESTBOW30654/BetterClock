package de.jeanlucmakiola.clockula.interop

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.lifecycle.lifecycleScope
import dagger.hilt.android.AndroidEntryPoint
import de.jeanlucmakiola.clockula.domain.interop.AlarmClockRequests
import de.jeanlucmakiola.clockula.domain.interop.IntentExtras
import de.jeanlucmakiola.clockula.domain.interop.InteropOutcome
import de.jeanlucmakiola.floret.di.ApplicationScope
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Deferred
import kotlinx.coroutines.async
import kotlinx.coroutines.launch
import javax.inject.Inject

/**
 * The one exported door for `android.provider.AlarmClock`: permission-guarded,
 * window-less, no content view and no Compose. It parses, hands the request to
 * [AlarmClockHandler] on the application scope, then finishes — launching
 * `MainActivity` only when the outcome asks for a window (M9 D3, D26).
 */
@AndroidEntryPoint
class AlarmClockActivity : ComponentActivity() {

    @Inject
    lateinit var handler: AlarmClockHandler

    // The **write** outlives this window: the handler runs on the application
    // scope, so swiping the task away mid-flight cannot lose the alarm the user
    // just asked for. Only the `startActivity` that follows depends on this
    // activity still being alive — which it is, because it is the foreground
    // activity and the work is milliseconds (D26).
    @Inject
    @ApplicationScope
    lateinit var applicationScope: CoroutineScope

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        // The activity finishes in flight and never recreates, but the guard is
        // free and makes "handled exactly once" a property of the code rather
        // than of a timing argument.
        if (savedInstanceState != null) {
            finish()
            return
        }

        val request = AlarmClockRequests.parse(
            action = intent?.action,
            dataUri = intent?.data?.toString(),
            extras = intent?.let(IntentExtrasReader::read) ?: IntentExtras.EMPTY,
        )
        val work: Deferred<InteropOutcome> = applicationScope.async { handler.handle(request) }

        lifecycleScope.launch {
            // A caller's broken intent must not take the app down mid-alarm, and
            // the write is already independent of this activity.
            val outcome = runCatching { work.await() }.getOrDefault(InteropOutcome.Done)
            InteropLaunch.intentFor(this@AlarmClockActivity, outcome)?.let(::startActivity)
            finish()
        }
    }
}
