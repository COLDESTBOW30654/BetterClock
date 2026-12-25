package de.jeanlucmakiola.clockula.ui.settings

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.provider.Settings
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import de.jeanlucmakiola.clockula.R
import de.jeanlucmakiola.clockula.alarm.ring.RingNotifications
import de.jeanlucmakiola.clockula.domain.selfcheck.CheckStatus
import de.jeanlucmakiola.clockula.domain.selfcheck.SelfCheckFix
import de.jeanlucmakiola.clockula.domain.selfcheck.SelfCheckId
import de.jeanlucmakiola.clockula.domain.theme.DesignStyle
import de.jeanlucmakiola.clockula.ui.common.AdaptiveGroupCard
import de.jeanlucmakiola.clockula.ui.common.AdaptiveIcon
import de.jeanlucmakiola.clockula.ui.common.AdaptiveRow
import de.jeanlucmakiola.clockula.ui.common.AdaptiveSubScaffold
import de.jeanlucmakiola.clockula.ui.common.AdaptiveTextButton
import de.jeanlucmakiola.clockula.ui.common.AppIcons
import de.jeanlucmakiola.clockula.ui.theme.LocalDesignStyle
import de.jeanlucmakiola.floret.android.openNotificationSettings
import de.jeanlucmakiola.floret.components.positionOf
import de.jeanlucmakiola.floret.ring.openFullScreenIntentSettings
import top.yukonga.miuix.kmp.theme.MiuixTheme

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

    AdaptiveSubScaffold(
        title = stringResource(R.string.settings_self_check_title),
        onBack = onBack,
        modifier = modifier,
    ) {
        val results = (state as? SelfCheckUiState.Loaded)?.results.orEmpty()
        if (results.isNotEmpty()) {
            AdaptiveGroupCard {
                results.forEachIndexed { index, result ->
                    AdaptiveRow(
                        title = selfCheckTitle(result.id),
                        summary = selfCheckReason(result.id, result.status),
                        position = positionOf(index, results.size),
                        leading = {
                            Box(Modifier.padding(end = 12.dp)) {
                                StatusIcon(result.status)
                            }
                        },
                        trailing = result.fix?.let { fix ->
                            {
                                AdaptiveTextButton(
                                    text = stringResource(R.string.selfcheck_fix),
                                    primary = true,
                                    onClick = { launchFix(context, fix) },
                                )
                            }
                        },
                    )
                }
            }
        }
    }
}

@Composable
private fun StatusIcon(status: CheckStatus) {
    val isMiuix = LocalDesignStyle.current == DesignStyle.MIUIX
    val icon = when (status) {
        CheckStatus.OK -> AppIcons.checkCircle()
        CheckStatus.WARN -> AppIcons.warning()
        CheckStatus.PROBLEM -> AppIcons.error()
    }
    val tint = if (isMiuix) {
        when (status) {
            CheckStatus.OK -> MiuixTheme.colorScheme.primary
            CheckStatus.WARN -> MiuixTheme.colorScheme.onTertiaryContainer
            CheckStatus.PROBLEM -> MiuixTheme.colorScheme.error
        }
    } else {
        when (status) {
            CheckStatus.OK -> MaterialTheme.colorScheme.primary
            CheckStatus.WARN -> MaterialTheme.colorScheme.tertiary
            CheckStatus.PROBLEM -> MaterialTheme.colorScheme.error
        }
    }
    AdaptiveIcon(icon, contentDescription = null, tint = tint)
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

private fun launchFix(context: Context, fix: SelfCheckFix) {
    val intent = when (fix) {
        SelfCheckFix.OpenExactAlarmSettings ->
            Intent(Settings.ACTION_REQUEST_SCHEDULE_EXACT_ALARM, Uri.parse("package:${context.packageName}"))
        SelfCheckFix.OpenAppNotificationSettings -> {
            context.openNotificationSettings()
            return
        }
        SelfCheckFix.OpenAlarmChannelSettings -> {
            context.openNotificationSettings(RingNotifications.RING_CHANNEL_ID)
            return
        }
        SelfCheckFix.OpenFullScreenIntentSettings -> {
            context.openFullScreenIntentSettings()
            return
        }
        SelfCheckFix.OpenBatteryOptimizationSettings ->
            Intent(Settings.ACTION_IGNORE_BATTERY_OPTIMIZATION_SETTINGS)
        SelfCheckFix.OpenAppDetailsSettings ->
            Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.parse("package:${context.packageName}"))
        SelfCheckFix.OpenZenSettings -> Intent("android.settings.ZEN_MODE_SETTINGS")
        SelfCheckFix.OpenSoundSettings -> Intent(Settings.ACTION_SOUND_SETTINGS)
        is SelfCheckFix.OpenOemKillerPage ->
            Intent(Intent.ACTION_VIEW, Uri.parse("https://dontkillmyapp.com/${fix.manufacturerSlug}"))
    }
    runCatching { context.startActivity(intent) }
}
