package app.tandemforactual.data.actual

/**
 * How an older supported Actual release behaves differently from the newest one, which the rest of the code follows.
 * Each such release has one implementation, named after it and kept in files named after it with its fixtures; when the
 * release leaves the support window, deleting those files and its [ActualRelease] entry removes it completely.
 */
internal interface ActualLegacyRules {
    /** `by` and `spend` amounts may be negative, and a target may take money back out of its category. */
    val negativeTargets: Boolean

    /** A Sankey card adds up spending by category and account, not payee, keeps grouped accounts apart and nets transfers by pair. */
    val sankeyAccountTotals: Boolean

    /** A rule condition can match a date between two dates. */
    val dateRanges: Boolean

    /** `average N weeks on <weekday>` is a template. */
    val weeklyAverages: Boolean

    /** Template amounts take the currency's own decimals instead of always two. */
    val currencyDecimals: Boolean

    /** A `by` or `spend` target whose month has passed stops the run instead of being skipped. */
    val passedTargetsFail: Boolean

    /** A balance forecast card can compare named lines and start today, and marks today on a daily chart. */
    val forecastLines: Boolean

    /** A balance forecast counts a scheduled payment as made when any transaction links to it, filtered out or split. */
    val forecastScheduleLinks: Boolean

    /** An envelope budget's income categories run their templates when asked for by name. */
    val chosenIncomeCategories: Boolean

    /** Budgets open with an API key made in Actual's security settings. */
    val apiKeys: Boolean

    /** Budget months reach past the twelfth month ahead, following the latest amount, up to five years. */
    val fiveYearBudgets: Boolean

    /** A Monte Carlo card's minimum spending can lift a year's spending above its plan. */
    val spendingFloorAbovePlan: Boolean

    /** A custom report's empty rows include the categories and rows its show options leave out. */
    val emptyRowsIgnoreOptions: Boolean

    /** A custom report can split its period by quarter. */
    val quarterlyReports: Boolean

    /** An early post of a schedule moves it on to the date after the one paid. */
    val advancesEarlyPosts: Boolean

    /** What a monthly or yearly schedule does in a month too short for its day. */
    val shortMonths: ShortMonths

    /** Fixed split percentages that make 100 leave no cent unassigned. */
    val percentSplitsAddUp: Boolean

    /** A `schedule` template ignores a payment over half an interval before the schedule's first date. */
    val tooEarlyPaymentsIgnored: Boolean

    /** Sankey and Monte Carlo cards need no experimental feature. */
    val builtInReportCards: Boolean

    /** A note or tag filter also reads the note of the split a part belongs to. */
    val splitNoteFilters: Boolean

    /** The custom report period "Last month" ends with last month whether or not the current one is included. */
    val lastMonthEndsLastMonth: Boolean

    /** Rules can match an account's group, and notes that have none of some tags. */
    val groupAndTagConditions: Boolean

    /** `%` and `?` in a text "contains" filter stand for themselves. */
    val literalWildcards: Boolean

    /** A Monte Carlo card takes floating-point rounding noise as no money at all. */
    val roundingNoiseIgnored: Boolean

    /** How a Sankey card groups small nodes, orders them, works out percentages and reads income: by a share of the column from 27.1. */
    val sankeyGroupsByShare: Boolean

    /** Checking templates also reports problems in Actual's automations, and note lines they make it ignore. */
    val checksAutomations: Boolean

    /** What a category's `schedule` templates add at one priority. */
    fun schedules(
        budget: GoalTemplateBudget,
        category: GoalCategory,
        templates: List<GoalTemplate>,
        balance: Long,
        fromLastMonth: Long,
    ): Long

    /** Formulas have the REGEXEXTRACT, REGEXMATCH and REGEXREPLACE functions. */
    val formulaRegex: Boolean
}
