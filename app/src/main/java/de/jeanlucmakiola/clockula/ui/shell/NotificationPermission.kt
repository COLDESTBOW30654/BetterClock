package de.jeanlucmakiola.clockula.ui.shell

import android.Manifest
import android.content.pm.PackageManager
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalContext
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import de.jeanlucmakiola.clockula.data.prefs.SettingsPrefs
import kotlinx.coroutines.launch

/** What the one-shot ask should do, given what is known. Pure, so it is testable. */
internal enum class NotificationAsk {
    /** The flag has not been read yet, or the ask has already happened. Do nothing. */
    NOTHING,

    /** Already granted: record the ask without putting a dialog in front of anyone. */
    MARK_ONLY,

    /** Put the request up. The flag is written from the *result*, never before it. */
    REQUEST,
}

/**
 * The decision behind [RequestNotificationPermissionOnce].
 *
 * The one rule that matters: when a request is due the answer is [REQUEST] and
 * *only* [REQUEST] — marking the preference is what the result callback does.
 * Writing the flag first would flip `asked`, cancel the effect that was about to
 * launch the dialog, and leave an install recorded as "asked" that was never
 * asked, with alarms silent and no second chance.
 */
internal fun notificationAskDecision(
    asked: Boolean,
    alreadyRequested: Boolean,
    granted: Boolean,
): NotificationAsk = when {
    asked || alreadyRequested -> NotificationAsk.NOTHING
    granted -> NotificationAsk.MARK_ONLY
    else -> NotificationAsk.REQUEST
}

/**
 * Asks for POST_NOTIFICATIONS once per install, on API 33+. No-op below.
 *
 * Gated on a preference of our own rather than on the platform's two-strike
 * suppression, so "we have asked" is a recorded fact instead of a guess. A
 * denial is *not* explained here: the screen with room to say why an alarm
 * might stay silent is M10's self-check, and that is where the exact-alarm and
 * full-screen-intent grant pages are linked from too.
 *
 * The order is deliberate: launch, then record. The preference is the effect's
 * key, so writing it before the launch races the recomposition that cancels the
 * effect — and losing that race means the user is never prompted at all. If the
 * process dies between the dialog appearing and the answer arriving, the flag
 * stays false and the ask is simply due again, which is the failure worth
 * having.
 */
@Composable
internal fun RequestNotificationPermissionOnce(prefs: SettingsPrefs) {
    if (Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU) return

    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    // True until the flag is read: never ask on the strength of a default.
    val asked by prefs.notificationPermissionAsked.collectAsStateWithLifecycle(initialValue = true)
    // Survives a rotation, so a configuration change while the system dialog is
    // up does not stack a second one behind it.
    var requested by rememberSaveable { mutableStateOf(false) }
    val launcher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission(),
    ) {
        // Either way the flag is set: one ask, whatever the answer. Written
        // here, from the result, so it can only ever record a real ask.
        scope.launch { prefs.markNotificationPermissionAsked() }
    }

    LaunchedEffect(asked) {
        val granted = ContextCompat.checkSelfPermission(
            context,
            Manifest.permission.POST_NOTIFICATIONS,
        ) == PackageManager.PERMISSION_GRANTED
        when (notificationAskDecision(asked, requested, granted)) {
            NotificationAsk.NOTHING -> Unit
            NotificationAsk.MARK_ONLY -> prefs.markNotificationPermissionAsked()
            NotificationAsk.REQUEST -> {
                requested = true
                launcher.launch(Manifest.permission.POST_NOTIFICATIONS)
            }
        }
    }
}
