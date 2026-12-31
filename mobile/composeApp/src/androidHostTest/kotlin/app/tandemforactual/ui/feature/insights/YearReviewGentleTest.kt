package app.tandemforactual.ui.feature.insights

import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onAllNodesWithTag
import app.tandemforactual.data.database.SearchableBudgetTransaction
import app.tandemforactual.data.planning.MonthStart
import app.tandemforactual.ui.core.state.AppState
import app.tandemforactual.ui.core.state.CountingRecordSet
import app.tandemforactual.ui.core.state.RecordNameFallbacks
import app.tandemforactual.ui.core.state.RecordNames
import app.tandemforactual.ui.core.state.appCounting
import app.tandemforactual.ui.core.state.record
import app.tandemforactual.ui.design.theme.AccentChoice
import app.tandemforactual.ui.design.theme.TandemTheme
import app.tandemforactual.ui.design.theme.ThemeMode
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotEquals
import org.junit.Rule
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.GraphicsMode

/** What the review holds back after a hard year, and what it no longer names once it is hidden. */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class YearReviewGentleTest {
    @get:Rule
    val composeTestRule = createComposeRule()

    private val good =
        yearReviewLayoutReport().copy(
            allCategorySpending = listOf(YearReviewCategory("dining", "Dining out", 310_000)),
            habits = YearReviewHabits(longestQuietDays = 9, mostPurchasesInADay = 8),
            weekdayPurchaseCounts = listOf(10, 10, 10, 10, 10, 40, 40),
        )
    private val hard = good.copy(incomeMinor = good.spendingMinor - 1_175_800)
    private val cardDebt = good.copy(cardDebtGrew = true)
    private val open = YearReviewFactPrivacy(namesHidden = false, amountsHidden = false, currencyCode = "USD", regionCode = "US")

    @Test
    fun noFactMakesAGameOfMoneySpentAfterAHardOrCardDebtYear() {
        val all = yearReviewFactCandidates(good, open)

        // A new kind of fact has to be placed in isJoke and be produced by this year.
        assertEquals(FACT_KINDS, all.map { it::class }.toSet().size)
        all.forEach { assertEquals(isJoke(it), it.jokesAboutSpending, "$it") }
        listOf(hard, cardDebt).forEach { year ->
            assertEquals(all.filterNot(::isJoke), yearReviewFactCandidates(year, open))
        }
    }

    @Test
    fun moneyKeptIsNoPraiseWhileTheCardsOweMore() {
        assertEquals(YearReviewEnding.Kept::class, yearReviewEnding(good)!!::class)
        assertNotEquals(YearReviewEnding.Kept::class, yearReviewEnding(cardDebt)!!::class)
    }

    @Test
    fun theFirstShopHasBuntingAfterAGoodYear() = assertNotEquals(0, buntingOn(good))

    @Test
    fun theFirstShopHasNoBuntingAfterAHardYear() = assertEquals(0, buntingOn(hard))

    @Test
    fun theFirstShopHasNoBuntingAfterACardDebtYear() = assertEquals(0, buntingOn(cardDebt))

    @Test
    fun theFirstShopHasNoBuntingAfterAYearThatCannotBeTold() = assertEquals(0, buntingOn(good.copy(incomeMinor = 0)))

    @Test
    fun aHiddenPurchaseNamesNoPlaceAndEveryTotalStillCountsIt() {
        val rows =
            listOf(
                row("repair", -128_400, "garage"),
                row("oil", -4_000, "garage"),
                row("flowers", -90_000, "florist"),
                row("bread", -6_000, "market"),
            )

        val before = figures(rows)
        val after = figures(rows, hidden = setOf("repair", "flowers"))

        assertEquals(listOf("garage", "florist", "market"), before.payees.map { it.id })
        assertEquals(listOf("market" to 6_000L, "garage" to 4_000L), after.payees.map { it.id to it.spendingMinor })
        assertFalse(after.payees.any { it.id == "florist" })
        assertEquals(before.spendingMinor, after.spendingMinor)
        assertEquals(before.purchaseCount, after.purchaseCount)
        assertEquals(before.months, after.months)
    }

    private fun isJoke(fact: YearReviewFact): Boolean =
        when (fact) {
            is YearReviewFact.Coins,
            is YearReviewFact.CupStack,
            is YearReviewFact.LocalTreats,
            -> true

            is YearReviewFact.DebtReduced,
            is YearReviewFact.QuietStreak,
            is YearReviewFact.MostInADay,
            is YearReviewFact.Weekends,
            is YearReviewFact.PurchaseDays,
            is YearReviewFact.Purchases,
            -> false
        }

    private fun buntingOn(report: YearReviewFigures): Int {
        composeTestRule.setContent {
            TandemTheme(ThemeMode.DARK, AccentChoice.ACTUAL_PURPLE, reduceMotion = true) {
                YearReviewPayeesPage(AppState(), report)
            }
        }
        composeTestRule.waitForIdle()
        return composeTestRule.onAllNodesWithTag(YEAR_REVIEW_BUNTING_TAG, useUnmergedTree = true).fetchSemanticsNodes().size
    }

    private fun figures(
        rows: List<SearchableBudgetTransaction>,
        hidden: Set<String> = emptySet(),
    ): YearReviewFigures =
        appCounting(
            rows,
            CountingRecordSet(
                listOf(record("category", "food", json = """{"cat_group":"living"}""")),
                emptyList(),
                emptyList(),
                listOf(record("account", "checking", json = "{}")),
            ),
            emptyMap(),
            "USD",
            emptyList(),
            MonthStart(1, previousWorkingDay = false),
        ).yearReviewFigures(
            2026,
            "2026-12-31",
            RecordNames(
                categories = emptyMap(),
                payees = mapOf("garage" to "Auto Repair Shop", "florist" to "Florist", "market" to "Corner Market"),
                accounts = emptyMap(),
                fallbacks = RecordNameFallbacks("None", "Deleted", "None", "Deleted", "None", "Deleted"),
            ),
            hidden = hidden,
        )

    private fun row(
        id: String,
        amount: Long,
        payee: String,
    ) = SearchableBudgetTransaction(id, "2026-03-04", "checking", "food", payee, amount, null, null, null, null, null, true)

    private companion object {
        const val FACT_KINDS = 9
    }
}
