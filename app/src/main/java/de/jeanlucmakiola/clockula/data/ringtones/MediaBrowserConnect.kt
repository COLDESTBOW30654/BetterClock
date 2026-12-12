package de.jeanlucmakiola.clockula.data.ringtones

import android.content.ComponentName
import android.content.Context
import android.media.browse.MediaBrowser
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlin.coroutines.resume

/**
 * A connected [MediaBrowser] to [component], or null when the app refuses or
 * fails. The one wrapper around the platform's callback-style connect, shared
 * by the picker ([SystemMediaLibrary]) and the ring (`MediaAppRing`).
 *
 * Main thread only: the browser delivers its callbacks on the thread that
 * connected it. A cancelled wait disconnects rather than leaving a binding
 * behind. [onSuspended] is told when an established connection drops later.
 */
internal suspend fun connectMediaBrowser(
    context: Context,
    component: ComponentName,
    onSuspended: () -> Unit = {},
): MediaBrowser? = suspendCancellableCoroutine { continuation ->
    var created: MediaBrowser? = null
    var handedOff = false
    fun disconnect() {
        created?.let { runCatching { it.disconnect() } }
    }
    val callback = object : MediaBrowser.ConnectionCallback() {
        override fun onConnected() {
            if (continuation.isActive) {
                handedOff = true
                continuation.resume(created)
            } else {
                disconnect()
            }
        }

        override fun onConnectionFailed() {
            disconnect()
            if (continuation.isActive) continuation.resume(null)
        }

        override fun onConnectionSuspended() {
            if (handedOff) {
                onSuspended()
            } else {
                disconnect()
                if (continuation.isActive) continuation.resume(null)
            }
        }
    }
    val connecting = runCatching { MediaBrowser(context, component, callback, null) }.getOrNull()
    created = connecting
    if (connecting == null || runCatching { connecting.connect() }.isFailure) {
        disconnect()
        continuation.resume(null)
        return@suspendCancellableCoroutine
    }
    continuation.invokeOnCancellation { disconnect() }
}
