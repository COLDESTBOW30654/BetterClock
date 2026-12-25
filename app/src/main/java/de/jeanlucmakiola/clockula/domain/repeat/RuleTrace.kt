package de.jeanlucmakiola.clockula.domain.repeat

/** 沙盒调试跟踪单条记录（记录每块积木求值真/假或数值结果）。 */
data class TraceNodeEntry(
    val path: String,
    val boolResult: Boolean? = null,
    val numberResult: Int? = null,
    val skipped: Boolean = false,
    val note: String? = null,
)

/** 一次完整规则/程序求值的跟踪快照。 */
data class RuleEvalTrace(
    val entries: List<TraceNodeEntry> = emptyList(),
    val finalBoolVars: Map<String, Boolean> = emptyMap(),
    val finalNumberVars: Map<String, Int> = emptyMap(),
    val matchedRuleNames: List<String> = emptyList(),
)
