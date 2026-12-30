package app.tandemforactual.ui.feature.insights

import app.tandemforactual.data.database.SearchableBudgetTransaction
import app.tandemforactual.data.planning.MonthStart
import app.tandemforactual.ui.core.state.CountingRecordSet
import app.tandemforactual.ui.core.state.RecordNameFallbacks
import app.tandemforactual.ui.core.state.RecordNames
import app.tandemforactual.ui.core.state.appCounting
import app.tandemforactual.ui.core.state.record
import kotlin.test.Test
import kotlin.test.assertEquals

class YearReviewPurchaseOrderTest {
    @Test
    fun oneOffPurchasesComeBeforeTheRegularBillsLargestFirst() {
        val rent = (1..6).map { paid("rent$it", "landlord", "2026-0$it-01", -180_000) }
        val figures =
            appCounting(
                rent + paid("small", "market", "2026-02-10", -2_000) + paid("repair", "garage", "2026-03-10", -90_000),
                CountingRecordSet(
                    listOf(record("category", "living", json = """{"cat_group":"living"}""")),
                    emptyList(),
                    emptyList(),
                    listOf(record("account", "checking", json = "{}")),
                ),
                emptyMap(),
                "USD",
                emptyList(),
                MonthStart(1, previousWorkingDay = false),
            ).yearReviewFigures(2026, "2026-12-31", RecordNames(emptyMap(), emptyMap(), emptyMap(), FALLBACKS))

        assertEquals(listOf("repair", "small"), figures.largestPurchases.take(2).map { it.id })
        assertEquals(8, figures.largestPurchases.size)
        assertEquals(listOf(true, true, false), figures.largestPurchases.take(3).map { it.oneOff })
    }

    @Test
    fun aPurchaseWithoutItsOwnPictureGetsABagRatherThanAGift() {
        assertEquals(YearReviewArt.SHOPPING_BAG, yearReviewPurchaseArt("Car maintenance", multipleCategories = false))
        assertEquals(YearReviewArt.SHOPPING_BAG, yearReviewPurchaseArt("Groceries", multipleCategories = true))
        assertEquals(YearReviewArt.BAG, yearReviewPurchaseArt("Groceries", multipleCategories = false))
    }

    private fun paid(
        id: String,
        payee: String,
        date: String,
        amount: Long,
    ) = SearchableBudgetTransaction(id, date, "checking", "living", payee, amount, null, null, null, null, null, true)

    private companion object {
        val FALLBACKS =
            RecordNameFallbacks("Uncategorized", "Deleted category", "No payee", "Deleted payee", "No account", "Deleted account")
    }
}
