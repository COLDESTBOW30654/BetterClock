package de.jeanlucmakiola.clockula.ui.timers

import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material3.AssistChip
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.InputChip
import androidx.compose.material3.InputChipDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import de.jeanlucmakiola.clockula.R
import de.jeanlucmakiola.clockula.domain.format.ClockFormat
import de.jeanlucmakiola.clockula.domain.timer.TimerDurationEntry
import de.jeanlucmakiola.floret.components.GroupedListInset
import de.jeanlucmakiola.floret.identity.animateContentSizeMotion
import kotlin.time.Duration

/**
 * Setting a timer: the readout of what has been typed, the preset chips, the
 * keypad and one Start. The most common action in the app must not cost four
 * steps, so the same panel is hosted in a bottom sheet over a non-empty list
 * and *inline* on an empty one — where it is the empty state, and there is no
 * "no timers yet" card to look at and then dismiss (D23).
 *
 * The panel holds no state: [entry] and its two callbacks live in the caller as
 * `rememberSaveable`, so the typed digits survive rotation *and* process death.
 */
@Composable
internal fun TimerSetupPanel(
    entry: TimerDurationEntry,
    presets: List<Duration>,
    onDigit: (Char) -> Unit,
    onBackspace: () -> Unit,
    onPreset: (Duration) -> Unit,
    onSavePreset: (Duration) -> Unit,
    onRemovePreset: (Duration) -> Unit,
    onStart: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Column(
        modifier = modifier.fillMaxWidth(),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        Readout(entry = entry)

        PresetChips(
            entry = entry,
            presets = presets,
            onPreset = onPreset,
            onSavePreset = onSavePreset,
            onRemovePreset = onRemovePreset,
        )

        TimerKeypad(onDigit = onDigit, onBackspace = onBackspace)

        Button(
            onClick = onStart,
            // Nothing outside 1 s…24 h is startable, which is `ClockPrefs`' own
            // clamp — so nothing the user can choose is clamped away on the next
            // read (M5 D16).
            enabled = entry.canStart,
        ) {
            Text(stringResource(R.string.timers_setup_start))
        }
    }
}

/**
 * `displayMedium`, a plain scale role: the app-wide big-readout ramp is settled
 * against a working stopwatch in M7, not guessed at here (D28).
 */
@Composable
private fun Readout(entry: TimerDurationEntry, modifier: Modifier = Modifier) {
    Column(
        modifier = modifier.animateContentSizeMotion(),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Text(
            text = entry.display,
            style = MaterialTheme.typography.displayMedium,
            color = if (entry.isEmpty) {
                MaterialTheme.colorScheme.onSurfaceVariant
            } else {
                MaterialTheme.colorScheme.onSurface
            },
        )
        if (!entry.isEmpty && !entry.canStart) {
            Text(
                text = stringResource(R.string.timers_setup_range_hint),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}

/**
 * The whole preset-management surface: tap to fill the readout, the chip's own
 * trailing icon to remove, and a Save chip when the typed duration is not
 * already one. A presets *screen* is M10's if anyone wants one (D13).
 *
 * `InputChip` rather than `AssistChip`, which is where the plan's D29 landed:
 * a preset **is** a user-supplied value, which is the case `InputChip` and its
 * `trailingIcon` slot exist for. The plan asked for a long-press instead, and
 * that cannot be built over a Material chip without hand-rolling one — the
 * chip's own `clickable` consumes the gesture before any wrapper sees it — and
 * a long-press with no affordance is undiscoverable either way.
 */
@Composable
private fun PresetChips(
    entry: TimerDurationEntry,
    presets: List<Duration>,
    onPreset: (Duration) -> Unit,
    onSavePreset: (Duration) -> Unit,
    onRemovePreset: (Duration) -> Unit,
    modifier: Modifier = Modifier,
) {
    val typed = entry.duration
    val canSave = entry.canStart && typed !in presets
    if (presets.isEmpty() && !canSave) return

    val remove = stringResource(R.string.timers_preset_remove)
    Column(
        modifier = modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        Text(
            text = stringResource(R.string.timers_presets),
            style = MaterialTheme.typography.titleSmall,
            color = MaterialTheme.colorScheme.primary,
            modifier = Modifier.padding(horizontal = GroupedListInset),
        )
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState())
                .padding(horizontal = GroupedListInset),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            presets.forEach { preset ->
                InputChip(
                    selected = preset == typed,
                    onClick = { onPreset(preset) },
                    label = { Text(ClockFormat.countdown(preset)) },
                    trailingIcon = {
                        // An `IconButton`, not a `clickable` icon: removing a
                        // preset is destructive and it sits inside the chip's own
                        // click area, so it needs the platform's 48 dp minimum
                        // target and the Button role rather than a 24 dp square.
                        // The chip grows to that height with it, which is the
                        // right direction for a target the user must be able to
                        // hit — or miss — deliberately.
                        IconButton(onClick = { onRemovePreset(preset) }) {
                            Icon(
                                imageVector = Icons.Rounded.Close,
                                contentDescription = remove,
                                modifier = Modifier.size(InputChipDefaults.AvatarSize),
                            )
                        }
                    },
                )
            }
            if (canSave) {
                AssistChip(
                    onClick = { onSavePreset(typed) },
                    label = { Text(stringResource(R.string.timers_preset_save)) },
                )
            }
        }
    }
}
