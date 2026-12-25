package de.jeanlucmakiola.clockula.domain

import java.net.URLDecoder
import java.net.URLEncoder

/**
 * A music app on the device that shares its library through Android's standard
 * `MediaBrowserService` — the same door Android Auto and the system's media
 * resumption use. [serviceClass] is the component that answers it, because an
 * app may export more than one.
 */
data class MediaApp(val packageName: String, val serviceClass: String, val label: String)

/** One row of a media app's library: a folder ([browsable]), a playable item, or both. */
data class MediaEntry(
    val id: String,
    val title: String,
    val subtitle: String?,
    val browsable: Boolean,
    val playable: Boolean,
)

/**
 * A ring sound that is something another app plays: [mediaId] of [app]'s
 * library, or — when [mediaId] is null — whatever that app last played.
 * [title] is what the picker showed, kept so the editor can name the choice
 * without reconnecting to the app.
 */
data class MediaSourceRef(val app: MediaApp, val mediaId: String?, val title: String)

/**
 * The stored form of a [MediaSourceRef]: a URI under Clockula's private scheme,
 * so it lives in the same `ringtone_uri` column, preference and backup field as
 * every other sound, and no provider URI can collide with it. The interop door
 * accepts only `content://` and `android.resource://`, so another app cannot
 * hand Clockula one of these.
 */
object MediaSources {
    const val PREFIX: String = "betterclock://media?"

    fun isMediaSource(uri: String?): Boolean = uri?.startsWith(PREFIX) == true

    fun encode(ref: MediaSourceRef): String = PREFIX + buildList {
        add("pkg" to ref.app.packageName)
        add("svc" to ref.app.serviceClass)
        add("app" to ref.app.label)
        ref.mediaId?.let { add("id" to it) }
        add("title" to ref.title)
    }.joinToString("&") { (key, value) -> "$key=${URLEncoder.encode(value, UTF_8)}" }

    /** Null for anything that is not a well-formed media source — never throws. */
    fun decode(uri: String?): MediaSourceRef? {
        if (!isMediaSource(uri)) return null
        val params = runCatching {
            uri!!.removePrefix(PREFIX).split('&').filter { it.isNotEmpty() }.associate { pair ->
                val key = pair.substringBefore('=')
                key to URLDecoder.decode(pair.substringAfter('=', ""), UTF_8)
            }
        }.getOrNull() ?: return null
        val pkg = params["pkg"]?.takeIf { it.isNotBlank() } ?: return null
        val svc = params["svc"]?.takeIf { it.isNotBlank() } ?: return null
        return MediaSourceRef(
            app = MediaApp(packageName = pkg, serviceClass = svc, label = params["app"].orEmpty()),
            mediaId = params["id"]?.takeIf { it.isNotEmpty() },
            title = params["title"].orEmpty(),
        )
    }
}

// The String overloads: the Charset ones are API 33, and minSdk is 29.
private const val UTF_8 = "UTF-8"
