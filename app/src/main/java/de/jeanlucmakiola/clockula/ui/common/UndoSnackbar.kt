package de.jeanlucmakiola.clockula.ui.common

import androidx.activity.compose.LocalActivity
import androidx.compose.material3.SnackbarDuration
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.SnackbarResult
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.res.stringResource
import de.jeanlucmakiola.clockula.R
import kotlinx.coroutines.CancellationException

/**
 * Shows [pending]'s "deleted · Undo" snackbar on [host] and reports its one
 * answer: [onUndo] for the action, [onExpired] for anything else.
 *
 * Keyed on the deletion, so a newer one replaces the snackbar on screen and the
 * older delete stands. A snackbar the screen *leaves* unanswered (another tab,
 * a pushed screen such as Settings, the activity finishing) counts as expired:
 * an Undo held back and offered again later would restore a snapshot from
 * minutes or hours ago, out of any context. A rotation is the one exception —
 * the activity comes straight back and shows the snackbar again. A deletion
 * that was offered while no screen was there to show it, and is [isStale] by
 * the time one is, expires without a snackbar.
 */
@Composable
internal fun <T : Any> UndoSnackbarEffect(
    pending: T?,
    host: SnackbarHostState,
    message: String,
    onUndo: (T) -> Unit,
    onExpired: (T) -> Unit,
    isStale: (T) -> Boolean,
    onShown: (T) -> Unit,
) {
    val activity = LocalActivity.current
    val undoLabel = stringResource(R.string.action_undo)
    val currentOnUndo by rememberUpdatedState(onUndo)
    val currentOnExpired by rememberUpdatedState(onExpired)
    LaunchedEffect(pending) {
        val deleted = pending ?: return@LaunchedEffect
        if (isStale(deleted)) {
            currentOnExpired(deleted)
            return@LaunchedEffect
        }
        onShown(deleted)
        val result = try {
            host.showSnackbar(message = message, actionLabel = undoLabel, duration = SnackbarDuration.Long)
        } catch (cancelled: CancellationException) {
            if (activity?.isChangingConfigurations != true) currentOnExpired(deleted)
            throw cancelled
        }
        when (result) {
            SnackbarResult.ActionPerformed -> currentOnUndo(deleted)
            SnackbarResult.Dismissed -> currentOnExpired(deleted)
        }
    }
}
