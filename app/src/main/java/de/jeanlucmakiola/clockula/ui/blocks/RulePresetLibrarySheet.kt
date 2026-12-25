package de.jeanlucmakiola.clockula.ui.blocks

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import de.jeanlucmakiola.clockula.R
import de.jeanlucmakiola.clockula.domain.repeat.GlobalPresetId
import de.jeanlucmakiola.clockula.domain.repeat.RepeatPresetId
import de.jeanlucmakiola.clockula.ui.common.AdaptiveFullScreenPicker
import de.jeanlucmakiola.clockula.ui.common.AdaptiveGroupCard
import de.jeanlucmakiola.clockula.ui.common.AdaptiveRow
import de.jeanlucmakiola.floret.components.Position

/** 内置一键示范积木模板库（单闹钟重复规则）。 */
@Composable
internal fun SingleRulePresetSheet(
    onPick: (RepeatPresetId) -> Unit,
    onDismiss: () -> Unit,
) {
    AdaptiveFullScreenPicker(
        title = stringResource(R.string.block_presets_title),
        onDismiss = onDismiss,
    ) {
        AdaptiveGroupCard {
            RepeatPresetId.entries.forEach { preset ->
                val (titleRes, summaryRes) = singlePresetLabels(preset)
                AdaptiveRow(
                    title = stringResource(titleRes),
                    summary = stringResource(summaryRes),
                    position = Position.Middle,
                    showArrow = true,
                    onClick = {
                        onPick(preset)
                        onDismiss()
                    },
                )
            }
        }
        Spacer(Modifier.height(16.dp))
    }
}

/** 内置一键示范积木模板库（全局闹钟规则）。 */
@Composable
internal fun GlobalRulePresetSheet(
    onPick: (GlobalPresetId, String) -> Unit,
    onDismiss: () -> Unit,
) {
    AdaptiveFullScreenPicker(
        title = stringResource(R.string.block_presets_title),
        onDismiss = onDismiss,
    ) {
        AdaptiveGroupCard {
            GlobalPresetId.entries.forEach { preset ->
                val (titleRes, summaryRes) = globalPresetLabels(preset)
                val title = stringResource(titleRes)
                AdaptiveRow(
                    title = title,
                    summary = stringResource(summaryRes),
                    position = Position.Middle,
                    showArrow = true,
                    onClick = {
                        onPick(preset, title)
                        onDismiss()
                    },
                )
            }
        }
        Spacer(Modifier.height(16.dp))
    }
}

private fun singlePresetLabels(id: RepeatPresetId): Pair<Int, Int> = when (id) {
    RepeatPresetId.LAST_WORKDAY -> R.string.preset_last_workday_title to R.string.preset_last_workday_summary
    RepeatPresetId.LAST_REST_DAY -> R.string.preset_last_rest_day_title to R.string.preset_last_rest_day_summary
    RepeatPresetId.SIXTH_CONSECUTIVE_WORKDAY -> R.string.preset_sixth_workday_title to R.string.preset_sixth_workday_summary
    RepeatPresetId.LAST_WORKDAY_OF_MONTH -> R.string.preset_last_month_workday_title to R.string.preset_last_month_workday_summary
    RepeatPresetId.FIRST_WORKDAY_OF_MONTH -> R.string.preset_first_month_workday_title to R.string.preset_first_month_workday_summary
    RepeatPresetId.WORKDAY_WEDNESDAY -> R.string.preset_workday_wed_title to R.string.preset_workday_wed_summary
    RepeatPresetId.ALTERNATING_WEEKS_BIG_SMALL -> R.string.preset_big_small_title to R.string.preset_big_small_summary
    RepeatPresetId.DAY_BEFORE_HOLIDAY -> R.string.preset_day_before_holiday_title to R.string.preset_day_before_holiday_summary
    RepeatPresetId.LUNAR_FIRST_AND_FIFTEENTH -> R.string.preset_lunar_1_15_title to R.string.preset_lunar_1_15_summary
}

private fun globalPresetLabels(id: GlobalPresetId): Pair<Int, Int> = when (id) {
    GlobalPresetId.LAST_REST_DAY_DELAY_30_MATH ->
        R.string.global_preset_rest_delay_title to R.string.global_preset_rest_delay_summary
    GlobalPresetId.MAKEUP_WORKDAY_EARLY_10_RAMP ->
        R.string.global_preset_makeup_early_title to R.string.global_preset_makeup_early_summary
    GlobalPresetId.SKIP_WORK_ALARMS_ON_HOLIDAY ->
        R.string.global_preset_skip_work_title to R.string.global_preset_skip_work_summary
}
