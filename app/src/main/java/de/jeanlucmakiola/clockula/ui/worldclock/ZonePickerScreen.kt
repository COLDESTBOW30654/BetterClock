package de.jeanlucmakiola.clockula.ui.worldclock

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import com.kyant.shapes.Capsule
import de.jeanlucmakiola.clockula.R
import de.jeanlucmakiola.clockula.domain.theme.DesignStyle
import de.jeanlucmakiola.clockula.ui.common.AdaptiveBusyIndicator
import de.jeanlucmakiola.clockula.ui.common.AdaptiveFullScreenPicker
import de.jeanlucmakiola.clockula.ui.common.AdaptiveGroupCard
import de.jeanlucmakiola.clockula.ui.common.AdaptiveIcon
import de.jeanlucmakiola.clockula.ui.common.AdaptiveIconButton
import de.jeanlucmakiola.clockula.ui.common.AdaptiveRow
import de.jeanlucmakiola.clockula.ui.common.AdaptiveText
import de.jeanlucmakiola.clockula.ui.common.AppIcons
import de.jeanlucmakiola.clockula.ui.common.MiuixHorizontalInset
import de.jeanlucmakiola.clockula.ui.theme.LocalDesignStyle
import de.jeanlucmakiola.floret.components.GroupedListInset
import de.jeanlucmakiola.floret.components.InlineTextField
import de.jeanlucmakiola.floret.components.SelectedCheck
import de.jeanlucmakiola.floret.components.positionOf
import top.yukonga.miuix.kmp.theme.MiuixTheme

/**
 * The zone picker: `FullScreenPicker(scrollable = false)` over a `LazyColumn`,
 * M5's ringtone-picker precedent and for the same reason — the catalog is ~450
 * rows (D15).
 *
 * The search field is the family's idiom, not a Material outlined field: the
 * kit's `InlineTextField` inside a tonal `Surface` at `CircleShape`, which is
 * M3's search-field shape. It is deliberately **not** auto-focused: opening the
 * keyboard on arrival hides most of the list, and the list is already sorted by
 * city.
 *
 * No long zone name and no live time: 450 long names is real ICU work for a
 * list the user scrolls past, and a ticking picker is a ticking picker. A zone
 * already on the tab carries a check and **stays selectable** — `add` is
 * idempotent, so tapping it simply closes on the row the user already has.
 */
@Composable
internal fun ZonePickerScreen(
    state: ZonePickerUiState,
    onQueryChange: (String) -> Unit,
    onPickZone: (String) -> Unit,
    onPickDeviceZone: () -> Unit,
    onDismiss: () -> Unit,
) {
    val isMiuix = LocalDesignStyle.current == DesignStyle.MIUIX
    val title = when (state.mode) {
        ZonePickerMode.ADD -> stringResource(R.string.zone_picker_add_title)
        ZonePickerMode.HOME -> stringResource(R.string.zone_picker_home_title)
    }

    AdaptiveFullScreenPicker(title = title, onDismiss = onDismiss, scrollable = false) {
        ZoneSearchField(
            query = state.query,
            onQueryChange = onQueryChange,
            modifier = Modifier.padding(
                horizontal = if (isMiuix) MiuixHorizontalInset else GroupedListInset,
                vertical = 8.dp,
            ),
        )
        when {
            state.loading -> Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = 240.dp),
                contentAlignment = Alignment.TopCenter,
            ) {
                AdaptiveBusyIndicator(modifier = Modifier.padding(GroupedListInset))
            }

            state.rows.isEmpty() -> AdaptiveText(
                text = stringResource(R.string.zone_picker_no_results, state.query.trim()),
                style = if (isMiuix) MiuixTheme.textStyles.body2 else MaterialTheme.typography.bodyMedium,
                color = if (isMiuix) MiuixTheme.colorScheme.onSurfaceVariantSummary else MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = if (isMiuix) MiuixHorizontalInset else GroupedListInset, vertical = 16.dp),
            )

            else -> {
                val listModifier = if (isMiuix) {
                    Modifier
                        .fillMaxWidth()
                        .heightIn(max = 520.dp)
                } else {
                    Modifier.fillMaxSize()
                }
                LazyColumn(
                    modifier = listModifier,
                    contentPadding = PaddingValues(bottom = 24.dp),
                ) {
                    zoneRows(state.rows, isMiuix, onPickZone, onPickDeviceZone)
                }
            }
        }
    }
}

private fun LazyListScope.zoneRows(
    rows: List<ZonePickerRow>,
    isMiuix: Boolean,
    onPickZone: (String) -> Unit,
    onPickDeviceZone: () -> Unit,
) {
    rows.forEachIndexed { index, row ->
        when (row) {
            is ZonePickerRow.DeviceZone -> item(key = "device-zone") {
                val rowContent: @Composable () -> Unit = {
                    AdaptiveRow(
                        title = stringResource(R.string.zone_picker_device_zone),
                        summary = row.city,
                        position = positionOf(index, rows.size),
                        leading = {
                            AdaptiveIcon(
                                imageVector = AppIcons.worldClockSettings(),
                                contentDescription = null,
                                tint = if (isMiuix) MiuixTheme.colorScheme.onSurfaceVariantSummary else MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        },
                        trailing = if (row.selected) {
                            {
                                if (isMiuix) {
                                    AdaptiveIcon(
                                        imageVector = AppIcons.check(),
                                        contentDescription = null,
                                        tint = MiuixTheme.colorScheme.primary,
                                    )
                                } else {
                                    SelectedCheck()
                                }
                            }
                        } else {
                            null
                        },
                        onClick = onPickDeviceZone,
                    )
                }
                if (isMiuix) {
                    Box(modifier = Modifier.padding(bottom = 8.dp)) {
                        AdaptiveGroupCard { rowContent() }
                    }
                } else {
                    rowContent()
                }
            }

            is ZonePickerRow.Zone -> item(key = row.zoneId) {
                val rowContent: @Composable () -> Unit = {
                    AdaptiveRow(
                        title = row.city,
                        // The zone id when ICU has no country: an id is at least
                        // true, and a blank second line reads as a bug.
                        summary = row.country ?: row.zoneId,
                        position = positionOf(index, rows.size),
                        trailing = {
                            Row(
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                AdaptiveText(
                                    text = row.gmt,
                                    style = if (isMiuix) MiuixTheme.textStyles.footnote1 else MaterialTheme.typography.labelLarge,
                                    color = if (isMiuix) MiuixTheme.colorScheme.onSurfaceVariantSummary else MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                                if (row.selected) {
                                    if (isMiuix) {
                                        AdaptiveIcon(
                                            imageVector = AppIcons.check(),
                                            contentDescription = null,
                                            tint = MiuixTheme.colorScheme.primary,
                                        )
                                    } else {
                                        SelectedCheck()
                                    }
                                }
                            }
                        },
                        onClick = { onPickZone(row.zoneId) },
                    )
                }
                if (isMiuix) {
                    Box(modifier = Modifier.padding(bottom = 2.dp)) {
                        AdaptiveGroupCard { rowContent() }
                    }
                } else {
                    rowContent()
                }
            }
        }
    }
}

@Composable
private fun ZoneSearchField(
    query: String,
    onQueryChange: (String) -> Unit,
    modifier: Modifier = Modifier,
) {
    val isMiuix = LocalDesignStyle.current == DesignStyle.MIUIX
    val placeholder = stringResource(R.string.zone_picker_search)
    val iconTint = if (isMiuix) MiuixTheme.colorScheme.onSurfaceVariantSummary else MaterialTheme.colorScheme.onSurfaceVariant
    Surface(
        color = if (isMiuix) MiuixTheme.colorScheme.surfaceContainer else MaterialTheme.colorScheme.surfaceContainerHighest,
        shape = if (isMiuix) Capsule() else CircleShape,
        modifier = modifier.fillMaxWidth(),
    ) {
        Row(
            modifier = Modifier.padding(start = 20.dp, end = 8.dp),
            horizontalArrangement = Arrangement.spacedBy(12.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            AdaptiveIcon(
                imageVector = AppIcons.search(),
                contentDescription = null,
                tint = iconTint,
            )
            Box(
                // Merged so the placeholder names the field for a screen
                // reader: a borderless input with no label is otherwise an
                // unnamed edit box.
                modifier = Modifier
                    .weight(1f)
                    .semantics(mergeDescendants = true) {},
            ) {
                InlineTextField(
                    value = query,
                    onValueChange = onQueryChange,
                    placeholder = placeholder,
                    textStyle = (if (isMiuix) MiuixTheme.textStyles.body1 else MaterialTheme.typography.bodyLarge).copy(
                        color = if (isMiuix) MiuixTheme.colorScheme.onSurface else MaterialTheme.colorScheme.onSurface,
                    ),
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(vertical = 14.dp),
                )
            }
            if (query.isNotEmpty()) {
                AdaptiveIconButton(onClick = { onQueryChange("") }) {
                    AdaptiveIcon(
                        imageVector = AppIcons.close(),
                        contentDescription = stringResource(R.string.zone_picker_search_clear),
                        tint = iconTint,
                    )
                }
            }
        }
    }
}
