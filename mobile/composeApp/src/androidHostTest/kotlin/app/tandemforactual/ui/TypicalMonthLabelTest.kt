package app.tandemforactual.ui

import app.tandemforactual.data.counting.AccountClass
import app.tandemforactual.data.counting.CountedAccount
import app.tandemforactual.data.counting.CountedCategory
import app.tandemforactual.data.counting.CountedTransaction
import app.tandemforactual.data.counting.CountingBook
import app.tandemforactual.data.counting.CountingCurrency
import app.tandemforactual.data.counting.CountingOptions
import app.tandemforactual.data.planning.MonthMoney
import app.tandemforactual.data.planning.MonthStart
import app.tandemforactual.data.planning.TypicalMonth
import app.tandemforactual.data.planning.TypicalMonthSource
import app.tandemforactual.ui.core.format.pluralUiText
import app.tandemforactual.ui.core.format.uiText
import app.tandemforactual.ui.core.state.AppCounting
import app.tandemforactual.ui.feature.planning.missingRates
import app.tandemforactual.ui.feature.planning.typicalMonth
import app.tandemforactual.ui.feature.planning.typicalMonthLabel
import app.tandemforactual.ui.generated.resources.Res
import app.tandemforactual.ui.generated.resources.planning_typical_average
import app.tandemforactual.ui.generated.resources.planning_typical_from_month
import app.tandemforactual.ui.generated.resources.planning_typical_last_month
import app.tandemforactual.ui.generated.resources.planning_typical_so_far
import kotlin.test.Test
import kotlin.test.assertEquals

class TypicalMonthLabelTest {
    private val money = MonthMoney(100, 50)

    @Test
    fun namesWhereTheFiguresComeFrom() {
        assertEquals(
            uiText(Res.string.planning_typical_from_month, "October 2026"),
            typicalMonthLabel(TypicalMonth(money, TypicalMonthSource.CHOSEN_MONTH, 0, emptyMap()), "October 2026"),
        )
        assertEquals(
            uiText(Res.string.planning_typical_last_month),
            typicalMonthLabel(TypicalMonth(money, TypicalMonthSource.RECENT_FULL_MONTHS, 1, emptyMap()), "November 2026"),
        )
        assertEquals(
            pluralUiText(Res.plurals.planning_typical_average, 3, 3),
            typicalMonthLabel(TypicalMonth(money, TypicalMonthSource.RECENT_FULL_MONTHS, 3, emptyMap()), "November 2026"),
        )
        assertEquals(
            uiText(Res.string.planning_typical_so_far, "November 2026"),
            typicalMonthLabel(TypicalMonth(money, TypicalMonthSource.MONTH_SO_FAR, 0, emptyMap()), "November 2026"),
        )
    }

    @Test
    fun aTypicalMonthIsCountedFromTheBudgetsOwnPeriods() {
        val counting =
            AppCounting(
                CountingBook(
                    mapOf("checking" to CountedAccount("checking", false, false, AccountClass.EVERYDAY, null)),
                    mapOf("food" to CountedCategory("food", false, false, false), "pay" to CountedCategory("pay", true, false, false)),
                    listOf(
                        CountedTransaction("a", "checking", "2026-10-26", -1_000, "food", null, false, false),
                        CountedTransaction("b", "checking", "2026-11-03", 4_000, "pay", null, false, false),
                        CountedTransaction("c", "checking", "2026-11-26", -300, "food", null, false, false),
                    ),
                ),
                CountingCurrency("USD", emptyList()),
                CountingOptions(),
                MonthStart(25, previousWorkingDay = false),
            )
        assertEquals(
            TypicalMonth(MonthMoney(4_000, 1_000), TypicalMonthSource.RECENT_FULL_MONTHS, 1, emptyMap()),
            counting.typicalMonth("2026-11", "2026-11-28"),
        )
        assertEquals(
            TypicalMonth(MonthMoney(0, 1_000), TypicalMonthSource.MONTH_SO_FAR, 0, emptyMap()),
            counting.typicalMonth("2026-10", "2026-10-28"),
        )
    }

    @Test
    fun missingRatesNameEachCurrencyOnce() {
        val typical = TypicalMonth(money, TypicalMonthSource.MONTH_SO_FAR, 0, mapOf("JPY" to -100L, "" to -5L))
        assertEquals(listOf("EUR", "JPY"), typical.missingRates(listOf("JPY", "EUR")))
    }
}
