package de.jeanlucmakiola.clockula.testing

import de.jeanlucmakiola.clockula.data.ringtones.RingtoneCatalog
import de.jeanlucmakiola.clockula.data.ringtones.RingtonePreviewer
import de.jeanlucmakiola.clockula.domain.RingtoneOption
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.flow.MutableStateFlow

/**
 * The device's sound catalog, scripted: which tones it has, what it can name,
 * what it can open right now, and whether a SAF grant can be made persistent.
 */
class FakeRingtoneCatalog(
    var tones: List<RingtoneOption> = listOf(
        RingtoneOption("content://media/1", "Argon"),
        RingtoneOption("content://media/2", "Bright morning"),
        RingtoneOption("content://media/3", "Cesium"),
    ),
    var titles: Map<String, String?> = emptyMap(),
    var unplayable: Set<String> = emptySet(),
    var canPersist: Boolean = true,
) : RingtoneCatalog {

    /** How many times the tone list was asked for, so "queried once" is assertable. */
    var alarmTonesCalls: Int = 0
        private set

    /** How many provider round-trips the metadata cost, so "asked once" is assertable. */
    var metadataCalls: Int = 0
        private set

    /**
     * While set, [titleOf] suspends on it — a blocking provider, scripted: an
     * unmounted card, or a document provider on a slow volume.
     */
    var titleGate: CompletableDeferred<Unit>? = null

    val persisted: MutableList<String> = mutableListOf()

    override suspend fun alarmTones(): List<RingtoneOption> {
        alarmTonesCalls++
        return tones
    }

    override suspend fun titleOf(uri: String): String? {
        metadataCalls++
        titleGate?.await()
        return if (uri in titles) titles[uri] else tones.firstOrNull { it.uri == uri }?.title
    }

    override suspend fun isPlayable(uri: String): Boolean {
        metadataCalls++
        return uri !in unplayable
    }

    override suspend fun persistPickedDocument(uri: String): Boolean {
        persisted += uri
        return canPersist
    }
}

/** What the previewer was told to do, in order — the order is the contract (M5 D21). */
sealed interface PreviewEvent {
    data class Played(val uri: String) : PreviewEvent
    data object Stopped : PreviewEvent
}

class FakeRingtonePreviewer : RingtonePreviewer {

    val events: MutableList<PreviewEvent> = mutableListOf()

    override val playing = MutableStateFlow<String?>(null)

    override suspend fun play(uri: String) {
        events += PreviewEvent.Played(uri)
        playing.value = uri
    }

    override fun stop() {
        events += PreviewEvent.Stopped
        playing.value = null
    }
}
