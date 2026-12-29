package app.tandemforactual.ui.feature.insights

import kotlin.test.Test
import kotlin.test.assertEquals

class YearReviewWeekOrderTest {
    private val localeOrder = listOf(1, 2, 3, 4, 5, 6, 7)

    @Test
    fun theWeekStartsOnTheBudgetsFirstDay() {
        assertEquals(listOf(7, 1, 2, 3, 4, 5, 6), yearReviewWeekOrder(0, localeOrder))
        assertEquals(listOf(1, 2, 3, 4, 5, 6, 7), yearReviewWeekOrder(1, localeOrder))
        assertEquals(listOf(6, 7, 1, 2, 3, 4, 5), yearReviewWeekOrder(6, localeOrder))
    }

    @Test
    fun withoutABudgetSettingTheLocalesOrderIsUsed() {
        assertEquals(localeOrder, yearReviewWeekOrder(null, localeOrder))
    }
}
