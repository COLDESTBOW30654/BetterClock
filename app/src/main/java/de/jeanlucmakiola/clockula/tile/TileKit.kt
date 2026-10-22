package de.jeanlucmakiola.clockula.tile

import android.annotation.SuppressLint
import android.app.PendingIntent
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.graphics.drawable.Icon
import android.os.Build
import android.service.quicksettings.Tile
import android.service.quicksettings.TileService
import android.text.format.DateFormat
import de.jeanlucmakiola.clockula.MainActivity
import java.time.LocalTime
import java.time.format.DateTimeFormatter
import java.time.format.FormatStyle

/**
 * Opens the app on the shell request [action] names (`ui/shell/ShellNavigation`)
 * and collapses the panel. On a locked device the user unlocks first: the app
 * is not something to open over the keyguard, and the system would only ask
 * for the unlock itself, after the panel had already gone.
 *
 * API 34 refuses the `Intent` overload of `startActivityAndCollapse` and takes
 * a `PendingIntent` instead; everything below it only has the `Intent` one.
 */
internal fun TileService.openApp(action: String) {
    val intent = Intent(this, MainActivity::class.java)
        .setAction(action)
        .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP or Intent.FLAG_ACTIVITY_SINGLE_TOP)
    val launch = Runnable {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
            val pending = PendingIntent.getActivity(
                this,
                0,
                intent,
                PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
            )
            startActivityAndCollapse(pending)
        } else {
            startIntentAndCollapse(intent)
        }
    }
    if (isLocked) unlockAndRun(launch) else launch.run()
}

@Suppress("DEPRECATION")
@SuppressLint("StartActivityAndCollapseDeprecated")
private fun TileService.startIntentAndCollapse(intent: Intent) = startActivityAndCollapse(intent)

/**
 * Writes one rendering onto [tile]. The subtitle is API 29, which is
 * `minSdk`. TalkBack reads the label, the subtitle and the on/off state the
 * panel derives from [state], so there is no separate description to keep in
 * step with them.
 */
internal fun TileService.render(
    tile: Tile,
    state: Int,
    label: String,
    subtitle: String,
    icon: Int,
) {
    tile.state = state
    tile.label = label
    tile.subtitle = subtitle
    tile.icon = Icon.createWithResource(this, icon)
    tile.updateTile()
}

/**
 * The device's 12/24-hour choice, then the locale's own short form — the same
 * two-step the next-alarm widget and the ring notification format with.
 */
internal fun Context.tileTime(time: LocalTime): String {
    val formatter = if (DateFormat.is24HourFormat(this)) {
        DateTimeFormatter.ofPattern("HH:mm")
    } else {
        DateTimeFormatter.ofLocalizedTime(FormatStyle.SHORT)
    }
    return formatter.withLocale(resources.configuration.locales[0]).format(time)
}

/**
 * Asks the system to bind [service] and let it redraw. Both tiles are
 * *active* tiles (`META_DATA_ACTIVE_TILE` in the manifest), so this is the
 * only way they are ever refreshed outside a click — which is exactly the
 * point: the panel opening costs the app nothing. A tile that is not in the
 * panel makes this a no-op; a refusal is harmless for the same reason, so it
 * never throws.
 */
internal fun requestTileUpdate(context: Context, service: Class<out TileService>) {
    runCatching { TileService.requestListeningState(context, ComponentName(context, service)) }
}
