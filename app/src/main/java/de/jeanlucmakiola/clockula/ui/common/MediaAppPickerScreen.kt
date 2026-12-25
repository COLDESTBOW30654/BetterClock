package de.jeanlucmakiola.clockula.ui.common

import androidx.activity.compose.LocalActivity
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.material3.MaterialTheme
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
import de.jeanlucmakiola.clockula.domain.theme.DesignStyle
import de.jeanlucmakiola.clockula.ui.theme.LocalDesignStyle
import de.jeanlucmakiola.floret.components.GroupedListInset
import de.jeanlucmakiola.floret.components.positionOf
import top.yukonga.miuix.kmp.theme.MiuixTheme

@Composable
internal fun MediaAppPickerScreen(
    onChoose: (String) -> Unit,
    onClose: () -> Unit,
    viewModel: MediaAppPickerViewModel = hiltViewModel(),
) {
    val isMiuix = LocalDesignStyle.current == DesignStyle.MIUIX
    val state by viewModel.state.collectAsStateWithLifecycle()
    val activity = LocalActivity.current
    LaunchedEffect(Unit) { viewModel.onOpen() }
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

    AdaptiveFullScreenPicker(
        title = state.trail.lastOrNull()?.title?.ifBlank { null }
            ?: state.app?.label
            ?: stringResource(R.string.media_picker_title),
        onDismiss = back,
        scrollable = false,
    ) {
        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(vertical = 8.dp),
        ) {
            when {
                state.loading -> item {
                    AdaptiveBusyIndicator(
                        modifier = Modifier.padding(if (isMiuix) MiuixHorizontalInset else GroupedListInset),
                    )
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
        AdaptiveRow(
            title = app.label,
            position = positionOf(index, apps.size),
            showArrow = true,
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
    val resumeRows = if (atRoot) 1 else 0
    val rows = resumeRows + entries.size
    if (atRoot) {
        item(key = "resume") {
            AdaptiveRow(
                title = stringResource(R.string.media_picker_resume),
                summary = stringResource(R.string.media_picker_resume_summary, app.label),
                position = positionOf(0, rows),
                showArrow = true,
                onClick = { onChoose(null) },
            )
        }
    }
    if (entries.isEmpty()) {
        item { Hint(stringResource(R.string.media_picker_empty)) }
    }
    itemsIndexed(entries, key = { _, entry -> "entry:" + entry.id }) { index, entry ->
        val title = entry.title.ifBlank { stringResource(R.string.ringtone_unknown) }
        AdaptiveRow(
            title = title,
            summary = entry.subtitle,
            position = positionOf(resumeRows + index, rows),
            showArrow = entry.browsable && !entry.playable,
            trailing = if (entry.browsable && entry.playable) {
                {
                    AdaptiveIconButton(onClick = { onChoose(entry) }) {
                        AdaptiveIcon(
                            AppIcons.check(),
                            contentDescription = stringResource(R.string.media_picker_use, title),
                        )
                    }
                }
            } else {
                null
            },
            onClick = { if (entry.browsable) onOpen(entry) else onChoose(entry) },
        )
    }
}

@Composable
private fun Hint(text: String) {
    val isMiuix = LocalDesignStyle.current == DesignStyle.MIUIX
    AdaptiveText(
        text = text,
        style = if (isMiuix) MiuixTheme.textStyles.body2 else MaterialTheme.typography.bodyMedium,
        color = if (isMiuix) MiuixTheme.colorScheme.onSurfaceVariantSummary else MaterialTheme.colorScheme.onSurfaceVariant,
        modifier = Modifier.padding(
            horizontal = if (isMiuix) MiuixHorizontalInset else GroupedListInset,
            vertical = 8.dp,
        ),
    )
}
