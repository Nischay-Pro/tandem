package app.tandemforactual.data.actual

/** What Actual 26.11 does differently, on top of everything [Legacy2612] does. Delete with [ActualRelease.ACTUAL_26_11], [Legacy2611Schedules] and its fixtures. */
internal object Legacy2611 : ActualLegacyRules by Legacy2612 {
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
    override val advancesEarlyPosts = false

    override fun schedules(
        budget: GoalTemplateBudget,
        category: GoalCategory,
        templates: List<GoalTemplate>,
        balance: Long,
        fromLastMonth: Long,
    ): Long = Legacy2611Schedules(budget, category).run(templates, balance, fromLastMonth)
}
