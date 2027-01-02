package app.tandemforactual.data.actual

/**
 * The Actual releases whose budgeting rules Tandem follows, oldest first. Tandem supports the three latest releases. The
 * code follows the newest; an older release that budgets differently carries its [legacy] rules, and leaving the
 * window removes the entry along with them.
 */
enum class ActualRelease(
    internal val major: Int,
    internal val minor: Int,
    internal val legacy: ActualLegacyRules?,
    val announced: Boolean = true,
) {
    ACTUAL_26_11(major = 26, minor = 11, legacy = Legacy2611),
    ACTUAL_26_12(major = 26, minor = 12, legacy = Legacy2612),
    ACTUAL_27_1(major = 27, minor = 1, legacy = null, announced = false),
    ;

    /** A monthly date on the 29th to 31st takes a short month's last day from 27.1 on, and is skipped before. */
    val shortMonths get() = legacy?.shortMonths ?: ShortMonths.LAST_DAY

    /** See [ActualLegacyRules.percentSplitsAddUp]. */
    val percentSplitsAddUp get() = legacy?.percentSplitsAddUp != false

    /** See [ActualLegacyRules.tooEarlyPaymentsIgnored]. */
    val tooEarlyPaymentsIgnored get() = legacy?.tooEarlyPaymentsIgnored != false

    /** See [ActualLegacyRules.checksAutomations]. */
    val checksAutomations get() = legacy?.checksAutomations != false

    /** See [ActualLegacyRules.advancesEarlyPosts]. */
    val advancesEarlyPosts get() = legacy?.advancesEarlyPosts != false

    /** Budgets open with an API key made in Actual's security settings. */
    val apiKeys get() = legacy?.apiKeys != false

    /** A balance forecast card can compare named lines and start today, and marks today on a daily chart. */
    val forecastLines get() = legacy?.forecastLines != false

    /** A balance forecast counts a scheduled payment as made when any transaction links to it, filtered out or split. */
    val forecastScheduleLinks get() = legacy?.forecastScheduleLinks != false

    /** Rule conditions can match a date between two dates. */
    val dateRanges get() = legacy?.dateRanges != false

    /** A Sankey card splits spending by payee, nets grouped accounts by category and payee, and cancels transfer round trips. */
    val sankeyPayeePaths get() = legacy?.sankeyAccountTotals != true

    /** A Sankey card's account percentages share one sum across columns, and a node nothing flows into counts what flows out. */
    val sankeyAccountShares get() = legacy?.sankeyAccountTotals != true

    /** A Monte Carlo card's minimum spending can lift a year's spending above its plan. */
    val spendingFloorAbovePlan get() = legacy?.spendingFloorAbovePlan == true

    /** A custom report's empty rows leave out the categories and rows its show options hide. */
    val reportRowsFollowOptions get() = legacy?.emptyRowsIgnoreOptions != true

    /** A custom report can split its period by quarter. */
    val quarterlyReports get() = legacy?.quarterlyReports != false

    /** See [ActualLegacyRules.builtInReportCards]. */
    val builtInReportCards get() = legacy?.builtInReportCards != false

    /** See [ActualLegacyRules.splitNoteFilters]. */
    val splitNoteFilters get() = legacy?.splitNoteFilters != false

    /** See [ActualLegacyRules.lastMonthEndsLastMonth]. */
    val lastMonthEndsLastMonth get() = legacy?.lastMonthEndsLastMonth != false

    /** See [ActualLegacyRules.groupAndTagConditions]. */
    val groupAndTagConditions get() = legacy?.groupAndTagConditions != false

    /** See [ActualLegacyRules.literalWildcards]. */
    val literalWildcards get() = legacy?.literalWildcards != false

    /** See [ActualLegacyRules.roundingNoiseIgnored]. */
    val roundingNoiseIgnored get() = legacy?.roundingNoiseIgnored != false

    /** See [ActualLegacyRules.formulaRegex]. */
    val formulaRegex get() = legacy?.formulaRegex != false

    /** See [ActualLegacyRules.sankeyGroupsByShare]. */
    val sankeyGroupsByShare get() = legacy?.sankeyGroupsByShare != false

    /** The first server version these rules cover, such as `26.11.0`. */
    val firstVersion get() = "$major.$minor.0"

    companion object {
        /** How many Actual releases Tandem supports at once. */
        const val SUPPORTED_RELEASES = 3

        /** The releases Tandem tells people it supports: the ones announced, oldest first. */
        val announcedReleases get() = entries.filter { it.announced }

        /** The newest announced release, which is what an unknown version gets. */
        val newest get() = announcedReleases.last()

        /** The rules for a server reporting [version], such as `26.12.0`: the newest when it isn't known, the oldest below it. */
        fun of(version: String?): ActualRelease {
            val parts = version?.split('.')?.take(2)?.map { it.toIntOrNull() }
            val major = parts?.getOrNull(0)
            val minor = parts?.getOrNull(1)
            if (major == null || minor == null) return newest
            return entries.lastOrNull { it.major < major || (it.major == major && it.minor <= minor) } ?: entries.first()
        }
    }
}
