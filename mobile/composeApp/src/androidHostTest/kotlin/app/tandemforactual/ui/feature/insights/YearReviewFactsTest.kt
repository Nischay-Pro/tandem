package app.tandemforactual.ui.feature.insights

import app.tandemforactual.data.counting.AccountClass
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

class YearReviewFactsTest {
    private val open =
        YearReviewFactPrivacy(namesHidden = false, amountsHidden = false, currencyCode = "USD", regionCode = "US")
    private val hotDogs =
        YearReviewFact.LocalTreats("Dining out", requireNotNull(yearReviewLocals("US", "USD").treat), 20)

    @Test
    fun aYearIsClearlyGoodWithFivePercentLeftAndNoMoreCardDebt() {
        assertTrue(clearlyGood(income = 60_000, spending = 50_000))
        assertTrue(clearlyGood(income = 18_000, spending = 17_100))
        assertFalse(clearlyGood(income = 18_000, spending = 17_950))
        assertFalse(clearlyGood(income = 18_000, spending = 18_000))
        assertFalse(clearlyGood(income = 18_000, spending = 21_000))
        assertFalse(clearlyGood(income = 0, spending = 21_000))
        assertFalse(clearlyGood(income = 60_000, spending = 50_000, cardDebtGrew = true))
        assertFalse(clearlyGood(income = 60_000, spending = 50_000, cardDebtGrew = null))
        assertFalse(clearlyGood(income = 60_000, spending = 50_000, unconverted = setOf("EUR")))
    }

    @Test
    fun aYearIsHardWithLessThanFivePercentLeftOrMoreCardDebt() {
        assertTrue(hardYear(income = 100_000, spending = 97_000))
        assertTrue(hardYear(income = 100_000, spending = 97_000, cardDebtGrew = null))
        assertTrue(hardYear(income = 100_000, spending = 120_000))
        assertTrue(hardYear(income = 100_000, spending = 50_000, cardDebtGrew = true))
        assertTrue(hardYear(income = 0, spending = 50_000, cardDebtGrew = true))
        assertFalse(hardYear(income = 100_000, spending = 95_000))
        assertFalse(hardYear(income = 100_000, spending = 95_000, cardDebtGrew = null))
    }

    @Test
    fun aYearWithoutIncomeOrANeededRateIsNotCalledHard() {
        assertFalse(hardYear(income = 0, spending = 50_000))
        assertFalse(hardYear(income = -2_000, spending = 50_000))
        assertFalse(hardYear(income = 100_000, spending = 120_000, unconverted = setOf("EUR")))
    }

    @Test
    fun loansAndMortgagesDoNotCountAgainstTheYear() {
        val mortgaged =
            yearOf(income = 60_000, spending = 50_000).copy(
                accountClassChanges = listOf(YearReviewAccountClassChange(AccountClass.DEBT, -25_000_000)),
            )

        assertTrue(yearReviewClearlyGoodYear(mortgaged))
    }

    @Test
    fun moneySpentIsOnlyJokedAboutAfterAClearlyGoodYear() {
        val good =
            report(purchaseCount = 200, purchaseDayCount = 90, coffeePurchases = 0, diningMinor = 3_100)
                .copy(spendingMinor = 5_473_100)
        val hard = good.copy(incomeMinor = 5_000_000)
        val facts = yearReviewFacts(good, open)

        assertEquals(1, facts.filterIsInstance<YearReviewFact.Coins>().size)
        assertEquals(1, facts.filterIsInstance<YearReviewFact.LocalTreats>().size)
        assertEquals(
            listOf(YearReviewFact.PurchaseDays(90), YearReviewFact.Purchases(200)),
            yearReviewFacts(hard, open),
        )
        assertTrue(yearReviewFacts(hard.copy(purchaseCount = 0, purchaseDayCount = 0), open).isEmpty())
    }

    @Test
    fun aYearWithTinyNumbersHasNoFacts() {
        val report =
            report(
                purchaseCount = 1,
                purchaseDayCount = 1,
                coffeePurchases = 3,
                diningMinor = 500,
                debtReductionMinor = 1,
            )

        assertTrue(yearReviewFacts(report, open).isEmpty())
    }

    @Test
    fun factsKeepTheirOrderAndStopAtThree() {
        val report =
            report(
                purchaseCount = 200,
                purchaseDayCount = 90,
                coffeePurchases = 102,
                diningMinor = 3_100,
                debtReductionMinor = 5_000,
            )

        assertEquals(
            listOf(
                YearReviewFact.CupStack(102, tea = false),
                YearReviewFact.DebtReduced(5_000),
                hotDogs,
            ),
            yearReviewFacts(report, open),
        )
        assertEquals(1_224L, YearReviewFact.CupStack(102, tea = false).heightCm)
    }

    @Test
    fun hiddenNamesAndAmountsLeaveOutTheFactsThatWouldGiveThemAway() {
        val report = report(purchaseCount = 200, purchaseDayCount = 90, coffeePurchases = 102, diningMinor = 3_100)

        assertEquals(
            listOf(YearReviewFact.PurchaseDays(90), YearReviewFact.Purchases(200)),
            yearReviewFacts(report, open.copy(namesHidden = true)),
        )
        assertTrue(treats(report, open.copy(amountsHidden = true)).isEmpty())
    }

    @Test
    fun aTreatNeedsTheRegionAndTheCurrencyOfOneCountry() {
        val report = report(purchaseCount = 0, purchaseDayCount = 0, coffeePurchases = 0, diningMinor = 3_100)

        assertEquals(listOf(hotDogs), treats(report, open))
        assertTrue(treats(report, open.copy(currencyCode = "CAD")).isEmpty())
        assertTrue(treats(report, open.copy(regionCode = "CA")).isEmpty())
        assertTrue(treats(report, open.copy(currencyCode = "")).isEmpty())
        assertTrue(treats(report, open.copy(regionCode = "")).isEmpty())
    }

    @Test
    fun aTreatBoughtFewerThanTenTimesIsLeftOut() {
        val few = report(purchaseCount = 0, purchaseDayCount = 0, coffeePurchases = 0, diningMinor = 1_499)
        val enough = report(purchaseCount = 0, purchaseDayCount = 0, coffeePurchases = 0, diningMinor = 1_500)

        assertTrue(treats(few, open).isEmpty())
        assertEquals(1, treats(enough, open).size)
    }

    @Test
    fun aEurozoneCountryTakesFromTheEurozoneEachPartItLacks() {
        val own = requireNotNull(yearReviewLocals("US", "USD").treat)
        val shared = own.copy(priceMinor = 200)
        val tower = landmark(1_000)
        val regions =
            listOf(
                YearReviewRegion("DE", "EUR", treat = own),
                YearReviewRegion(YEAR_REVIEW_EUROZONE, "EUR", treat = shared, landmarks = listOf(tower)),
            )

        assertEquals(YearReviewLocals(own, listOf(tower)), yearReviewLocals("de", "EUR", regions))
        assertEquals(YearReviewLocals(shared, listOf(tower)), yearReviewLocals("FR", "EUR", regions))
        assertEquals(YearReviewLocals(landmarks = listOf(tower)), yearReviewLocals("FR", "USD", regions))
        assertEquals(YearReviewLocals(), yearReviewLocals("CH", "EUR", regions))
        assertEquals(YearReviewLocals(), yearReviewLocals("", "EUR", regions))
    }

    @Test
    fun theTablesNameEachRegionAndCurrencyOnce() {
        assertEquals(yearReviewRegions.size, yearReviewRegions.map { it.code }.distinct().size)
        assertEquals(yearReviewCoins.size, yearReviewCoins.map { it.currencyCode }.distinct().size)
        assertEquals(listOf("US", "CA"), yearReviewRegions.filter { it.treat != null }.map { it.code })
    }

    @Test
    fun theTallestBeatenIsNamedElseAShareOfTheSmallest() {
        val low = landmark(1_000)
        val high = landmark(5_000)
        val both = listOf(high, low)

        assertNull(yearReviewCompare(199, both))
        assertEquals(YearReviewHeightComparison.Percent(low, 20), yearReviewCompare(200, both))
        assertEquals(YearReviewHeightComparison.Percent(low, 30), yearReviewCompare(300, both))
        assertEquals(YearReviewHeightComparison.Taller(low), yearReviewCompare(1_001, both))
        assertEquals(YearReviewHeightComparison.Taller(high), yearReviewCompare(9_999, both))
        assertEquals(YearReviewHeightComparison.Times(high, 3), yearReviewCompare(15_100, both))
        assertNull(yearReviewCompare(5_000, emptyList()))
    }

    @Test
    fun whatAStackIsSaidToBeatIsAFairMatchInEveryRegion() {
        val heights = listOf(50L, 250, 320, 700, 900, 2_000, 3_400, 5_660, 7_300, 12_752, 35_000, 100_000)
        yearReviewRegions.forEach { region ->
            val landmarks = region.landmarks
            heights.forEach { height ->
                val usual = yearReviewTallestBeaten(height)?.heightCm
                val comparison = yearReviewCompare(height, landmarks)
                if (comparison is YearReviewHeightComparison.Percent) {
                    assertNull(usual, "${region.code} at $height")
                } else {
                    val chosen = comparison?.landmark?.heightCm ?: usual ?: return@forEach
                    assertTrue(height > chosen, "${region.code} at $height")
                    assertTrue(chosen * 2 >= (usual ?: 0L), "${region.code} at $height names $chosen over $usual")
                }
                val beaten = comparison?.takeIf { it !is YearReviewHeightComparison.Percent }?.landmark
                assertEquals(yearReviewFairLocal(height, landmarks), beaten, "${region.code} at $height")
            }
        }
    }

    @Test
    fun aSmallLocalThingGivesWayToATallerUsualOne() {
        val eurozone = yearReviewLocals("PT", "EUR").landmarks
        val britain = yearReviewLocals("GB", "GBP").landmarks

        assertNull(yearReviewCompare(5_660, eurozone))
        assertEquals(YearReviewLandmark.BLUE_WHALE_LENGTH, yearReviewTallestBeaten(5_660))
        assertEquals(3_000, yearReviewCompare(6_890, britain)?.landmark?.heightCm)
    }

    @Test
    fun theFactsThemselvesPassOverAShortLocalThing() {
        val there = open.copy(currencyCode = "EUR", regionCode = "PT")
        val coffees = report(purchaseCount = 0, purchaseDayCount = 0, coffeePurchases = 300, diningMinor = 0)
        val spent = report(purchaseCount = 0, purchaseDayCount = 0, coffeePurchases = 0, diningMinor = 0)

        val cups = yearReviewFacts(coffees, there).filterIsInstance<YearReviewFact.CupStack>().single()
        val coins = yearReviewFacts(spent.copy(spendingMinor = 2_430_000), there).filterIsInstance<YearReviewFact.Coins>().single()

        assertNull(cups.local)
        assertEquals(YearReviewLandmark.BLUE_WHALE_LENGTH, cups.tallerThan)
        assertNull(coins.comparison)
        assertEquals(YearReviewLandmark.BLUE_WHALE_LENGTH, coins.tallerThan)
    }

    @Test
    fun coinsFollowTheCurrencyAndStayOutWhileAmountsAreHidden() {
        val report = report(purchaseCount = 0, purchaseDayCount = 0, coffeePurchases = 0, diningMinor = 0)
        val year = report.copy(spendingMinor = 5_473_100)
        val there = open.copy(currencyCode = "EUR", regionCode = "")
        val stack = YearReviewFact.Coins(coin("EUR"), YearReviewCoinPile(54_731, heightCm = 12_752))

        assertEquals(listOf(stack), yearReviewFacts(year, there))
        assertEquals(YearReviewLandmark.BLUE_WHALE_LENGTH, stack.tallerThan)
        assertTrue(yearReviewFacts(year, there.copy(amountsHidden = true)).isEmpty())
        assertTrue(yearReviewFacts(year, there.copy(currencyCode = "")).isEmpty())
    }

    @Test
    fun coinsAreComparedWithTheLandmarksOfTheRegionAlone() {
        val report = report(purchaseCount = 0, purchaseDayCount = 0, coffeePurchases = 0, diningMinor = 0)
        val year = report.copy(spendingMinor = 5_473_100)
        val france = open.copy(currencyCode = "EUR", regionCode = "FR")
        val fact = yearReviewFacts(year, france).filterIsInstance<YearReviewFact.Coins>().single()

        assertEquals(4_877, (fact.comparison as? YearReviewHeightComparison.Taller)?.landmark?.heightCm)
    }

    @Test
    fun aCoinWithoutAThicknessIsWeighed() {
        assertNull(yearReviewCoinPile(42_000, coin("EUR")))
        assertEquals(YearReviewCoinPile(430, heightCm = 100), yearReviewCoinPile(43_000, coin("EUR")))
        assertNull(yearReviewCoinPile(161_800, coin("INR")))
        assertEquals(YearReviewCoinPile(1_619, weightGrams = 5_002), yearReviewCoinPile(161_900, coin("INR")))
        assertEquals(
            listOf("USD", "JPY", "INR", "AUD", "NZD", "MXN", "DKK", "PLN").sorted(),
            yearReviewCoins.filter { it.thicknessMicrometres == null }.map { it.currencyCode }.sorted(),
        )
        assertEquals(23_300_000, yearReviewCoinPile(10_000_000_000, coin("EUR"))?.heightCm)
    }

    @Test
    fun longHeightsAndWeightsUseThePhonesUnits() {
        assertFalse(yearReviewIsLong(99_999, feet = false))
        assertTrue(yearReviewIsLong(100_000, feet = false))
        assertFalse(yearReviewIsLong(100_000, feet = true))
        assertEquals(128, yearReviewLongTenths(1_275_232, feet = false))
        assertEquals(10, yearReviewLongTenths(160_934, feet = true))
        assertEquals(169, yearReviewWholeWeight(169_400, pounds = false))
        assertEquals(373, yearReviewWholeWeight(169_400, pounds = true))
    }

    private fun landmark(heightCm: Long) =
        YearReviewLocalLandmark(
            heightCm,
            yearReviewRegions
                .first()
                .landmarks
                .first()
                .name,
        )

    private fun coin(currencyCode: String) = yearReviewCoins.first { it.currencyCode == currencyCode }

    @Test
    fun aCupStackNamesALocalLandmarkOnlyWhenTallerThanIt() {
        val local = landmark(1_224)
        val tables = YearReviewTables(regions = listOf(YearReviewRegion("US", "USD", landmarks = listOf(local))))
        val level = report(purchaseCount = 0, purchaseDayCount = 0, coffeePurchases = 102, diningMinor = 0)
        val taller = report(purchaseCount = 0, purchaseDayCount = 0, coffeePurchases = 103, diningMinor = 0)

        assertEquals(listOf(YearReviewFact.CupStack(102, tea = false)), yearReviewFacts(level, open, tables))
        assertEquals(listOf(YearReviewFact.CupStack(103, tea = false, local)), yearReviewFacts(taller, open, tables))
    }

    @Test
    fun habitsNeedEnoughToBeWorthSayingAndTurnWithTheYear() {
        val quiet = report(purchaseCount = 0, purchaseDayCount = 0, coffeePurchases = 0, diningMinor = 0)
        val busy = quiet.copy(habits = YearReviewHabits(longestQuietDays = 9, mostPurchasesInADay = 7))
        val dull = quiet.copy(habits = YearReviewHabits(longestQuietDays = 2, mostPurchasesInADay = 4))

        assertTrue(yearReviewFacts(dull, open).isEmpty())
        assertEquals(
            listOf(YearReviewFact.QuietStreak(9), YearReviewFact.MostInADay(7)),
            yearReviewFacts(busy.copy(year = 2026), open),
        )
        assertEquals(
            listOf(YearReviewFact.MostInADay(7), YearReviewFact.QuietStreak(9)),
            yearReviewFacts(busy.copy(year = 2027), open),
        )
    }

    @Test
    fun quietDaysAreCountedBetweenPurchasesAndWeekendsNeedFiftyOfThem() {
        assertEquals(4, yearReviewLongestQuietRun(listOf(10, 3, 5, 10)))
        assertEquals(0, yearReviewLongestQuietRun(listOf(7)))
        assertEquals(3, yearReviewMostInOneDay(listOf(1, 2, 2, 2)))
        assertEquals(40, yearReviewWeekendPercent(listOf(6, 6, 6, 6, 6, 10, 10)))
        assertNull(yearReviewWeekendPercent(listOf(1, 1, 1, 1, 1, 10, 10)))
    }

    @Test
    fun aCupStackIsOnlyTallerThanWhatItTrulyPasses() {
        assertNull(YearReviewFact.CupStack(25, tea = false).tallerThan)
        assertEquals(YearReviewLandmark.BASKETBALL_HOOP, YearReviewFact.CupStack(50, tea = false).tallerThan)
        assertEquals(YearReviewLandmark.GIRAFFE, YearReviewFact.CupStack(70, tea = false).tallerThan)
        assertEquals(YearReviewLandmark.BLUE_WHALE_LENGTH, YearReviewFact.CupStack(276, tea = false).tallerThan)
    }

    private fun yearOf(
        income: Long,
        spending: Long,
        cardDebtGrew: Boolean? = false,
    ) = report(purchaseCount = 0, purchaseDayCount = 0, coffeePurchases = 0, diningMinor = 0)
        .copy(incomeMinor = income, spendingMinor = spending, cardDebtGrew = cardDebtGrew)

    private fun hardYear(
        income: Long,
        spending: Long,
        cardDebtGrew: Boolean? = false,
        unconverted: Set<String> = emptySet(),
    ) = yearReviewHardYear(
        yearOf(income, spending, cardDebtGrew).copy(unconvertedTransactionCurrencies = unconverted),
    )

    private fun clearlyGood(
        income: Long,
        spending: Long,
        cardDebtGrew: Boolean? = false,
        unconverted: Set<String> = emptySet(),
    ) = yearReviewClearlyGoodYear(
        yearOf(income, spending, cardDebtGrew).copy(unconvertedTransactionCurrencies = unconverted),
    )

    private fun treats(
        report: YearReviewFigures,
        privacy: YearReviewFactPrivacy,
    ) = yearReviewFacts(report, privacy).filterIsInstance<YearReviewFact.LocalTreats>()

    private fun report(
        purchaseCount: Int,
        purchaseDayCount: Int,
        coffeePurchases: Int,
        diningMinor: Long,
        debtReductionMinor: Long? = null,
    ) = YearReviewFigures(
        year = 2026,
        throughDate = "2026-12-31",
        incomeMinor = CLEARLY_GOOD_INCOME,
        spendingMinor = diningMinor,
        purchaseCount = purchaseCount,
        purchaseDayCount = purchaseDayCount,
        months = emptyList(),
        categories = emptyList(),
        allCategorySpending = listOf(YearReviewCategory("dining", "Dining out", diningMinor)),
        categoryPurchaseCounts = listOf(YearReviewCategoryPurchaseCount("coffee", "Coffee", coffeePurchases)),
        debtBalanceReductionMinor = debtReductionMinor,
        cardDebtGrew = false,
        payees = emptyList(),
        largestPurchases = emptyList(),
        smallestPurchase = null,
        mostExpensiveDay = null,
        leastExpensiveDay = null,
        weekdayPurchaseCounts = emptyList(),
        busiestDay = null,
        previousYear = null,
        netWorthChangeMinor = null,
        accountClassChanges = emptyList(),
        unconvertedTransactionCurrencies = emptySet(),
        missingRateCurrencies = emptySet(),
    )
}

private const val CLEARLY_GOOD_INCOME = 100_000_000L
