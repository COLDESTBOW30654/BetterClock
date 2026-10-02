package de.jeanlucmakiola.clockula.data.ringtones

import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.media.browse.MediaBrowser
import android.service.media.MediaBrowserService
import dagger.hilt.android.qualifiers.ApplicationContext
import de.jeanlucmakiola.clockula.domain.MediaApp
import de.jeanlucmakiola.clockula.domain.MediaEntry
import de.jeanlucmakiola.clockula.domain.ring.MediaRingPolicy
import de.jeanlucmakiola.floret.di.IoDispatcher
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import javax.inject.Inject
import javax.inject.Singleton
import kotlin.coroutines.resume
import kotlin.time.Duration.Companion.seconds

/**
 * The platform's `MediaBrowser`, one connection at a time: the picker browses
 * one app, and switching apps drops the previous connection. Seeing which apps
 * export the service is what the manifest's `<queries>` entry is for — no
 * permission is involved.
 *
 * Nothing throws outwards: an app that refuses, crashes or never answers is a
 * null, and the picker says so.
 */
@Singleton
class SystemMediaLibrary @Inject constructor(
    @param:ApplicationContext private val context: Context,
    @param:IoDispatcher private val io: CoroutineDispatcher,
) : MediaLibrary {

    private var browser: MediaBrowser? = null
    private var connectedTo: MediaApp? = null

    override suspend fun apps(): List<MediaApp> = withContext(io) {
        runCatching {
            val pm = context.packageManager
            pm.queryIntentServices(Intent(MediaBrowserService.SERVICE_INTERFACE), 0)
                .mapNotNull { it.serviceInfo }
                .filter { it.packageName != context.packageName && it.exported }
                // Launchable only: system plumbing exports the same service
                // (Bluetooth's AVRCP browser) and is no music app to pick from.
                .filter { pm.getLaunchIntentForPackage(it.packageName) != null }
                .map { service ->
                    MediaApp(
                        packageName = service.packageName,
                        serviceClass = service.name,
                        label = service.applicationInfo.loadLabel(pm).toString(),
                    )
                }
                .distinctBy { it.packageName to it.serviceClass }
                .sortedBy { it.label.lowercase() }
        }.getOrDefault(emptyList())
    }

    override suspend fun children(app: MediaApp, parentId: String?): List<MediaEntry>? =
        withContext(Dispatchers.Main) {
            val connected = withTimeoutOrNull(MediaRingPolicy.CONNECT_TIMEOUT) { connect(app) }
                ?: return@withContext null
            val parent = parentId ?: runCatching { connected.root }.getOrNull() ?: return@withContext null
            withTimeoutOrNull(LOAD_TIMEOUT) { load(connected, parent) }
        }

    override fun release() {
        browser?.let { runCatching { it.disconnect() } }
        browser = null
        connectedTo = null
    }

    /** Main thread. Reuses the open connection when it is to [app]. */
    private suspend fun connect(app: MediaApp): MediaBrowser? {
        browser?.takeIf { connectedTo == app && it.isConnected }?.let { return it }
        release()
        // Identity, not the app: a later connection to the same app must not be
        // released by this one's suspension.
        var self: MediaBrowser? = null
        val connected = connectMediaBrowser(
            context = context,
            component = ComponentName(app.packageName, app.serviceClass),
            onSuspended = { if (browser === self) release() },
        ) ?: return null
        self = connected
        browser = connected
        connectedTo = app
        return connected
    }

    /** Main thread. One subscription, dropped as soon as it has answered. */
    private suspend fun load(connected: MediaBrowser, parentId: String): List<MediaEntry>? =
        suspendCancellableCoroutine { continuation ->
            val callback = object : MediaBrowser.SubscriptionCallback() {
                override fun onChildrenLoaded(parentId: String, children: MutableList<MediaBrowser.MediaItem>) {
                    runCatching { connected.unsubscribe(parentId, this) }
                    if (continuation.isActive) continuation.resume(children.mapNotNull(::entryOf))
                }

                override fun onError(parentId: String) {
                    runCatching { connected.unsubscribe(parentId, this) }
                    if (continuation.isActive) continuation.resume(null)
                }
            }
            if (runCatching { connected.subscribe(parentId, callback) }.isFailure) {
                if (continuation.isActive) continuation.resume(null)
            }
        }

    private fun entryOf(item: MediaBrowser.MediaItem): MediaEntry? {
        val id = item.mediaId ?: return null
        val description = item.description
        return MediaEntry(
            id = id,
            title = description.title?.toString().orEmpty(),
            subtitle = description.subtitle?.toString()?.takeIf { it.isNotBlank() },
            browsable = item.isBrowsable,
            playable = item.isPlayable,
        )
    }

    private companion object {
        val LOAD_TIMEOUT = 10.seconds
    }
}
