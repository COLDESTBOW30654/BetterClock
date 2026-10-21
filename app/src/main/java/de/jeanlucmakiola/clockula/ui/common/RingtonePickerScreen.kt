package de.jeanlucmakiola.clockula.ui.common

import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Stop
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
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
import de.jeanlucmakiola.floret.components.FullScreenPicker
import de.jeanlucmakiola.floret.components.GroupedListInset
import de.jeanlucmakiola.floret.components.GroupedRow
import de.jeanlucmakiola.floret.components.Position
import de.jeanlucmakiola.floret.components.SelectedCheck
import de.jeanlucmakiola.floret.components.positionOf

/**
 * The alarm sound picker: App default, Silent, the user's own file when the
 * device does not list it, and the device's own alarm tones — over a
 * `LazyColumn`, because a device's tone list can be hundreds of rows (M5 D17).
 *
 * "Choose from files…" and "Choose from a music app…" are action rows rather
 * than options, so the option list stays a list of selectable states. Each
 * unselected row can be auditioned through the play button, which turns into a
 * stop button while that row is sounding; taking a row stops the preview and
 * closes the picker (D21).
 *
 * The SAF launcher is **not** registered here: this screen only exists while
 * the ViewModel says the picker is open, and that flag does not survive process
 * death — a result restored into a fresh process would have nowhere to land.
 * [onPickFile] comes from the host, which registers it unconditionally (D20).
 */
@Composable
internal fun RingtonePickerScreen(
    state: RingtonePickerUiState,
    defaultUri: String?,
    /** What the previewer is sounding right now, or null. */
    playingUri: String?,
    onChoose: (String?) -> Unit,
    onPreview: (String?) -> Unit,
    onPickFile: () -> Unit,
    onDismiss: () -> Unit,
    // Overrides the AppDefault row's title. The alarm/timer editors inherit an
    // *app* default, so "App default" is correct there; a caller editing that
    // default itself (Settings, M10) has nothing above it to inherit — only a
    // device default — so it passes R.string.ringtone_device_default here and
    // defaultUri = null, reusing the same row for a different rung.
    appDefaultLabel: String = stringResource(R.string.override_app_default),
) {
    FullScreenPicker(
        title = stringResource(R.string.ringtone_picker_title),
        onDismiss = onDismiss,
        scrollable = false,
    ) {
        val rows = state.options.size + 2
        // Saveable, so a rotation does not drop the user out of a library
        // they have browsed into.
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
                    Text(
                        text = stringResource(R.string.ringtone_none_available),
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(
                            horizontal = GroupedListInset,
                            vertical = 8.dp,
                        ),
                    )
                }
            }
            if (state.loading) {
                item {
                    CircularProgressIndicator(
                        modifier = Modifier.padding(GroupedListInset),
                    )
                }
            }
            ringtoneOptions(state, rows, playingUri, onChoose, onPreview, defaultUri, appDefaultLabel)
            item {
                GroupedRow(
                    title = stringResource(R.string.ringtone_pick_file),
                    position = positionOf(rows - 2, rows),
                    onClick = onPickFile,
                )
            }
            item {
                GroupedRow(
                    title = stringResource(R.string.ringtone_pick_media_app),
                    summary = stringResource(R.string.ringtone_pick_media_app_summary),
                    position = positionOf(rows - 1, rows),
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
    val unknown = stringResource(R.string.ringtone_unknown)
    val deviceDefault = stringResource(R.string.ringtone_device_default)
    val silentTitle = stringResource(R.string.ringtone_silent)
    val title = when (option) {
        RingtoneChoice.AppDefault -> appDefaultLabel
        RingtoneChoice.Silent -> stringResource(R.string.ringtone_silent)
        is RingtoneChoice.Sound -> option.title.ifBlank { unknown }
    }
    val summary = when (option) {
        // What "App default" currently resolves to, so inheriting is not blind.
        // The title is the *resolved* one, not a scan of the device's tone list:
        // a SAF-picked default is absent from that list, and the row would then
        // claim the device default instead (M5 D16).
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
    }?.takeUnless(MediaSources::isMediaSource) // another app's track has no preview
    val chosenUri = when (option) {
        RingtoneChoice.AppDefault -> null
        RingtoneChoice.Silent -> Ringtones.SILENT_URI
        is RingtoneChoice.Sound -> option.uri
    }

    GroupedRow(
        title = title,
        summary = summary,
        position = position,
        selected = selected,
        trailing = when {
            selected -> {
                { SelectedCheck() }
            }
            // Stop is onPreview(null): the ViewModels treat a null preview as stop.
            previewUri != null && previewUri == playingUri -> {
                {
                    IconButton(onClick = { onPreview(null) }) {
                        Icon(
                            Icons.Rounded.Stop,
                            contentDescription = stringResource(R.string.ringtone_preview_stop, title),
                        )
                    }
                }
            }
            previewUri != null -> {
                {
                    IconButton(onClick = { onPreview(previewUri) }) {
                        Icon(
                            Icons.Rounded.PlayArrow,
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
