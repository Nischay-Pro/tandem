package app.tandemforactual.data.actual

/**
 * Actual 26.12's rules where they differ from 27.1's; the other values are the newest ones. [Legacy2611] builds on these.
 * Delete with [ActualRelease.ACTUAL_26_12].
 */
internal object Legacy2612 : ActualLegacyRules {
    override val shortMonths = ShortMonths.SKIP
    override val percentSplitsAddUp = false
    override val tooEarlyPaymentsIgnored = false
    override val checksAutomations = false

    override val negativeTargets = false
    override val sankeyAccountTotals = false
    override val dateRanges = true
    override val weeklyAverages = true
    override val currencyDecimals = false
    override val passedTargetsFail = false
    override val forecastLines = true
    override val forecastScheduleLinks = true
    override val chosenIncomeCategories = false
    override val apiKeys = true
    override val fiveYearBudgets = true
    override val spendingFloorAbovePlan = false
    override val emptyRowsIgnoreOptions = false
    override val quarterlyReports = true
    override val advancesEarlyPosts = true
    override val sankeyGroupsByShare = false
    override val roundingNoiseIgnored = false
    override val literalWildcards = false
    override val formulaRegex = false
    override val groupAndTagConditions = false
    override val lastMonthEndsLastMonth = false
    override val splitNoteFilters = false
    override val builtInReportCards = false

    override fun schedules(
        budget: GoalTemplateBudget,
        category: GoalCategory,
        templates: List<GoalTemplate>,
        balance: Long,
        fromLastMonth: Long,
    ): Long = GoalScheduleForecast(budget, category).run(templates, balance)
}
