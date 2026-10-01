package de.jeanlucmakiola.clockula.domain.widget

import de.jeanlucmakiola.clockula.domain.WorldClock
import de.jeanlucmakiola.clockula.domain.isKnownZone

object ClockWidgetPresenter {

    /** The widget shows at most this many cities, even on a large size. */
    const val MAX_CITIES = 3

    /**
     * Up to [MAX_CITIES] world clocks, in stored order, dropping a zone id the
     * device no longer knows (`WorldClock.isKnownZone`) — city-name resolution
     * itself is left to the ICU seam (`data/zones/`), which this pure selection
     * does not touch.
     */
    fun present(worldClocks: List<WorldClock>): List<WorldClock> =
        worldClocks.filter { it.isKnownZone }.take(MAX_CITIES)
}
