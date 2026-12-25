package de.jeanlucmakiola.clockula.domain.repeat

import de.jeanlucmakiola.clockula.domain.ClockLimits
import de.jeanlucmakiola.clockula.domain.ring.SilenceAfter

/**
 * 纯 JVM「总闹钟高级自定义」求值引擎：
 * - 若程序未启用或单闹钟关闭了 `useGlobalRules`，直接返回 [GlobalAlarmEffect.NONE]；
 * - 按语句顺序执行变量赋值、条件分支（`IfThenElse`）、动作覆盖与 `StopMatching`；
 * - 任一异常安全降级为无覆盖，绝不影响核心闹钟响铃。
 */
object GlobalAlarmEvaluator {

    fun evaluate(
        program: GlobalAlarmProgram?,
        context: AlarmEvaluationContext,
        captureTrace: Boolean = false,
    ): GlobalAlarmEffect {
        if (program == null || !program.enabled) return GlobalAlarmEffect.NONE
        val alarm = context.alarm
        if (alarm != null && !alarm.useGlobalRules) return GlobalAlarmEffect.NONE

        return runCatching {
            val state = RepeatRuleEvaluator.initEvalState(program.variables, trace = captureTrace)
            val acc = EffectAccumulator()
            executeStatements(
                statements = program.statements,
                context = context,
                state = state,
                acc = acc,
                activeRuleName = null,
                depth = 0,
                basePath = "0",
            )
            acc.build(
                trace = if (captureTrace) {
                    RuleEvalTrace(
                        entries = state.traceEntries.orEmpty(),
                        finalBoolVars = state.boolVars.toMap(),
                        finalNumberVars = state.numberVars.toMap(),
                        matchedRuleNames = acc.matchedRuleNames.distinct(),
                    )
                } else {
                    null
                },
            )
        }.getOrDefault(GlobalAlarmEffect.NONE)
    }

    private fun executeStatements(
        statements: List<GlobalStatement>,
        context: AlarmEvaluationContext,
        state: RepeatRuleEvaluator.EvalState,
        acc: EffectAccumulator,
        activeRuleName: String?,
        depth: Int,
        basePath: String,
    ) {
        if (depth > RepeatRuleLimits.MAX_DEPTH) return
        for ((idx, stmt) in statements.withIndex()) {
            if (acc.stopped) {
                state.traceEntries?.add(TraceNodeEntry(path = "$basePath.$idx", skipped = true, note = "STOPPED"))
                break
            }
            val path = "$basePath.$idx"
            when (stmt) {
                is GlobalStatement.SetBoolVar -> {
                    val value = RepeatRuleEvaluator.matchesCondition(stmt.value, context, state, depth + 1, "$path.v")
                    state.boolVars[stmt.name] = value
                    state.traceEntries?.add(TraceNodeEntry(path = path, boolResult = value, note = stmt.name))
                }
                is GlobalStatement.SetNumberVar -> {
                    val value = RepeatRuleEvaluator.evaluateNumber(stmt.value, context, state, depth + 1, "$path.v")
                    state.numberVars[stmt.name] = value
                    state.traceEntries?.add(TraceNodeEntry(path = path, numberResult = value, note = stmt.name))
                }
                is GlobalStatement.ChangeNumberVar -> {
                    val delta = RepeatRuleEvaluator.evaluateNumber(stmt.delta, context, state, depth + 1, "$path.d")
                    val current = state.numberVars[stmt.name] ?: 0
                    val next = (current.toLong() + delta.toLong())
                        .coerceIn(Int.MIN_VALUE.toLong(), Int.MAX_VALUE.toLong())
                        .toInt()
                    state.numberVars[stmt.name] = next
                    state.traceEntries?.add(TraceNodeEntry(path = path, numberResult = next, note = stmt.name))
                }
                is GlobalStatement.IfThenElse -> {
                    val matched = RepeatRuleEvaluator.matchesCondition(
                        condition = stmt.condition,
                        context = context,
                        state = state,
                        depth = depth + 1,
                        path = "$path.c",
                    )
                    val label = stmt.ruleName.ifBlank { activeRuleName }
                    state.traceEntries?.add(TraceNodeEntry(path = path, boolResult = matched, note = label))
                    if (matched) {
                        if (!label.isNullOrBlank()) acc.matchedRuleNames.add(label)
                        executeStatements(
                            statements = stmt.thenActions,
                            context = context,
                            state = state,
                            acc = acc,
                            activeRuleName = label,
                            depth = depth + 1,
                            basePath = "$path.t",
                        )
                    } else {
                        state.traceEntries?.add(TraceNodeEntry(path = "$path.t", skipped = true))
                        executeStatements(
                            statements = stmt.elseActions,
                            context = context,
                            state = state,
                            acc = acc,
                            activeRuleName = activeRuleName,
                            depth = depth + 1,
                            basePath = "$path.e",
                        )
                    }
                }
                is GlobalStatement.Action -> {
                    applyAction(stmt.effect, stmt.priority, activeRuleName, acc)
                    state.traceEntries?.add(TraceNodeEntry(path = path, boolResult = true, note = activeRuleName))
                }
            }
        }
    }

    private fun applyAction(
        effect: GlobalAction,
        priority: RulePriority,
        ruleName: String?,
        acc: EffectAccumulator,
    ) {
        when (effect) {
            GlobalAction.SkipToday -> acc.skipToday = true
            GlobalAction.MuteOnly -> acc.muteOnly = true
            is GlobalAction.ShiftMinutes -> {
                acc.shiftMinutes = (acc.shiftMinutes + effect.deltaMinutes)
                    .coerceIn(-RepeatRuleLimits.MAX_SHIFT_MINUTES, RepeatRuleLimits.MAX_SHIFT_MINUTES)
            }
            is GlobalAction.DisableUntilReenabled -> {
                acc.disableUntilReenabled = effect.reasonLabel.ifBlank { ruleName.orEmpty() }
            }
            is GlobalAction.OverrideLabel -> acc.labelOverride = PrioritizedOverride(effect.label, priority)
            is GlobalAction.OverrideVibrate -> acc.vibrateOverride = PrioritizedOverride(effect.enabled, priority)
            is GlobalAction.OverrideVolumeRamp ->
                acc.volumeRampSecondsOverride = PrioritizedOverride(
                    effect.seconds.coerceIn(ClockLimits.VOLUME_RAMP_SECONDS),
                    priority,
                )
            is GlobalAction.OverrideSnoozeMinutes ->
                acc.snoozeMinutesOverride = PrioritizedOverride(
                    effect.minutes.coerceIn(ClockLimits.SNOOZE_MINUTES),
                    priority,
                )
            is GlobalAction.OverrideSnoozeLimit ->
                acc.snoozeLimitOverride = PrioritizedOverride(
                    effect.limit.coerceIn(ClockLimits.SNOOZE_LIMIT),
                    priority,
                )
            is GlobalAction.OverrideDismissChallenge ->
                acc.dismissChallengeOverride = PrioritizedOverride(effect.challenge, priority)
            is GlobalAction.OverrideRingtone ->
                acc.ringtoneUriOverride = PrioritizedOverride(effect.uri?.takeIf(String::isNotBlank), priority)
            is GlobalAction.OverrideSilenceAfter ->
                acc.silenceAfterMinutesOverride = PrioritizedOverride(
                    SilenceAfter.sanitise(effect.minutes),
                    priority,
                )
            is GlobalAction.OverrideVolumeButtons ->
                acc.volumeButtonsOverride = PrioritizedOverride(effect.action, priority)
            GlobalAction.StopMatching -> acc.stopped = true
        }
    }

    private class EffectAccumulator {
        var skipToday: Boolean = false
        var muteOnly: Boolean = false
        var shiftMinutes: Int = 0
        var disableUntilReenabled: String? = null
        var labelOverride: PrioritizedOverride<String>? = null
        var vibrateOverride: PrioritizedOverride<Boolean>? = null
        var volumeRampSecondsOverride: PrioritizedOverride<Int>? = null
        var snoozeMinutesOverride: PrioritizedOverride<Int>? = null
        var snoozeLimitOverride: PrioritizedOverride<Int>? = null
        var dismissChallengeOverride: PrioritizedOverride<de.jeanlucmakiola.clockula.domain.DismissChallenge>? = null
        var ringtoneUriOverride: PrioritizedOverride<String?>? = null
        var silenceAfterMinutesOverride: PrioritizedOverride<Int>? = null
        var volumeButtonsOverride: PrioritizedOverride<de.jeanlucmakiola.clockula.domain.alarm.VolumeButtonAction>? = null
        var stopped: Boolean = false
        val matchedRuleNames: MutableList<String> = mutableListOf()

        fun build(trace: RuleEvalTrace?): GlobalAlarmEffect = GlobalAlarmEffect(
            skipToday = skipToday,
            muteOnly = muteOnly,
            shiftMinutes = shiftMinutes.coerceIn(-RepeatRuleLimits.MAX_SHIFT_MINUTES, RepeatRuleLimits.MAX_SHIFT_MINUTES),
            disableUntilReenabled = disableUntilReenabled,
            labelOverride = labelOverride,
            vibrateOverride = vibrateOverride,
            volumeRampSecondsOverride = volumeRampSecondsOverride,
            snoozeMinutesOverride = snoozeMinutesOverride,
            snoozeLimitOverride = snoozeLimitOverride,
            dismissChallengeOverride = dismissChallengeOverride,
            ringtoneUriOverride = ringtoneUriOverride,
            silenceAfterMinutesOverride = silenceAfterMinutesOverride,
            volumeButtonsOverride = volumeButtonsOverride,
            matchedRuleNames = matchedRuleNames.distinct(),
            trace = trace,
        )
    }
}
