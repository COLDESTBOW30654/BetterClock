package de.jeanlucmakiola.clockula.testing

import de.jeanlucmakiola.clockula.data.ringtones.MediaLibrary
import de.jeanlucmakiola.clockula.domain.MediaApp
import de.jeanlucmakiola.clockula.domain.MediaEntry

/**
 * Other apps' libraries, scripted: [libraries] maps an app to its folders by
 * parent id (`null` = root). An app absent from it refuses, as the big
 * streaming apps do.
 */
class FakeMediaLibrary(
    var apps: List<MediaApp> = emptyList(),
    var libraries: Map<MediaApp, Map<String?, List<MediaEntry>>> = emptyMap(),
) : MediaLibrary {

    var releases: Int = 0
        private set

    override suspend fun apps(): List<MediaApp> = apps

    override suspend fun children(app: MediaApp, parentId: String?): List<MediaEntry>? =
        libraries[app]?.let { it[parentId].orEmpty() }

    override fun release() {
        releases++
    }
}
