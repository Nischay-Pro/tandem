package app.tandemforactual.ui.feature.insights

/** Heights rounded up from the tallest usual example, so "taller than" stays true. */
internal enum class YearReviewLandmark(
    val heightCm: Long,
) {
    BASKETBALL_HOOP(heightCm = 310),
    GIRAFFE(heightCm = 600),
    BLUE_WHALE_LENGTH(heightCm = 3_300),
    EIFFEL_TOWER(heightCm = 33_000),
}

/** The tallest familiar thing [heightCm] is strictly taller than. */
internal fun yearReviewTallestBeaten(heightCm: Long): YearReviewLandmark? = YearReviewLandmark.entries.lastOrNull { heightCm > it.heightCm }

/** A fun fact, only offered when the year's figures make it worth saying. */
internal sealed interface YearReviewFact {
    /** Whether it makes a game of money spent, which is only for a clearly good year. */
    val jokesAboutSpending: Boolean

    data class Coins(
        val coin: YearReviewCoin,
        val pile: YearReviewCoinPile,
        /** Against the local landmarks; without one the usual ones are named. */
        val comparison: YearReviewHeightComparison? = null,
    ) : YearReviewFact {
        override val jokesAboutSpending: Boolean get() = true

        val tallerThan: YearReviewLandmark? get() = pile.heightCm?.let(::yearReviewTallestBeaten)
    }

    data class CupStack(
        val count: Int,
        val tea: Boolean,
        /** The local thing the stack beats; it is named instead of the usual ones. */
        val local: YearReviewLocalLandmark? = null,
    ) : YearReviewFact {
        override val jokesAboutSpending: Boolean get() = true

        val heightCm: Long get() = count.toLong() * TAKEAWAY_CUP_HEIGHT_CM

        val tallerThan: YearReviewLandmark? get() = yearReviewTallestBeaten(heightCm)
    }

    data class DebtReduced(
        val amountMinor: Long,
    ) : YearReviewFact {
        override val jokesAboutSpending: Boolean get() = false
    }

    data class LocalTreats(
        val category: String,
        val local: YearReviewLocalTreat,
        val count: Long,
    ) : YearReviewFact {
        override val jokesAboutSpending: Boolean get() = true
    }

    data class QuietStreak(
        val days: Int,
    ) : YearReviewFact {
        override val jokesAboutSpending: Boolean get() = false
    }

    data class MostInADay(
        val purchases: Int,
    ) : YearReviewFact {
        override val jokesAboutSpending: Boolean get() = false
    }

    data class Weekends(
        val percent: Int,
    ) : YearReviewFact {
        override val jokesAboutSpending: Boolean get() = false
    }

    data class PurchaseDays(
        val days: Int,
    ) : YearReviewFact {
        override val jokesAboutSpending: Boolean get() = false
    }

    data class Purchases(
        val count: Int,
    ) : YearReviewFact {
        override val jokesAboutSpending: Boolean get() = false
    }
}

/** What the person lets the facts reveal, and where they are. */
internal data class YearReviewFactPrivacy(
    val namesHidden: Boolean,
    val amountsHidden: Boolean,
    /** Empty when the budget sets no currency. */
    val currencyCode: String,
    /** The phone's country, empty when it names none. */
    val regionCode: String = "",
)

/** The tables the local facts come from. */
internal data class YearReviewTables(
    val regions: List<YearReviewRegion> = yearReviewRegions,
    val coins: List<YearReviewCoin> = yearReviewCoins,
)

/**
 * Up to three facts, one of each kind before a second of any: coins, cups, debt, the local treat, a habit, a count.
 * Which habit comes first turns with the year, so a year always tells the same ones.
 */
internal fun yearReviewFacts(
    report: YearReviewFigures,
    privacy: YearReviewFactPrivacy,
    tables: YearReviewTables = YearReviewTables(),
): List<YearReviewFact> {
    val facts = yearReviewFactCandidates(report, privacy, tables)
    val varied = facts.distinctBy { it.kind() }
    return (varied + (facts - varied.toSet())).take(MAX_FACTS)
}

/** Every fact the year may tell, before the few shown are picked. */
internal fun yearReviewFactCandidates(
    report: YearReviewFigures,
    privacy: YearReviewFactPrivacy,
    tables: YearReviewTables = YearReviewTables(),
): List<YearReviewFact> {
    val locals = yearReviewLocals(privacy.regionCode, privacy.currencyCode, tables.regions)
    val facts =
        listOfNotNull(
            coinFact(report, privacy, locals, tables.coins),
            cupStackFact(report, privacy, locals),
            report.debtBalanceReductionMinor?.takeIf { it >= MIN_DEBT_REDUCTION_MINOR }?.let(YearReviewFact::DebtReduced),
            treatFact(report, privacy, locals.treat),
        ) + habitFacts(report) +
            listOfNotNull(
                report.purchaseDayCount.takeIf { it >= MIN_PURCHASE_DAYS }?.let(YearReviewFact::PurchaseDays),
                report.purchaseCount.takeIf { it >= MIN_PURCHASES }?.let(YearReviewFact::Purchases),
            )
    val joking = yearReviewClearlyGoodYear(report)
    return facts.filter { joking || !it.jokesAboutSpending }
}

private enum class FactKind { COINS, CUPS, DEBT, TREAT, HABIT, COUNT }

private fun YearReviewFact.kind(): FactKind =
    when (this) {
        is YearReviewFact.Coins -> FactKind.COINS
        is YearReviewFact.CupStack -> FactKind.CUPS
        is YearReviewFact.DebtReduced -> FactKind.DEBT
        is YearReviewFact.LocalTreats -> FactKind.TREAT
        is YearReviewFact.QuietStreak, is YearReviewFact.MostInADay, is YearReviewFact.Weekends -> FactKind.HABIT
        is YearReviewFact.PurchaseDays, is YearReviewFact.Purchases -> FactKind.COUNT
    }

/** Coins give the spending away, so they are left out while amounts are hidden. */
private fun coinFact(
    report: YearReviewFigures,
    privacy: YearReviewFactPrivacy,
    locals: YearReviewLocals,
    coins: List<YearReviewCoin>,
): YearReviewFact.Coins? {
    if (privacy.amountsHidden || report.unconvertedTransactionCurrencies.isNotEmpty()) return null
    val coin = coins.firstOrNull { it.currencyCode == privacy.currencyCode } ?: return null
    val pile = yearReviewCoinPile(report.spendingMinor, coin) ?: return null
    return YearReviewFact.Coins(coin, pile, pile.heightCm?.let { yearReviewCompare(it, locals.landmarks) })
}

private fun habitFacts(report: YearReviewFigures): List<YearReviewFact> {
    val habits =
        listOfNotNull(
            report.habits.longestQuietDays
                .takeIf { it >= MIN_QUIET_DAYS }
                ?.let(YearReviewFact::QuietStreak),
            report.habits.mostPurchasesInADay
                .takeIf { it >= MIN_IN_A_DAY }
                ?.let(YearReviewFact::MostInADay),
            yearReviewWeekendPercent(report.weekdayPurchaseCounts)
                ?.takeIf { it >= NOTABLE_WEEKEND_PERCENT }
                ?.let(YearReviewFact::Weekends),
        )
    if (habits.isEmpty()) return habits
    val first = report.year.mod(habits.size)
    return habits.drop(first) + habits.take(first)
}

private fun cupStackFact(
    report: YearReviewFigures,
    privacy: YearReviewFactPrivacy,
    locals: YearReviewLocals,
): YearReviewFact.CupStack? {
    if (privacy.namesHidden || report.unconvertedTransactionCurrencies.isNotEmpty()) return null
    return report.categoryPurchaseCounts.firstNotNullOfOrNull { category ->
        val art = yearReviewPurchaseArt(category.name, multipleCategories = false)
        val stack = YearReviewFact.CupStack(category.purchaseCount, tea = art == YearReviewArt.TEA_CUP)
        stack
            .copy(local = yearReviewFairLocal(stack.heightCm, locals.landmarks))
            .takeIf { category.purchaseCount >= MIN_CUPS && (art == YearReviewArt.CUP || art == YearReviewArt.TEA_CUP) }
    }
}

private fun treatFact(
    report: YearReviewFigures,
    privacy: YearReviewFactPrivacy,
    local: YearReviewLocalTreat?,
): YearReviewFact.LocalTreats? {
    val hidden = privacy.namesHidden || privacy.amountsHidden
    if (local == null || hidden || report.unconvertedTransactionCurrencies.isNotEmpty()) return null
    val dining =
        report.allCategorySpending.firstOrNull { category ->
            yearReviewCategoryWords(category.name).any { it == "dining" || it == "restaurant" || it == "restaurants" }
        } ?: return null
    val count = dining.spendingMinor / local.priceMinor
    return YearReviewFact.LocalTreats(dining.name, local, count).takeIf { count >= MIN_TREATS }
}

private const val MAX_FACTS = 3
private const val MIN_CUPS = 10
private const val MIN_TREATS = 10L
private const val MIN_QUIET_DAYS = 3
private const val MIN_IN_A_DAY = 5

/** Two days of seven would be 29 %, so only clearly more than that is worth saying. */
private const val NOTABLE_WEEKEND_PERCENT = 35
private const val MIN_PURCHASE_DAYS = 7
private const val MIN_PURCHASES = 10
private const val MIN_DEBT_REDUCTION_MINOR = 100L
private const val TAKEAWAY_CUP_HEIGHT_CM = 12L
