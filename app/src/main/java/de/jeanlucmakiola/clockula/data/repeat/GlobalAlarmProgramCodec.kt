package de.jeanlucmakiola.clockula.data.repeat

import de.jeanlucmakiola.clockula.data.repeat.RepeatRuleCodec.toDomain
import de.jeanlucmakiola.clockula.data.repeat.RepeatRuleCodec.toDto
import de.jeanlucmakiola.clockula.domain.ClockLimits
import de.jeanlucmakiola.clockula.domain.DismissChallenge
import de.jeanlucmakiola.clockula.domain.alarm.VolumeButtonAction
import de.jeanlucmakiola.clockula.domain.repeat.GlobalAction
import de.jeanlucmakiola.clockula.domain.repeat.GlobalAlarmProgram
import de.jeanlucmakiola.clockula.domain.repeat.GlobalStatement
import de.jeanlucmakiola.clockula.domain.repeat.RepeatRule
import de.jeanlucmakiola.clockula.domain.repeat.RepeatRuleLimits
import de.jeanlucmakiola.clockula.domain.repeat.RulePriority
import de.jeanlucmakiola.clockula.domain.ring.SilenceAfter
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.SerializationException
import kotlinx.serialization.json.Json
import java.time.format.DateTimeParseException

/**
 * 「总闹钟高级自定义」程序编解码器及独立规则导入/导出信封（`format = "betterclock-rule"`）。
 * 读取容错：遇到损坏 JSON 或未知节点安全降级为 null / [GlobalAlarmProgram.EMPTY]。
 */
object GlobalAlarmProgramCodec {
    const val RULE_EXPORT_FORMAT: String = "betterclock-rule"
    const val RULE_EXPORT_VERSION: Int = 1

    private val json: Json = Json {
        ignoreUnknownKeys = true
        prettyPrint = true
        encodeDefaults = true
        classDiscriminator = "type"
    }

    fun encode(program: GlobalAlarmProgram): String =
        json.encodeToString(ProgramEnvelopeDto.serializer(), ProgramEnvelopeDto(program = program.toDto()))

    fun decodeOrEmpty(raw: String?): GlobalAlarmProgram = decode(raw) ?: GlobalAlarmProgram.EMPTY

    fun decode(raw: String?): GlobalAlarmProgram? {
        if (raw.isNullOrBlank()) return null
        return try {
            val env = json.decodeFromString(ProgramEnvelopeDto.serializer(), raw)
            env.program.toDomain()
        } catch (_: SerializationException) {
            null
        } catch (_: IllegalArgumentException) {
            null
        } catch (_: DateTimeParseException) {
            null
        }
    }

    fun exportSingleRule(rule: RepeatRule.Custom): String =
        json.encodeToString(
            SharedRuleEnvelopeDto.serializer(),
            SharedRuleEnvelopeDto(
                format = RULE_EXPORT_FORMAT,
                v = RULE_EXPORT_VERSION,
                kind = "single",
                singleRoot = rule.root.toDto(),
                singleVariables = rule.variables.map { it.toDto() },
            ),
        )

    fun exportGlobalProgram(program: GlobalAlarmProgram): String =
        json.encodeToString(
            SharedRuleEnvelopeDto.serializer(),
            SharedRuleEnvelopeDto(
                format = RULE_EXPORT_FORMAT,
                v = RULE_EXPORT_VERSION,
                kind = "global",
                globalProgram = program.toDto(),
            ),
        )

    fun importSingleRule(raw: String?): RepeatRule.Custom? {
        if (raw.isNullOrBlank()) return null
        return runCatching {
            val env = json.decodeFromString(SharedRuleEnvelopeDto.serializer(), raw)
            if (env.format != RULE_EXPORT_FORMAT || env.kind != "single") return null
            val root = env.singleRoot?.toDomain() ?: return null
            RepeatRule.Custom(
                root = root,
                variables = env.singleVariables.mapNotNull { it.toDomain() },
            )
        }.getOrNull()
    }

    fun importGlobalProgram(raw: String?): GlobalAlarmProgram? {
        if (raw.isNullOrBlank()) return null
        return runCatching {
            val env = json.decodeFromString(SharedRuleEnvelopeDto.serializer(), raw)
            if (env.format != RULE_EXPORT_FORMAT || env.kind != "global") return null
            env.globalProgram?.toDomain()
        }.getOrNull()
    }

    @Serializable
    private data class ProgramEnvelopeDto(
        val v: Int = 1,
        val program: GlobalProgramDto,
    )

    @Serializable
    private data class SharedRuleEnvelopeDto(
        val format: String = RULE_EXPORT_FORMAT,
        val v: Int = RULE_EXPORT_VERSION,
        val kind: String,
        val singleRoot: RepeatRuleCodec.ConditionDto? = null,
        val singleVariables: List<RepeatRuleCodec.VariableDeclDto> = emptyList(),
        val globalProgram: GlobalProgramDto? = null,
    )

    @Serializable
    private data class GlobalProgramDto(
        val enabled: Boolean = false,
        val variables: List<RepeatRuleCodec.VariableDeclDto> = emptyList(),
        val statements: List<StatementDto> = emptyList(),
    )

    @Serializable
    private sealed interface StatementDto {
        @Serializable
        @SerialName("set_bool")
        data class SetBoolVar(val name: String, val value: RepeatRuleCodec.ConditionDto) : StatementDto

        @Serializable
        @SerialName("set_num")
        data class SetNumberVar(val name: String, val value: RepeatRuleCodec.NumberExprDto) : StatementDto

        @Serializable
        @SerialName("change_num")
        data class ChangeNumberVar(val name: String, val delta: RepeatRuleCodec.NumberExprDto) : StatementDto

        @Serializable
        @SerialName("if_then_else")
        data class IfThenElse(
            val id: String,
            val ruleName: String = "",
            val priority: String = RulePriority.FORCE_OVERRIDE.name,
            val condition: RepeatRuleCodec.ConditionDto,
            val thenActions: List<StatementDto> = emptyList(),
            val elseActions: List<StatementDto> = emptyList(),
        ) : StatementDto

        @Serializable
        @SerialName("action")
        data class Action(
            val effect: ActionDto,
            val priority: String = RulePriority.FORCE_OVERRIDE.name,
        ) : StatementDto
    }

    @Serializable
    private sealed interface ActionDto {
        @Serializable
        @SerialName("skip_today")
        data object SkipToday : ActionDto

        @Serializable
        @SerialName("mute_only")
        data object MuteOnly : ActionDto

        @Serializable
        @SerialName("shift_minutes")
        data class ShiftMinutes(val deltaMinutes: Int) : ActionDto

        @Serializable
        @SerialName("disable_until_reenabled")
        data class DisableUntilReenabled(val reasonLabel: String = "") : ActionDto

        @Serializable
        @SerialName("override_label")
        data class OverrideLabel(val label: String) : ActionDto

        @Serializable
        @SerialName("override_vibrate")
        data class OverrideVibrate(val enabled: Boolean) : ActionDto

        @Serializable
        @SerialName("override_volume_ramp")
        data class OverrideVolumeRamp(val seconds: Int) : ActionDto

        @Serializable
        @SerialName("override_snooze_minutes")
        data class OverrideSnoozeMinutes(val minutes: Int) : ActionDto

        @Serializable
        @SerialName("override_snooze_limit")
        data class OverrideSnoozeLimit(val limit: Int) : ActionDto

        @Serializable
        @SerialName("override_challenge")
        data class OverrideDismissChallenge(val challenge: String) : ActionDto

        @Serializable
        @SerialName("override_ringtone")
        data class OverrideRingtone(val uri: String? = null) : ActionDto

        @Serializable
        @SerialName("override_silence_after")
        data class OverrideSilenceAfter(val minutes: Int) : ActionDto

        @Serializable
        @SerialName("override_volume_buttons")
        data class OverrideVolumeButtons(val action: String) : ActionDto

        @Serializable
        @SerialName("stop_matching")
        data object StopMatching : ActionDto
    }

    private fun GlobalAlarmProgram.toDto(): GlobalProgramDto = GlobalProgramDto(
        enabled = enabled,
        variables = variables.map { it.toDto() },
        statements = statements.map { it.toDto() },
    )

    private fun GlobalProgramDto.toDomain(): GlobalAlarmProgram = GlobalAlarmProgram(
        enabled = enabled,
        variables = variables.mapNotNull { it.toDomain() },
        statements = statements.mapNotNull { it.toDomain() },
    )

    private fun GlobalStatement.toDto(): StatementDto = when (this) {
        is GlobalStatement.SetBoolVar -> StatementDto.SetBoolVar(name, value.toDto())
        is GlobalStatement.SetNumberVar -> StatementDto.SetNumberVar(name, value.toDto())
        is GlobalStatement.ChangeNumberVar -> StatementDto.ChangeNumberVar(name, delta.toDto())
        is GlobalStatement.IfThenElse -> StatementDto.IfThenElse(
            id = id,
            ruleName = ruleName,
            priority = priority.name,
            condition = condition.toDto(),
            thenActions = thenActions.map { it.toDto() },
            elseActions = elseActions.map { it.toDto() },
        )
        is GlobalStatement.Action -> StatementDto.Action(effect.toDto(), priority.name)
    }

    private fun StatementDto.toDomain(): GlobalStatement? = when (this) {
        is StatementDto.SetBoolVar -> value.toDomain()?.let { GlobalStatement.SetBoolVar(name.trim(), it) }
        is StatementDto.SetNumberVar -> value.toDomain()?.let { GlobalStatement.SetNumberVar(name.trim(), it) }
        is StatementDto.ChangeNumberVar -> delta.toDomain()?.let { GlobalStatement.ChangeNumberVar(name.trim(), it) }
        is StatementDto.IfThenElse -> {
            val c = condition.toDomain() ?: return null
            val p = RulePriority.entries.firstOrNull { it.name == priority } ?: RulePriority.FORCE_OVERRIDE
            GlobalStatement.IfThenElse(
                id = id.ifBlank { "rule" },
                ruleName = ruleName,
                priority = p,
                condition = c,
                thenActions = thenActions.mapNotNull { it.toDomain() },
                elseActions = elseActions.mapNotNull { it.toDomain() },
            )
        }
        is StatementDto.Action -> {
            val eff = effect.toDomain() ?: return null
            val p = RulePriority.entries.firstOrNull { it.name == priority } ?: RulePriority.FORCE_OVERRIDE
            GlobalStatement.Action(eff, p)
        }
    }

    private fun GlobalAction.toDto(): ActionDto = when (this) {
        GlobalAction.SkipToday -> ActionDto.SkipToday
        GlobalAction.MuteOnly -> ActionDto.MuteOnly
        is GlobalAction.ShiftMinutes -> ActionDto.ShiftMinutes(deltaMinutes)
        is GlobalAction.DisableUntilReenabled -> ActionDto.DisableUntilReenabled(reasonLabel)
        is GlobalAction.OverrideLabel -> ActionDto.OverrideLabel(label)
        is GlobalAction.OverrideVibrate -> ActionDto.OverrideVibrate(enabled)
        is GlobalAction.OverrideVolumeRamp -> ActionDto.OverrideVolumeRamp(seconds)
        is GlobalAction.OverrideSnoozeMinutes -> ActionDto.OverrideSnoozeMinutes(minutes)
        is GlobalAction.OverrideSnoozeLimit -> ActionDto.OverrideSnoozeLimit(limit)
        is GlobalAction.OverrideDismissChallenge -> ActionDto.OverrideDismissChallenge(challenge.name)
        is GlobalAction.OverrideRingtone -> ActionDto.OverrideRingtone(uri)
        is GlobalAction.OverrideSilenceAfter -> ActionDto.OverrideSilenceAfter(minutes)
        is GlobalAction.OverrideVolumeButtons -> ActionDto.OverrideVolumeButtons(action.name)
        GlobalAction.StopMatching -> ActionDto.StopMatching
    }

    private fun ActionDto.toDomain(): GlobalAction? = when (this) {
        ActionDto.SkipToday -> GlobalAction.SkipToday
        ActionDto.MuteOnly -> GlobalAction.MuteOnly
        is ActionDto.ShiftMinutes -> GlobalAction.ShiftMinutes(
            deltaMinutes.coerceIn(-RepeatRuleLimits.MAX_SHIFT_MINUTES, RepeatRuleLimits.MAX_SHIFT_MINUTES),
        )
        is ActionDto.DisableUntilReenabled -> GlobalAction.DisableUntilReenabled(reasonLabel)
        is ActionDto.OverrideLabel -> GlobalAction.OverrideLabel(label)
        is ActionDto.OverrideVibrate -> GlobalAction.OverrideVibrate(enabled)
        is ActionDto.OverrideVolumeRamp -> GlobalAction.OverrideVolumeRamp(seconds.coerceIn(ClockLimits.VOLUME_RAMP_SECONDS))
        is ActionDto.OverrideSnoozeMinutes -> GlobalAction.OverrideSnoozeMinutes(minutes.coerceIn(ClockLimits.SNOOZE_MINUTES))
        is ActionDto.OverrideSnoozeLimit -> GlobalAction.OverrideSnoozeLimit(limit.coerceIn(ClockLimits.SNOOZE_LIMIT))
        is ActionDto.OverrideDismissChallenge -> DismissChallenge.entries.firstOrNull { it.name == challenge }
            ?.let(GlobalAction::OverrideDismissChallenge)
        is ActionDto.OverrideRingtone -> GlobalAction.OverrideRingtone(uri?.takeIf(String::isNotBlank))
        is ActionDto.OverrideSilenceAfter -> GlobalAction.OverrideSilenceAfter(SilenceAfter.sanitise(minutes))
        is ActionDto.OverrideVolumeButtons -> VolumeButtonAction.entries.firstOrNull { it.name == action }
            ?.let(GlobalAction::OverrideVolumeButtons)
        ActionDto.StopMatching -> GlobalAction.StopMatching
    }
}
