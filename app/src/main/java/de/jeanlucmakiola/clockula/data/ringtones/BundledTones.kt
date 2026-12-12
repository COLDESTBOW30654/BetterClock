package de.jeanlucmakiola.clockula.data.ringtones

import android.content.ContentResolver
import android.content.Context
import android.net.Uri
import de.jeanlucmakiola.clockula.R
import de.jeanlucmakiola.clockula.domain.RingtoneOption
import de.jeanlucmakiola.clockula.domain.Ringtones

/**
 * The sounds Clockula ships itself, and the one place their stored sentinel
 * becomes something a `MediaPlayer` or a `ContentResolver` can open. Resolved
 * against the running package every time, so the stored value never names one.
 */
object BundledTones {

    /** The bundled sounds as picker rows, in the order the picker shows them. */
    fun options(context: Context): List<RingtoneOption> = listOf(
        RingtoneOption(Ringtones.TIMER_EXPIRED_URI, context.getString(R.string.ringtone_timer_expired)),
    )

    /** The bundled sound's title, or null when [uri] is not one. */
    fun titleOf(context: Context, uri: String?): String? =
        options(context).firstOrNull { it.uri == uri }?.title

    /** An `android.resource://` URI for a bundled sound, or null when [uri] is not one. */
    fun resolve(context: Context, uri: String?): Uri? = when (uri) {
        Ringtones.TIMER_EXPIRED_URI -> resourceUri(context, R.raw.timer_expire)
        else -> null
    }

    /** [resolve], or [uri] parsed as it is. Null only when it does not parse. */
    fun playable(context: Context, uri: String): Uri? =
        resolve(context, uri) ?: runCatching { Uri.parse(uri) }.getOrNull()

    private fun resourceUri(context: Context, resId: Int): Uri = Uri.Builder()
        .scheme(ContentResolver.SCHEME_ANDROID_RESOURCE)
        .authority(context.packageName)
        .appendPath(resId.toString())
        .build()
}
