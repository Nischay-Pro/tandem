package app.tandemforactual.data.actual

/** Actual 26.11's template rules. Delete with [ActualRelease.ACTUAL_26_11], [Legacy2611Schedules] and its fixtures. */
internal object Legacy2611 : ActualLegacyRules {
    override val negativeTargets = true
    override val sankeyAccountTotals = true
    override val dateRanges = false
    override val weeklyAverages = false
    override val currencyDecimals = true
    override val passedTargetsFail = true
    override val forecastLines = false
    override val forecastScheduleLinks = false
    override val chosenIncomeCategories = true
    override val apiKeys = false
    override val fiveYearBudgets = false
    override val spendingFloorAbovePlan = true
    override val emptyRowsIgnoreOptions = true
    override val quarterlyReports = false

    override fun schedules(
        budget: GoalTemplateBudget,
        category: GoalCategory,
        templates: List<GoalTemplate>,
        balance: Long,
        fromLastMonth: Long,
    ): Long = Legacy2611Schedules(budget, category).run(templates, balance, fromLastMonth)
}
