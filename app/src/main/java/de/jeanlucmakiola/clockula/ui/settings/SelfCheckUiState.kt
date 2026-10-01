package de.jeanlucmakiola.clockula.ui.settings

import de.jeanlucmakiola.clockula.domain.selfcheck.CheckResult
import de.jeanlucmakiola.clockula.domain.selfcheck.CheckStatus

/** The self-check screen's state: the rule table's results, freshly read. */
internal sealed interface SelfCheckUiState {
    data object Loading : SelfCheckUiState
    data class Loaded(val results: List<CheckResult>) : SelfCheckUiState {
        val problemCount: Int = results.count { it.status == CheckStatus.PROBLEM }
    }
}
