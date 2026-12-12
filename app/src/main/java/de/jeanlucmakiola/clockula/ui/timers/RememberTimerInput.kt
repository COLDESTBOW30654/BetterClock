package de.jeanlucmakiola.clockula.ui.timers

import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import de.jeanlucmakiola.clockula.domain.timer.TimerInput

/** The stored "Set timers with", or null for the moment before it is read. */
@Composable
internal fun rememberTimerInput(viewModel: TimerInputViewModel = hiltViewModel()): TimerInput? {
    val input by viewModel.input.collectAsStateWithLifecycle()
    return input
}
