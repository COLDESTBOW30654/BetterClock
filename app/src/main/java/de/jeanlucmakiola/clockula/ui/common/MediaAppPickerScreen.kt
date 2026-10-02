package de.jeanlucmakiola.clockula.ui.common

import androidx.activity.compose.LocalActivity
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowRight
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import de.jeanlucmakiola.clockula.R
import de.jeanlucmakiola.clockula.domain.MediaApp
import de.jeanlucmakiola.clockula.domain.MediaEntry
import de.jeanlucmakiola.floret.components.FullScreenPicker
import de.jeanlucmakiola.floret.components.GroupedListInset
import de.jeanlucmakiola.floret.components.GroupedRow
import de.jeanlucmakiola.floret.components.positionOf

/**
 * The "Choose from a music app…" picker, opened over [RingtonePickerScreen]:
 * the apps that share a library, then that app's folders, down to a playable
 * item. Back goes up one level; at the app list it closes.
 *
 * [onChoose] receives a `MediaSources` URI, which the host stores exactly as it
 * stores any other sound.
 */
@Composable
internal fun MediaAppPickerScreen(
    onChoose: (String) -> Unit,
    onClose: () -> Unit,
    viewModel: MediaAppPickerViewModel = hiltViewModel(),
) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    val activity = LocalActivity.current
    LaunchedEffect(Unit) { viewModel.onOpen() }
    // However the picker leaves — back, a choice, or its host closing under
    // it — the app connection goes with it. A rotation is the one exit that
    // comes straight back, and it keeps the user's place.
    DisposableEffect(viewModel) {
        onDispose { if (activity?.isChangingConfigurations != true) viewModel.onClose() }
    }

    val close = {
        viewModel.onClose()
        onClose()
    }
    val back = { if (!viewModel.onBack()) close() }
    val choose = { entry: MediaEntry? ->
        val uri = viewModel.uriFor(entry)
        if (uri != null) {
            viewModel.onClose()
            onChoose(uri)
        }
    }

    FullScreenPicker(
        title = state.trail.lastOrNull()?.title?.ifBlank { null }
            ?: state.app?.label
            ?: stringResource(R.string.media_picker_title),
        // The dialog routes both system back and the bar's arrow here, so
        // either one goes up a level before it closes anything.
        onDismiss = back,
        scrollable = false,
    ) {
        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(vertical = 8.dp),
        ) {
            when {
                state.loading -> item {
                    CircularProgressIndicator(modifier = Modifier.padding(GroupedListInset))
                }
                state.app == null -> appRows(state.apps, viewModel::onAppChosen)
                state.refused -> item {
                    Hint(stringResource(R.string.media_picker_refused, state.app?.label.orEmpty()))
                }
                else -> libraryRows(
                    app = state.app!!,
                    atRoot = state.trail.isEmpty(),
                    entries = state.entries,
                    onOpen = viewModel::onFolderOpened,
                    onChoose = choose,
                )
            }
        }
    }
}

private fun LazyListScope.appRows(apps: List<MediaApp>, onAppChosen: (MediaApp) -> Unit) {
    item {
        Hint(
            stringResource(
                if (apps.isEmpty()) R.string.media_picker_no_apps else R.string.media_picker_explainer,
            ),
        )
    }
    itemsIndexed(apps, key = { _, app -> app.packageName + "/" + app.serviceClass }) { index, app ->
        GroupedRow(
            title = app.label,
            position = positionOf(index, apps.size),
            trailing = { Icon(Icons.AutoMirrored.Rounded.KeyboardArrowRight, contentDescription = null) },
            onClick = { onAppChosen(app) },
        )
    }
}

private fun LazyListScope.libraryRows(
    app: MediaApp,
    atRoot: Boolean,
    entries: List<MediaEntry>,
    onOpen: (MediaEntry) -> Unit,
    onChoose: (MediaEntry?) -> Unit,
) {
    // "Resume" belongs to the app, not to a folder: offered once, at its root.
    val resumeRows = if (atRoot) 1 else 0
    val rows = resumeRows + entries.size
    if (atRoot) {
        item(key = "resume") {
            GroupedRow(
                title = stringResource(R.string.media_picker_resume),
                summary = stringResource(R.string.media_picker_resume_summary, app.label),
                position = positionOf(0, rows),
                onClick = { onChoose(null) },
            )
        }
    }
    if (entries.isEmpty()) {
        item { Hint(stringResource(R.string.media_picker_empty)) }
    }
    itemsIndexed(entries, key = { _, entry -> "entry:" + entry.id }) { index, entry ->
        val title = entry.title.ifBlank { stringResource(R.string.ringtone_unknown) }
        GroupedRow(
            title = title,
            summary = entry.subtitle,
            position = positionOf(resumeRows + index, rows),
            trailing = when {
                // A playlist is often both: open it to pick a track, or take
                // the whole thing from here.
                entry.browsable && entry.playable -> {
                    {
                        IconButton(onClick = { onChoose(entry) }) {
                            Icon(
                                Icons.Rounded.Check,
                                contentDescription = stringResource(R.string.media_picker_use, title),
                            )
                        }
                    }
                }
                entry.browsable -> {
                    { Icon(Icons.AutoMirrored.Rounded.KeyboardArrowRight, contentDescription = null) }
                }
                else -> null
            },
            onClick = { if (entry.browsable) onOpen(entry) else onChoose(entry) },
        )
    }
}

@Composable
private fun Hint(text: String) {
    Text(
        text = text,
        style = MaterialTheme.typography.bodyMedium,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        modifier = Modifier.padding(horizontal = GroupedListInset, vertical = 8.dp),
    )
}
