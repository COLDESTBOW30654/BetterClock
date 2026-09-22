package de.jeanlucmakiola.clockula.ui.worldclock

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Public
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import de.jeanlucmakiola.clockula.R
import de.jeanlucmakiola.floret.components.FullScreenPicker
import de.jeanlucmakiola.floret.components.GroupedListInset
import de.jeanlucmakiola.floret.components.GroupedRow
import de.jeanlucmakiola.floret.components.InlineTextField
import de.jeanlucmakiola.floret.components.SelectedCheck
import de.jeanlucmakiola.floret.components.positionOf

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
    val title = when (state.mode) {
        ZonePickerMode.ADD -> stringResource(R.string.zone_picker_add_title)
        ZonePickerMode.HOME -> stringResource(R.string.zone_picker_home_title)
    }

    FullScreenPicker(title = title, onDismiss = onDismiss, scrollable = false) {
        ZoneSearchField(
            query = state.query,
            onQueryChange = onQueryChange,
            modifier = Modifier.padding(horizontal = GroupedListInset, vertical = 8.dp),
        )
        when {
            state.loading -> Box(
                modifier = Modifier.fillMaxSize(),
                contentAlignment = Alignment.TopCenter,
            ) {
                CircularProgressIndicator(modifier = Modifier.padding(GroupedListInset))
            }

            state.rows.isEmpty() -> Text(
                text = stringResource(R.string.zone_picker_no_results, state.query.trim()),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(horizontal = GroupedListInset, vertical = 16.dp),
            )

            else -> LazyColumn(
                modifier = Modifier.fillMaxSize(),
                contentPadding = PaddingValues(bottom = 24.dp),
            ) {
                zoneRows(state.rows, onPickZone, onPickDeviceZone)
            }
        }
    }
}

private fun LazyListScope.zoneRows(
    rows: List<ZonePickerRow>,
    onPickZone: (String) -> Unit,
    onPickDeviceZone: () -> Unit,
) {
    rows.forEachIndexed { index, row ->
        when (row) {
            is ZonePickerRow.DeviceZone -> item(key = "device-zone") {
                GroupedRow(
                    title = stringResource(R.string.zone_picker_device_zone),
                    summary = row.city,
                    position = positionOf(index, rows.size),
                    selected = row.selected,
                    leading = {
                        Icon(
                            imageVector = Icons.Rounded.Public,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    },
                    trailing = if (row.selected) {
                        { SelectedCheck() }
                    } else {
                        null
                    },
                    onClick = onPickDeviceZone,
                )
            }

            is ZonePickerRow.Zone -> item(key = row.zoneId) {
                GroupedRow(
                    title = row.city,
                    // The zone id when ICU has no country: an id is at least
                    // true, and a blank second line reads as a bug.
                    summary = row.country ?: row.zoneId,
                    position = positionOf(index, rows.size),
                    selected = row.selected,
                    trailing = {
                        Row(
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Text(
                                text = row.gmt,
                                style = MaterialTheme.typography.labelLarge,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                            if (row.selected) SelectedCheck()
                        }
                    },
                    onClick = { onPickZone(row.zoneId) },
                )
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
    val placeholder = stringResource(R.string.zone_picker_search)
    Surface(
        color = MaterialTheme.colorScheme.surfaceContainerHighest,
        shape = CircleShape,
        modifier = modifier.fillMaxWidth(),
    ) {
        Row(
            modifier = Modifier.padding(start = 20.dp, end = 8.dp),
            horizontalArrangement = Arrangement.spacedBy(12.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Icon(
                imageVector = Icons.Rounded.Search,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.onSurfaceVariant,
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
                    textStyle = MaterialTheme.typography.bodyLarge,
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(vertical = 14.dp),
                )
            }
            if (query.isNotEmpty()) {
                IconButton(onClick = { onQueryChange("") }) {
                    Icon(
                        imageVector = Icons.Rounded.Close,
                        contentDescription = stringResource(R.string.zone_picker_search_clear),
                    )
                }
            }
        }
    }
}
