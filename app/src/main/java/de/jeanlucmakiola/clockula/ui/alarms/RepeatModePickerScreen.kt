package de.jeanlucmakiola.clockula.ui.alarms

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import de.jeanlucmakiola.clockula.R
import de.jeanlucmakiola.clockula.domain.RepeatDays
import de.jeanlucmakiola.clockula.domain.repeat.RepeatRule
import de.jeanlucmakiola.clockula.domain.repeat.RepeatRuleValidator
import de.jeanlucmakiola.clockula.domain.repeat.RepeatTemplate
import de.jeanlucmakiola.clockula.domain.theme.DesignStyle
import de.jeanlucmakiola.clockula.ui.common.AdaptiveDialog
import de.jeanlucmakiola.clockula.ui.common.AdaptiveGroupCard
import de.jeanlucmakiola.clockula.ui.common.AdaptiveIcon
import de.jeanlucmakiola.clockula.ui.common.AdaptiveIconButton
import de.jeanlucmakiola.clockula.ui.common.AdaptiveRow
import de.jeanlucmakiola.clockula.ui.common.AdaptiveSectionHeader
import de.jeanlucmakiola.clockula.ui.common.AdaptiveSubScaffold
import de.jeanlucmakiola.clockula.ui.common.AdaptiveSurface
import de.jeanlucmakiola.clockula.ui.common.AdaptiveText
import de.jeanlucmakiola.clockula.ui.common.AdaptiveTextButton
import de.jeanlucmakiola.clockula.ui.common.AdaptiveTextField
import de.jeanlucmakiola.clockula.ui.common.AppIcons
import de.jeanlucmakiola.clockula.ui.common.MiuixHorizontalInset
import de.jeanlucmakiola.clockula.ui.shell.LocalLivePillInset
import de.jeanlucmakiola.clockula.ui.theme.LocalDesignStyle
import de.jeanlucmakiola.floret.components.GroupedListInset
import de.jeanlucmakiola.floret.components.Position
import de.jeanlucmakiola.floret.components.positionOf
import top.yukonga.miuix.kmp.theme.MiuixTheme

private enum class RepeatPresetKey {
    ONCE, EVERY_DAY, WEEKDAYS, WEEKENDS, SMART_WORKDAY, SMART_REST_DAY, CUSTOM_WEEKLY, BETTER_CUSTOM,
}

@Composable
fun RepeatModePickerScreen(
    onBack: () -> Unit,
    onOpenBlockEditor: () -> Unit,
    onOpenHolidays: () -> Unit,
    onOpenGlobalRules: () -> Unit = {},
    modifier: Modifier = Modifier,
    viewModel: RepeatModePickerViewModel = hiltViewModel(),
) {
    val isMiuix = LocalDesignStyle.current == DesignStyle.MIUIX
    val state by viewModel.state.collectAsStateWithLifecycle()
    var renaming by remember { mutableStateOf<RepeatTemplate?>(null) }
    var renameText by remember { mutableStateOf("") }

    LaunchedEffect(state) {
        if (state is RepeatModePickerUiState.Gone) onBack()
    }

    AdaptiveSubScaffold(
        title = stringResource(R.string.editor_repeat_mode_title),
        onBack = onBack,
        modifier = modifier,
        predictiveBack = true,
    ) {
        val loaded = state as? RepeatModePickerUiState.Loaded ?: return@AdaptiveSubScaffold
        val activeKey = activePresetOf(loaded.currentRule)
        val primaryTint = if (isMiuix) MiuixTheme.colorScheme.primary else MaterialTheme.colorScheme.primary

        val holidaySummary = if (loaded.holidayYears.isEmpty()) {
            stringResource(R.string.repeat_mode_holiday_entry_empty)
        } else {
            stringResource(R.string.repeat_mode_holiday_entry_summary, loaded.holidayYears.sorted().joinToString(", "))
        }
        AdaptiveGroupCard {
            AdaptiveRow(
                title = stringResource(R.string.repeat_mode_holiday_entry),
                summary = holidaySummary,
                leading = {
                    Box(Modifier.padding(end = 12.dp)) {
                        AdaptiveIcon(
                            imageVector = AppIcons.calendarMonth(),
                            contentDescription = null,
                            tint = primaryTint,
                        )
                    }
                },
                showArrow = true,
                position = Position.Top,
                onClick = onOpenHolidays,
            )
            AdaptiveRow(
                title = stringResource(R.string.global_rules_title),
                summary = stringResource(R.string.settings_global_rules_summary),
                leading = {
                    Box(Modifier.padding(end = 12.dp)) {
                        AdaptiveIcon(
                            imageVector = AppIcons.ruleBlocks(),
                            contentDescription = null,
                            tint = primaryTint,
                        )
                    }
                },
                showArrow = true,
                position = Position.Bottom,
                onClick = onOpenGlobalRules,
            )
        }

        Spacer(Modifier.height(8.dp))
        AdaptiveSectionHeader(stringResource(R.string.editor_repeat_mode_title))
        val items = listOf(
            Triple(RepeatPresetKey.ONCE, R.string.alarm_repeat_once, R.string.repeat_mode_once_desc),
            Triple(RepeatPresetKey.EVERY_DAY, R.string.alarm_repeat_every_day, R.string.repeat_mode_every_day_desc),
            Triple(RepeatPresetKey.WEEKDAYS, R.string.alarm_repeat_weekdays, R.string.repeat_mode_weekdays_desc),
            Triple(RepeatPresetKey.WEEKENDS, R.string.alarm_repeat_weekends, R.string.repeat_mode_weekends_desc),
            Triple(RepeatPresetKey.SMART_WORKDAY, R.string.alarm_repeat_smart_workday, R.string.repeat_mode_smart_workday_desc),
            Triple(RepeatPresetKey.SMART_REST_DAY, R.string.alarm_repeat_smart_rest_day, R.string.repeat_mode_smart_rest_day_desc),
            Triple(RepeatPresetKey.CUSTOM_WEEKLY, R.string.repeat_mode_custom_weekly_title, R.string.repeat_mode_custom_weekly_desc),
            Triple(RepeatPresetKey.BETTER_CUSTOM, R.string.repeat_mode_better_custom_title, R.string.repeat_mode_better_custom_desc),
        )
        AdaptiveGroupCard {
            items.forEachIndexed { index, (key, titleRes, descRes) ->
                val selected = key == activeKey
                AdaptiveRow(
                    title = stringResource(titleRes),
                    summary = stringResource(descRes),
                    position = positionOf(index, items.size),
                    showArrow = key == RepeatPresetKey.BETTER_CUSTOM,
                    trailing = {
                        if (selected) {
                            AdaptiveIcon(
                                imageVector = AppIcons.check(),
                                contentDescription = null,
                                tint = primaryTint,
                            )
                        }
                    },
                    onClick = {
                        when (key) {
                            RepeatPresetKey.ONCE -> {
                                viewModel.onSelectRule(RepeatRule.Once)
                                onBack()
                            }
                            RepeatPresetKey.EVERY_DAY -> {
                                viewModel.onSelectRule(RepeatRule.Weekly(RepeatDays.EVERY_DAY))
                                onBack()
                            }
                            RepeatPresetKey.WEEKDAYS -> {
                                viewModel.onSelectRule(RepeatRule.Weekly(RepeatDays.WEEKDAYS))
                                onBack()
                            }
                            RepeatPresetKey.WEEKENDS -> {
                                viewModel.onSelectRule(RepeatRule.Weekly(RepeatDays.WEEKENDS))
                                onBack()
                            }
                            RepeatPresetKey.SMART_WORKDAY -> {
                                viewModel.onSelectRule(RepeatRule.SmartWorkday)
                                onBack()
                            }
                            RepeatPresetKey.SMART_REST_DAY -> {
                                viewModel.onSelectRule(RepeatRule.SmartRestDay)
                                onBack()
                            }
                            RepeatPresetKey.CUSTOM_WEEKLY -> {
                                if (loaded.currentRule !is RepeatRule.Weekly || !loaded.currentRule.days.isRepeating) {
                                    viewModel.onSelectRule(RepeatRule.Weekly(RepeatDays.WEEKDAYS))
                                }
                                onBack()
                            }
                            RepeatPresetKey.BETTER_CUSTOM -> onOpenBlockEditor()
                        }
                    },
                )
            }
        }

        Spacer(Modifier.height(8.dp))
        AdaptiveSectionHeader(stringResource(R.string.repeat_mode_templates_title))
        if (loaded.templates.isEmpty()) {
            AdaptiveSurface(
                position = Position.Alone,
                modifier = Modifier.padding(horizontal = if (isMiuix) MiuixHorizontalInset else GroupedListInset),
                insideMargin = PaddingValues(horizontal = 20.dp, vertical = 16.dp),
            ) {
                AdaptiveText(
                    text = stringResource(R.string.repeat_mode_templates_empty),
                    style = if (isMiuix) MiuixTheme.textStyles.body2 else MaterialTheme.typography.bodyMedium,
                    color = if (isMiuix) MiuixTheme.colorScheme.onSurfaceVariantSummary else MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = if (isMiuix) Modifier else Modifier.padding(horizontal = 20.dp, vertical = 16.dp),
                )
            }
        } else {
            AdaptiveGroupCard {
                loaded.templates.forEachIndexed { index, template ->
                    val count = RepeatRuleValidator.countNodes(template.root)
                    AdaptiveRow(
                        title = template.name,
                        summary = stringResource(R.string.alarm_repeat_custom_rule, count) +
                            " · " + stringResource(R.string.repeat_mode_template_apply_hint),
                        position = positionOf(index, loaded.templates.size),
                        trailing = {
                            Row(horizontalArrangement = Arrangement.spacedBy(2.dp)) {
                                AdaptiveIconButton(
                                    onClick = {
                                        renaming = template
                                        renameText = template.name
                                    },
                                ) {
                                    AdaptiveIcon(
                                        AppIcons.edit(),
                                        contentDescription = stringResource(R.string.repeat_mode_template_rename),
                                    )
                                }
                                AdaptiveIconButton(onClick = { viewModel.onDeleteTemplate(template.id) }) {
                                    AdaptiveIcon(
                                        AppIcons.delete(),
                                        contentDescription = stringResource(R.string.repeat_mode_template_delete),
                                    )
                                }
                            }
                        },
                        onClick = {
                            viewModel.onApplyTemplate(template)
                            onBack()
                        },
                    )
                }
            }
        }

        Spacer(Modifier.height(LocalLivePillInset.current + 16.dp))
    }

    renaming?.let { target ->
        AdaptiveDialog(
            show = true,
            title = stringResource(R.string.repeat_mode_template_rename),
            onDismissRequest = { renaming = null },
            confirmButton = {
                AdaptiveTextButton(
                    text = stringResource(android.R.string.ok),
                    primary = true,
                    onClick = {
                        viewModel.onRenameTemplate(target, renameText)
                        renaming = null
                    },
                )
            },
            dismissButton = {
                AdaptiveTextButton(
                    text = stringResource(android.R.string.cancel),
                    onClick = { renaming = null },
                )
            },
            content = {
                AdaptiveTextField(
                    value = renameText,
                    onValueChange = { renameText = it },
                    label = stringResource(R.string.repeat_mode_template_name_label),
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                )
            },
        )
    }
}

private fun activePresetOf(rule: RepeatRule): RepeatPresetKey = when (rule) {
    RepeatRule.Once -> RepeatPresetKey.ONCE
    RepeatRule.SmartWorkday -> RepeatPresetKey.SMART_WORKDAY
    RepeatRule.SmartRestDay -> RepeatPresetKey.SMART_REST_DAY
    is RepeatRule.Custom -> RepeatPresetKey.BETTER_CUSTOM
    is RepeatRule.Weekly -> when (rule.days.mask) {
        RepeatDays.NONE.mask -> RepeatPresetKey.ONCE
        RepeatDays.EVERY_DAY.mask -> RepeatPresetKey.EVERY_DAY
        RepeatDays.WEEKDAYS.mask -> RepeatPresetKey.WEEKDAYS
        RepeatDays.WEEKENDS.mask -> RepeatPresetKey.WEEKENDS
        else -> RepeatPresetKey.CUSTOM_WEEKLY
    }
}
