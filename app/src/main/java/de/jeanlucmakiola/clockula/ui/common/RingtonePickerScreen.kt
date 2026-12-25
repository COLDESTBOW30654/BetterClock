package de.jeanlucmakiola.clockula.ui.common

import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import de.jeanlucmakiola.clockula.R
import de.jeanlucmakiola.clockula.domain.MediaSources
import de.jeanlucmakiola.clockula.domain.Ringtones
import de.jeanlucmakiola.clockula.domain.theme.DesignStyle
import de.jeanlucmakiola.clockula.ui.theme.LocalDesignStyle
import de.jeanlucmakiola.floret.components.GroupedListInset
import de.jeanlucmakiola.floret.components.Position
import de.jeanlucmakiola.floret.components.SelectedCheck
import de.jeanlucmakiola.floret.components.positionOf
import top.yukonga.miuix.kmp.theme.MiuixTheme

@Composable
internal fun RingtonePickerScreen(
    state: RingtonePickerUiState,
    defaultUri: String?,
    playingUri: String?,
    onChoose: (String?) -> Unit,
    onPreview: (String?) -> Unit,
    onPickFile: () -> Unit,
    onDismiss: () -> Unit,
    appDefaultLabel: String = stringResource(R.string.override_app_default),
) {
    val isMiuix = LocalDesignStyle.current == DesignStyle.MIUIX
    AdaptiveFullScreenPicker(
        title = stringResource(R.string.ringtone_picker_title),
        onDismiss = onDismiss,
        scrollable = false,
    ) {
        val rows = state.options.size + 2
        var choosingFromApp by rememberSaveable { mutableStateOf(false) }
        if (choosingFromApp) {
            MediaAppPickerScreen(
                onChoose = { uri ->
                    choosingFromApp = false
                    onChoose(uri)
                },
                onClose = { choosingFromApp = false },
            )
        }
        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(vertical = 8.dp),
        ) {
            if (state.deviceHasNoSounds) {
                item {
                    AdaptiveText(
                        text = stringResource(R.string.ringtone_none_available),
                        style = if (isMiuix) MiuixTheme.textStyles.body2 else MaterialTheme.typography.bodyMedium,
                        color = if (isMiuix) MiuixTheme.colorScheme.onSurfaceVariantSummary else MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(
                            horizontal = if (isMiuix) MiuixHorizontalInset else GroupedListInset,
                            vertical = 8.dp,
                        ),
                    )
                }
            }
            if (state.loading) {
                item {
                    AdaptiveBusyIndicator(
                        modifier = Modifier.padding(if (isMiuix) MiuixHorizontalInset else GroupedListInset),
                    )
                }
            }
            ringtoneOptions(state, rows, playingUri, onChoose, onPreview, defaultUri, appDefaultLabel)
            item {
                AdaptiveRow(
                    title = stringResource(R.string.ringtone_pick_file),
                    position = positionOf(rows - 2, rows),
                    showArrow = true,
                    onClick = onPickFile,
                )
            }
            item {
                AdaptiveRow(
                    title = stringResource(R.string.ringtone_pick_media_app),
                    summary = stringResource(R.string.ringtone_pick_media_app_summary),
                    position = positionOf(rows - 1, rows),
                    showArrow = true,
                    onClick = { choosingFromApp = true },
                )
            }
        }
    }
}

private fun LazyListScope.ringtoneOptions(
    state: RingtonePickerUiState,
    rows: Int,
    playingUri: String?,
    onChoose: (String?) -> Unit,
    onPreview: (String?) -> Unit,
    defaultUri: String?,
    appDefaultLabel: String,
) {
    state.options.forEachIndexed { index, option ->
        item(key = optionKey(option)) {
            RingtoneOptionRow(
                option = option,
                position = positionOf(index, rows),
                selected = RingtonePicker.isSelected(option, state.selectedUri),
                defaultUri = defaultUri,
                defaultTitle = state.defaultTitle,
                appDefaultLabel = appDefaultLabel,
                playingUri = playingUri,
                onChoose = onChoose,
                onPreview = onPreview,
            )
        }
    }
}

private fun optionKey(option: RingtoneChoice): String = when (option) {
    RingtoneChoice.AppDefault -> "app-default"
    RingtoneChoice.Silent -> "silent"
    is RingtoneChoice.Sound -> option.uri
}

@Composable
private fun RingtoneOptionRow(
    option: RingtoneChoice,
    position: Position,
    selected: Boolean,
    defaultUri: String?,
    defaultTitle: String?,
    appDefaultLabel: String,
    playingUri: String?,
    onChoose: (String?) -> Unit,
    onPreview: (String?) -> Unit,
) {
    val isMiuix = LocalDesignStyle.current == DesignStyle.MIUIX
    val unknown = stringResource(R.string.ringtone_unknown)
    val deviceDefault = stringResource(R.string.ringtone_device_default)
    val silentTitle = stringResource(R.string.ringtone_silent)
    val title = when (option) {
        RingtoneChoice.AppDefault -> appDefaultLabel
        RingtoneChoice.Silent -> stringResource(R.string.ringtone_silent)
        is RingtoneChoice.Sound -> option.title.ifBlank { unknown }
    }
    val summary = when (option) {
        RingtoneChoice.AppDefault -> when {
            defaultUri == null -> deviceDefault
            Ringtones.isSilent(defaultUri) -> silentTitle
            else -> defaultTitle ?: unknown
        }
        RingtoneChoice.Silent -> stringResource(R.string.ringtone_silent_summary)
        is RingtoneChoice.Sound -> null
    }
    val previewUri = when (option) {
        RingtoneChoice.AppDefault -> defaultUri
        RingtoneChoice.Silent -> null
        is RingtoneChoice.Sound -> option.uri
    }?.takeUnless(MediaSources::isMediaSource)
    val chosenUri = when (option) {
        RingtoneChoice.AppDefault -> null
        RingtoneChoice.Silent -> Ringtones.SILENT_URI
        is RingtoneChoice.Sound -> option.uri
    }

    AdaptiveRow(
        title = title,
        summary = summary,
        position = position,
        trailing = when {
            selected -> {
                {
                    if (isMiuix) {
                        AdaptiveIcon(
                            AppIcons.check(),
                            contentDescription = null,
                            tint = MiuixTheme.colorScheme.primary,
                        )
                    } else {
                        SelectedCheck()
                    }
                }
            }
            previewUri != null && previewUri == playingUri -> {
                {
                    AdaptiveIconButton(onClick = { onPreview(null) }) {
                        AdaptiveIcon(
                            AppIcons.stop(),
                            contentDescription = stringResource(R.string.ringtone_preview_stop, title),
                        )
                    }
                }
            }
            previewUri != null -> {
                {
                    AdaptiveIconButton(onClick = { onPreview(previewUri) }) {
                        AdaptiveIcon(
                            AppIcons.play(),
                            contentDescription = stringResource(R.string.ringtone_preview_play, title),
                        )
                    }
                }
            }
            else -> null
        },
        onClick = { onChoose(chosenUri) },
    )
}
