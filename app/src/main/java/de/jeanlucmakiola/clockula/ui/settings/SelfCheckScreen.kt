package de.jeanlucmakiola.clockula.ui.settings

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.provider.Settings
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Error
import androidx.compose.material.icons.rounded.Warning
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import de.jeanlucmakiola.clockula.R
import de.jeanlucmakiola.clockula.alarm.ring.RingNotifications
import de.jeanlucmakiola.clockula.domain.selfcheck.CheckResult
import de.jeanlucmakiola.clockula.domain.selfcheck.CheckStatus
import de.jeanlucmakiola.clockula.domain.selfcheck.SelfCheckFix
import de.jeanlucmakiola.clockula.domain.selfcheck.SelfCheckId
import de.jeanlucmakiola.floret.components.CollapsingScaffold
import de.jeanlucmakiola.floret.components.GroupedRow
import de.jeanlucmakiola.floret.components.Position
import de.jeanlucmakiola.floret.components.positionOf
import de.jeanlucmakiola.floret.ring.fullScreenIntentSettingsIntent

/**
 * The "why might my alarm not ring?" screen (`docs/PLAN.md` §4): one row per
 * [CheckResult], re-read on every `ON_RESUME` — the facts it reports
 * (permissions, DND, volume) can all change while this screen is in the
 * background, most commonly because the user just came back from fixing one.
 */
@Composable
fun SelfCheckScreen(
    onBack: () -> Unit,
    modifier: Modifier = Modifier,
    viewModel: SelfCheckViewModel = hiltViewModel(),
) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current

    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) viewModel.refresh()
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    CollapsingScaffold(
        title = stringResource(R.string.settings_self_check_title),
        onBack = onBack,
        modifier = modifier,
    ) {
        val results = (state as? SelfCheckUiState.Loaded)?.results.orEmpty()
        results.forEachIndexed { index, result ->
            GroupedRow(
                title = selfCheckTitle(result.id),
                summary = selfCheckReason(result.id, result.status),
                position = positionOf(index, results.size),
                leading = { StatusIcon(result.status) },
                trailing = result.fix?.let { fix ->
                    {
                        TextButton(onClick = { launchFix(context, fix) }) {
                            Text(stringResource(R.string.selfcheck_fix))
                        }
                    }
                },
            )
        }
    }
}

@Composable
private fun StatusIcon(status: CheckStatus) {
    val (icon, tint) = when (status) {
        CheckStatus.OK -> Icons.Rounded.CheckCircle to MaterialTheme.colorScheme.primary
        CheckStatus.WARN -> Icons.Rounded.Warning to MaterialTheme.colorScheme.tertiary
        CheckStatus.PROBLEM -> Icons.Rounded.Error to MaterialTheme.colorScheme.error
    }
    Icon(icon, contentDescription = null, tint = tint)
}

@Composable
private fun selfCheckTitle(id: SelfCheckId): String = stringResource(
    when (id) {
        SelfCheckId.EXACT_ALARM -> R.string.selfcheck_exact_alarm_title
        SelfCheckId.NOTIFICATIONS -> R.string.selfcheck_notifications_title
        SelfCheckId.ALARM_CHANNEL -> R.string.selfcheck_alarm_channel_title
        SelfCheckId.FULL_SCREEN_INTENT -> R.string.selfcheck_fsi_title
        SelfCheckId.BATTERY_OPTIMIZATION -> R.string.selfcheck_battery_title
        SelfCheckId.BACKGROUND_RESTRICTED -> R.string.selfcheck_background_restricted_title
        SelfCheckId.DND -> R.string.selfcheck_dnd_title
        SelfCheckId.ALARM_VOLUME -> R.string.selfcheck_alarm_volume_title
        SelfCheckId.OEM_KILLER -> R.string.selfcheck_oem_title
        SelfCheckId.NEXT_ALARM -> R.string.selfcheck_next_alarm_title
    },
)

@Composable
private fun selfCheckReason(id: SelfCheckId, status: CheckStatus): String {
    val ok = status == CheckStatus.OK
    return stringResource(
        when (id) {
            SelfCheckId.EXACT_ALARM -> if (ok) R.string.selfcheck_exact_alarm_ok else R.string.selfcheck_exact_alarm_problem
            SelfCheckId.NOTIFICATIONS -> if (ok) R.string.selfcheck_notifications_ok else R.string.selfcheck_notifications_warn
            SelfCheckId.ALARM_CHANNEL -> if (ok) R.string.selfcheck_alarm_channel_ok else R.string.selfcheck_alarm_channel_warn
            SelfCheckId.FULL_SCREEN_INTENT -> if (ok) R.string.selfcheck_fsi_ok else R.string.selfcheck_fsi_warn
            SelfCheckId.BATTERY_OPTIMIZATION -> if (ok) R.string.selfcheck_battery_ok else R.string.selfcheck_battery_warn
            SelfCheckId.BACKGROUND_RESTRICTED ->
                if (ok) R.string.selfcheck_background_restricted_ok else R.string.selfcheck_background_restricted_problem
            SelfCheckId.DND -> if (ok) R.string.selfcheck_dnd_ok else R.string.selfcheck_dnd_problem
            SelfCheckId.ALARM_VOLUME -> if (ok) R.string.selfcheck_alarm_volume_ok else R.string.selfcheck_alarm_volume_problem
            SelfCheckId.OEM_KILLER -> R.string.selfcheck_oem_warn
            SelfCheckId.NEXT_ALARM -> if (ok) R.string.selfcheck_next_alarm_ok else R.string.selfcheck_next_alarm_problem
        },
    )
}

/**
 * [SelfCheckFix] names a destination; building the actual [Intent] — the one
 * thing `domain/selfcheck` is not allowed to know exists — happens only here.
 * Every launch is guarded: a device that advertises a settings action but
 * cannot resolve it must not crash the row that offered it.
 */
private fun launchFix(context: Context, fix: SelfCheckFix) {
    val intent = when (fix) {
        SelfCheckFix.OpenExactAlarmSettings ->
            Intent(Settings.ACTION_REQUEST_SCHEDULE_EXACT_ALARM, Uri.parse("package:${context.packageName}"))
        SelfCheckFix.OpenAppNotificationSettings ->
            Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS)
                .putExtra(Settings.EXTRA_APP_PACKAGE, context.packageName)
        SelfCheckFix.OpenAlarmChannelSettings ->
            Intent(Settings.ACTION_CHANNEL_NOTIFICATION_SETTINGS)
                .putExtra(Settings.EXTRA_APP_PACKAGE, context.packageName)
                .putExtra(Settings.EXTRA_CHANNEL_ID, RingNotifications.RING_CHANNEL_ID)
        // Null below Android 14, where the permission cannot be revoked.
        SelfCheckFix.OpenFullScreenIntentSettings -> context.fullScreenIntentSettingsIntent() ?: return
        SelfCheckFix.OpenBatteryOptimizationSettings ->
            Intent(Settings.ACTION_IGNORE_BATTERY_OPTIMIZATION_SETTINGS)
        SelfCheckFix.OpenAppDetailsSettings ->
            Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.parse("package:${context.packageName}"))
        // Settings.ACTION_ZEN_MODE_SETTINGS is @hide — not in the public SDK —
        // but the action string itself is stable AOSP-wide and safely guarded
        // by the startActivity below like every other fix here.
        SelfCheckFix.OpenZenSettings -> Intent("android.settings.ZEN_MODE_SETTINGS")
        SelfCheckFix.OpenSoundSettings -> Intent(Settings.ACTION_SOUND_SETTINGS)
        is SelfCheckFix.OpenOemKillerPage ->
            Intent(Intent.ACTION_VIEW, Uri.parse("https://dontkillmyapp.com/${fix.manufacturerSlug}"))
    }
    runCatching { context.startActivity(intent) }
}
