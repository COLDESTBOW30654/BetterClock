package de.jeanlucmakiola.clockula.domain.repeat

import de.jeanlucmakiola.clockula.domain.holiday.HolidayDayResolver
import java.time.LocalDate

sealed interface RuleValidationIssue {
    data object MaxDepthExceeded : RuleValidationIssue
    data object MaxNodesExceeded : RuleValidationIssue
    data object EmptyCondition : RuleValidationIssue
    data object InvalidInterval : RuleValidationIssue
    data object InvalidDayOfMonth : RuleValidationIssue
    data object InvalidShiftMinutes : RuleValidationIssue
    data class UndeclaredVariable(val name: String) : RuleValidationIssue
    data class DuplicateVariable(val name: String) : RuleValidationIssue
    data object AlarmSelectorInSingleRule : RuleValidationIssue
    data object ContainsDisableAction : RuleValidationIssue
    data object NoUpcomingMatch : RuleValidationIssue
    data class MissingHolidayYears(val years: List<Int>) : RuleValidationIssue
}

data class RuleValidationResult(
    val errors: List<RuleValidationIssue>,
    val warnings: List<RuleValidationIssue>,
) {
    val isValid: Boolean get() = errors.isEmpty()
}

/**
 * 纯 JVM 规则校验器：校验单闹钟规则与全局闹钟程序的结构约束（深度/节点数/参数范围/变量引用）
 * 及前瞻匹配风险（无匹配日期、节假日年份缺口、高风险停用动作）。
 */
object RepeatRuleValidator {

    fun validate(
        rule: RepeatRule,
        fromDate: LocalDate,
        holidays: HolidayDayResolver = HolidayDayResolver.WEEKDAY_FALLBACK,
        horizonDays: Int = RepeatRuleLimits.MAX_SEARCH_DAYS,
    ): RuleValidationResult {
        val errors = mutableListOf<RuleValidationIssue>()
        val warnings = mutableListOf<RuleValidationIssue>()

        if (rule is RepeatRule.Custom) {
            val varTypes = collectVariables(rule.variables, errors)
            val counter = Counter()
            walkCondition(
                node = rule.root,
                depth = 0,
                isGlobalContext = false,
                varTypes = varTypes,
                counter = counter,
                errors = errors,
                warnings = warnings,
            )
            if (counter.maxDepth > RepeatRuleLimits.MAX_DEPTH) errors.add(RuleValidationIssue.MaxDepthExceeded)
            if (counter.count > RepeatRuleLimits.MAX_NODES) errors.add(RuleValidationIssue.MaxNodesExceeded)
        }

        if (rule.isRepeating) {
            var found = false
            for (offset in 0 until horizonDays) {
                if (RepeatRuleEvaluator.matches(rule, fromDate.plusDays(offset.toLong()), holidays)) {
                    found = true
                    break
                }
            }
            if (!found) warnings.add(RuleValidationIssue.NoUpcomingMatch)
        }

        if (RepeatRuleEvaluator.usesHolidayData(rule)) {
            val missingYears = listOf(fromDate.year, fromDate.year + 1)
                .filterNot(holidays::isYearCovered)
                .distinct()
            if (missingYears.isNotEmpty()) {
                warnings.add(RuleValidationIssue.MissingHolidayYears(missingYears))
            }
        }

        return RuleValidationResult(
            errors = errors.distinct(),
            warnings = warnings.distinct(),
        )
    }

    fun validateProgram(
        program: GlobalAlarmProgram,
        fromDate: LocalDate,
        holidays: HolidayDayResolver = HolidayDayResolver.WEEKDAY_FALLBACK,
    ): RuleValidationResult {
        val errors = mutableListOf<RuleValidationIssue>()
        val warnings = mutableListOf<RuleValidationIssue>()
        val varTypes = collectVariables(program.variables, errors)
        val counter = Counter()
        var usesHoliday = false

        fun walkStatements(list: List<GlobalStatement>, depth: Int) {
            if (depth > counter.maxDepth) counter.maxDepth = depth
            for (stmt in list) {
                counter.count += 1
                when (stmt) {
                    is GlobalStatement.SetBoolVar -> {
                        if (varTypes[stmt.name] != VariableType.BOOLEAN) {
                            errors.add(RuleValidationIssue.UndeclaredVariable(stmt.name))
                        }
                        if (RepeatRuleEvaluator.conditionUsesHolidayData(stmt.value)) usesHoliday = true
                        walkCondition(stmt.value, depth + 1, true, varTypes, counter, errors, warnings)
                    }
                    is GlobalStatement.SetNumberVar -> {
                        if (varTypes[stmt.name] != VariableType.NUMBER) {
                            errors.add(RuleValidationIssue.UndeclaredVariable(stmt.name))
                        }
                        walkNumber(stmt.value, depth + 1, true, varTypes, counter, errors, warnings)
                    }
                    is GlobalStatement.ChangeNumberVar -> {
                        if (varTypes[stmt.name] != VariableType.NUMBER) {
                            errors.add(RuleValidationIssue.UndeclaredVariable(stmt.name))
                        }
                        walkNumber(stmt.delta, depth + 1, true, varTypes, counter, errors, warnings)
                    }
                    is GlobalStatement.IfThenElse -> {
                        if (RepeatRuleEvaluator.conditionUsesHolidayData(stmt.condition)) usesHoliday = true
                        walkCondition(stmt.condition, depth + 1, true, varTypes, counter, errors, warnings)
                        walkStatements(stmt.thenActions, depth + 1)
                        walkStatements(stmt.elseActions, depth + 1)
                    }
                    is GlobalStatement.Action -> when (val eff = stmt.effect) {
                        is GlobalAction.ShiftMinutes -> {
                            if (eff.deltaMinutes !in -RepeatRuleLimits.MAX_SHIFT_MINUTES..RepeatRuleLimits.MAX_SHIFT_MINUTES) {
                                errors.add(RuleValidationIssue.InvalidShiftMinutes)
                            }
                        }
                        is GlobalAction.DisableUntilReenabled -> {
                            warnings.add(RuleValidationIssue.ContainsDisableAction)
                        }
                        else -> Unit
                    }
                }
            }
        }

        walkStatements(program.statements, depth = 0)
        if (counter.maxDepth > RepeatRuleLimits.MAX_DEPTH) errors.add(RuleValidationIssue.MaxDepthExceeded)
        if (counter.count > RepeatRuleLimits.MAX_NODES) errors.add(RuleValidationIssue.MaxNodesExceeded)
        if (usesHoliday) {
            val missingYears = listOf(fromDate.year, fromDate.year + 1)
                .filterNot(holidays::isYearCovered)
                .distinct()
            if (missingYears.isNotEmpty()) {
                warnings.add(RuleValidationIssue.MissingHolidayYears(missingYears))
            }
        }
        return RuleValidationResult(errors = errors.distinct(), warnings = warnings.distinct())
    }

    private fun collectVariables(
        decls: List<AlarmVariableDecl>,
        errors: MutableList<RuleValidationIssue>,
    ): Map<String, VariableType> {
        val map = LinkedHashMap<String, VariableType>()
        for (decl in decls) {
            val name = decl.name.trim()
            if (name.isEmpty()) continue
            if (name in map) {
                errors.add(RuleValidationIssue.DuplicateVariable(name))
            } else {
                map[name] = decl.type
            }
        }
        return map
    }

    private fun walkCondition(
        node: RepeatCondition,
        depth: Int,
        isGlobalContext: Boolean,
        varTypes: Map<String, VariableType>,
        counter: Counter,
        errors: MutableList<RuleValidationIssue>,
        warnings: MutableList<RuleValidationIssue>,
    ) {
        counter.count += 1
        if (depth > counter.maxDepth) counter.maxDepth = depth
        when (node) {
            is RepeatCondition.AllOf -> {
                if (node.children.isEmpty()) errors.add(RuleValidationIssue.EmptyCondition)
                node.children.forEach { walkCondition(it, depth + 1, isGlobalContext, varTypes, counter, errors, warnings) }
            }
            is RepeatCondition.AnyOf -> {
                if (node.children.isEmpty()) errors.add(RuleValidationIssue.EmptyCondition)
                node.children.forEach { walkCondition(it, depth + 1, isGlobalContext, varTypes, counter, errors, warnings) }
            }
            is RepeatCondition.Xor -> {
                if (node.children.size < 2) errors.add(RuleValidationIssue.EmptyCondition)
                node.children.forEach { walkCondition(it, depth + 1, isGlobalContext, varTypes, counter, errors, warnings) }
            }
            is RepeatCondition.AtLeastN -> {
                if (node.children.isEmpty() || node.n < 1 || node.n > node.children.size) {
                    errors.add(RuleValidationIssue.InvalidInterval)
                }
                node.children.forEach { walkCondition(it, depth + 1, isGlobalContext, varTypes, counter, errors, warnings) }
            }
            is RepeatCondition.Not -> walkCondition(node.child, depth + 1, isGlobalContext, varTypes, counter, errors, warnings)
            is RepeatCondition.IfThenElse -> {
                walkCondition(node.condition, depth + 1, isGlobalContext, varTypes, counter, errors, warnings)
                walkCondition(node.thenBranch, depth + 1, isGlobalContext, varTypes, counter, errors, warnings)
                walkCondition(node.elseBranch, depth + 1, isGlobalContext, varTypes, counter, errors, warnings)
            }
            is RepeatCondition.DateOffset -> {
                if (node.offsetDays !in -RepeatRuleLimits.MAX_DATE_OFFSET..RepeatRuleLimits.MAX_DATE_OFFSET) {
                    errors.add(RuleValidationIssue.InvalidInterval)
                }
                walkCondition(node.condition, depth + 1, isGlobalContext, varTypes, counter, errors, warnings)
            }
            is RepeatCondition.DaysOfWeek ->
                if (!node.days.isRepeating) errors.add(RuleValidationIssue.EmptyCondition)
            is RepeatCondition.WorkdayStreakMatch -> {
                if ((node.position == StreakPosition.NTH_FROM_START || node.position == StreakPosition.NTH_FROM_END) &&
                    node.nth !in 1..60
                ) {
                    errors.add(RuleValidationIssue.InvalidDayOfMonth)
                }
            }
            is RepeatCondition.WorkdayPositionInPeriod -> {
                val maxIdx = if (node.period == WorkdayPeriod.WEEK) 7 else 31
                if (node.index !in 1..maxIdx) errors.add(RuleValidationIssue.InvalidDayOfMonth)
            }
            is RepeatCondition.WorkdayWithWeekday ->
                if (!node.days.isRepeating) errors.add(RuleValidationIssue.EmptyCondition)
            is RepeatCondition.QuarterOfYear ->
                if (node.quarters.isEmpty() || node.quarters.any { it !in 1..4 }) {
                    errors.add(RuleValidationIssue.EmptyCondition)
                }
            is RepeatCondition.DayOfYearRange ->
                if (node.startDay !in 1..366 || node.endDay !in 1..366) {
                    errors.add(RuleValidationIssue.InvalidDayOfMonth)
                }
            is RepeatCondition.MonthDaysFromEnd ->
                if (node.offsets.isEmpty() || node.offsets.any { it !in 1..31 }) {
                    errors.add(RuleValidationIssue.InvalidDayOfMonth)
                }
            is RepeatCondition.YearlyDate ->
                if (node.month !in 1..12 || node.day !in 1..31) {
                    errors.add(RuleValidationIssue.InvalidDayOfMonth)
                }
            is RepeatCondition.EveryNDays ->
                if (node.interval !in 1..RepeatRuleLimits.MAX_INTERVAL) errors.add(RuleValidationIssue.InvalidInterval)
            is RepeatCondition.EveryNWeeks -> {
                if (node.interval !in 1..RepeatRuleLimits.MAX_INTERVAL) errors.add(RuleValidationIssue.InvalidInterval)
                if (!node.days.isRepeating) errors.add(RuleValidationIssue.EmptyCondition)
            }
            is RepeatCondition.EveryNMonths -> {
                if (node.interval !in 1..RepeatRuleLimits.MAX_INTERVAL) errors.add(RuleValidationIssue.InvalidInterval)
                if (node.dayOfMonth !in 1..31) errors.add(RuleValidationIssue.InvalidDayOfMonth)
            }
            is RepeatCondition.DaysOfMonth -> {
                if (node.days.isEmpty() && !node.includeLastDay) errors.add(RuleValidationIssue.EmptyCondition)
                if (node.days.any { it !in 1..31 }) errors.add(RuleValidationIssue.InvalidDayOfMonth)
            }
            is RepeatCondition.NthWeekdayOfMonth ->
                if (node.ordinal !in listOf(1, 2, 3, 4, 5, -1)) errors.add(RuleValidationIssue.InvalidDayOfMonth)
            is RepeatCondition.ExactDates ->
                if (node.dates.isEmpty()) errors.add(RuleValidationIssue.EmptyCondition)
            is RepeatCondition.MonthsOfYear ->
                if (node.months.isEmpty() || node.months.any { it !in 1..12 }) errors.add(RuleValidationIssue.EmptyCondition)
            is RepeatCondition.LunarDateMatch -> {
                if (node.days.isEmpty() && !node.includeLastDay) errors.add(RuleValidationIssue.EmptyCondition)
                if (node.months.any { it !in 1..12 } || node.days.any { it !in 1..30 }) {
                    errors.add(RuleValidationIssue.InvalidDayOfMonth)
                }
            }
            is RepeatCondition.SolarTermMatch ->
                if (node.terms.isEmpty()) errors.add(RuleValidationIssue.EmptyCondition)
            is RepeatCondition.SolarTermOffset -> {
                if (node.offsetDays !in -RepeatRuleLimits.MAX_SOLAR_TERM_OFFSET..RepeatRuleLimits.MAX_SOLAR_TERM_OFFSET) {
                    errors.add(RuleValidationIssue.InvalidInterval)
                }
            }
            is RepeatCondition.CompareNumbers -> {
                walkNumber(node.left, depth + 1, isGlobalContext, varTypes, counter, errors, warnings)
                walkNumber(node.right, depth + 1, isGlobalContext, varTypes, counter, errors, warnings)
            }
            is RepeatCondition.VarBoolRead -> {
                if (varTypes[node.name] != VariableType.BOOLEAN) {
                    errors.add(RuleValidationIssue.UndeclaredVariable(node.name))
                }
            }
            is RepeatCondition.AlarmLabelMatch -> {
                if (!isGlobalContext) warnings.add(RuleValidationIssue.AlarmSelectorInSingleRule)
                if (node.query.isEmpty()) errors.add(RuleValidationIssue.EmptyCondition)
            }
            is RepeatCondition.AlarmTimeCompare,
            is RepeatCondition.AlarmKindMatch,
            is RepeatCondition.AlarmIdMatch,
            -> if (!isGlobalContext) warnings.add(RuleValidationIssue.AlarmSelectorInSingleRule)
            is RepeatCondition.HolidayState,
            is RepeatCondition.WeekParity,
            RepeatCondition.LeapYear,
            is RepeatCondition.DateRange,
            is RepeatCondition.LunarSpecialDay,
            -> Unit
        }
    }

    private fun walkNumber(
        expr: NumberExpr,
        depth: Int,
        isGlobalContext: Boolean,
        varTypes: Map<String, VariableType>,
        counter: Counter,
        errors: MutableList<RuleValidationIssue>,
        warnings: MutableList<RuleValidationIssue>,
    ) {
        counter.count += 1
        if (depth > counter.maxDepth) counter.maxDepth = depth
        when (expr) {
            is NumberExpr.Literal, is NumberExpr.DateMetric -> Unit
            is NumberExpr.BinaryOp -> {
                walkNumber(expr.left, depth + 1, isGlobalContext, varTypes, counter, errors, warnings)
                walkNumber(expr.right, depth + 1, isGlobalContext, varTypes, counter, errors, warnings)
            }
            is NumberExpr.Abs -> walkNumber(expr.expr, depth + 1, isGlobalContext, varTypes, counter, errors, warnings)
            is NumberExpr.VarNumberRead -> {
                if (varTypes[expr.name] != VariableType.NUMBER) {
                    errors.add(RuleValidationIssue.UndeclaredVariable(expr.name))
                }
            }
            is NumberExpr.IfElseNumber -> {
                walkCondition(expr.condition, depth + 1, isGlobalContext, varTypes, counter, errors, warnings)
                walkNumber(expr.thenExpr, depth + 1, isGlobalContext, varTypes, counter, errors, warnings)
                walkNumber(expr.elseExpr, depth + 1, isGlobalContext, varTypes, counter, errors, warnings)
            }
        }
    }

    private class Counter(var count: Int = 0, var maxDepth: Int = 0)

    /** 统计单闹钟条件树节点数量，供编辑器在插入前做上限检查。 */
    fun countNodes(condition: RepeatCondition): Int = when (condition) {
        is RepeatCondition.AllOf -> 1 + condition.children.sumOf(::countNodes)
        is RepeatCondition.AnyOf -> 1 + condition.children.sumOf(::countNodes)
        is RepeatCondition.Xor -> 1 + condition.children.sumOf(::countNodes)
        is RepeatCondition.AtLeastN -> 1 + condition.children.sumOf(::countNodes)
        is RepeatCondition.Not -> 1 + countNodes(condition.child)
        is RepeatCondition.IfThenElse -> 1 + countNodes(condition.condition) +
            countNodes(condition.thenBranch) + countNodes(condition.elseBranch)
        is RepeatCondition.DateOffset -> 1 + countNodes(condition.condition)
        is RepeatCondition.CompareNumbers -> 1 + countNumberNodes(condition.left) + countNumberNodes(condition.right)
        else -> 1
    }

    private fun countNumberNodes(expr: NumberExpr): Int = when (expr) {
        is NumberExpr.Literal, is NumberExpr.DateMetric, is NumberExpr.VarNumberRead -> 1
        is NumberExpr.Abs -> 1 + countNumberNodes(expr.expr)
        is NumberExpr.BinaryOp -> 1 + countNumberNodes(expr.left) + countNumberNodes(expr.right)
        is NumberExpr.IfElseNumber -> 1 + countNodes(expr.condition) +
            countNumberNodes(expr.thenExpr) + countNumberNodes(expr.elseExpr)
    }

    fun countProgramNodes(program: GlobalAlarmProgram): Int {
        fun countStmts(list: List<GlobalStatement>): Int = list.sumOf { stmt ->
            when (stmt) {
                is GlobalStatement.SetBoolVar -> 1 + countNodes(stmt.value)
                is GlobalStatement.SetNumberVar -> 1 + countNumberNodes(stmt.value)
                is GlobalStatement.ChangeNumberVar -> 1 + countNumberNodes(stmt.delta)
                is GlobalStatement.IfThenElse -> 1 + countNodes(stmt.condition) +
                    countStmts(stmt.thenActions) + countStmts(stmt.elseActions)
                is GlobalStatement.Action -> 1
            }
        }
        return countStmts(program.statements)
    }

    /** 计算子树最大深度。 */
    fun maxDepth(condition: RepeatCondition, baseDepth: Int = 0): Int = when (condition) {
        is RepeatCondition.AllOf -> condition.children.maxOfOrNull { maxDepth(it, baseDepth + 1) } ?: baseDepth
        is RepeatCondition.AnyOf -> condition.children.maxOfOrNull { maxDepth(it, baseDepth + 1) } ?: baseDepth
        is RepeatCondition.Xor -> condition.children.maxOfOrNull { maxDepth(it, baseDepth + 1) } ?: baseDepth
        is RepeatCondition.AtLeastN -> condition.children.maxOfOrNull { maxDepth(it, baseDepth + 1) } ?: baseDepth
        is RepeatCondition.Not -> maxDepth(condition.child, baseDepth + 1)
        is RepeatCondition.IfThenElse -> maxOf(
            maxDepth(condition.condition, baseDepth + 1),
            maxDepth(condition.thenBranch, baseDepth + 1),
            maxDepth(condition.elseBranch, baseDepth + 1),
        )
        is RepeatCondition.DateOffset -> maxDepth(condition.condition, baseDepth + 1)
        else -> baseDepth
    }
}
