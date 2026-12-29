package app.tandemforactual.ui.feature.insights

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class YearReviewRegularBillsTest {
    @Test
    fun aSimilarAmountMostMonthsIsABillAndItsOneOffIsNot() {
        val rent = (1..6).map { paid("rent$it", "landlord", it, 100_000) }
        val deposit = paid("deposit", "landlord", 2, 250_000)

        assertEquals(rent.map { it.id }.toSet(), yearReviewRegularBills(rent + deposit, emptySet()))
    }

    @Test
    fun aShopVisitedManyTimesAMonthIsNotABill() {
        val visits = (1..6).flatMap { month -> (1..4).map { paid("v$month-$it", "cafe", month, 500) } }

        assertEquals(emptySet(), yearReviewRegularBills(visits, emptySet()))
    }

    @Test
    fun aBillThatStartedMidYearIsJudgedFromItsFirstMonth() {
        val filler = (1..12).map { paid("f$it", null, it, 1_000) }
        val music = (8..12).map { paid("m$it", "music", it, 999) }

        assertEquals(music.map { it.id }.toSet(), yearReviewRegularBills(filler + music, emptySet()))
    }

    @Test
    fun withOnlyTwoMonthsOnlySchedulesCount() {
        val purchases = (1..2).map { paid("r$it", "landlord", it, 100_000) }

        assertEquals(setOf("r1"), yearReviewRegularBills(purchases, setOf("r1")))
    }

    @Test
    fun aQuarterlyPremiumIsABill() {
        val premiums = listOf("02-10", "05-11", "08-10", "11-09").map { on(it, "insurer", "2026-$it", 27_000) }

        assertEquals(premiums.map { it.id }.toSet(), yearReviewRegularBills(premiums, emptySet()))
    }

    @Test
    fun aHalfYearlyBillIsFoundWithTheYearBefore() {
        val earlier = listOf(on("old", "water", "2025-09-02", 8_000))
        val paid = listOf(on("spring", "water", "2026-03-03", 8_200), on("autumn", "water", "2026-09-01", 8_100))

        assertEquals(setOf("spring", "autumn"), yearReviewRegularBills(paid, emptySet(), earlier))
    }

    @Test
    fun aYearlyFeeIsABillOnlyWithTheYearBefore() {
        val fee = listOf(on("new", "club", "2026-04-02", 12_000))

        assertEquals(emptySet(), yearReviewRegularBills(fee, emptySet()))
        assertEquals(setOf("new"), yearReviewRegularBills(fee, emptySet(), listOf(on("old", "club", "2025-04-01", 12_000))))
    }

    @Test
    fun irregularVisitsAreNotABill() {
        val filler = (1..12).map { paid("f$it", null, it, 1_000) }
        val dinners = listOf("01-04", "01-29", "05-17", "06-02", "10-21").map { on(it, "bistro", "2026-$it", 6_000) }
        val earlier = listOf(on("old", "bistro", "2025-07-14", 6_000))

        assertEquals(emptySet(), yearReviewRegularBills(filler + dinners, emptySet(), earlier))
    }

    @Test
    fun aVisitBetweenEvenlySpacedOnesBreaksTheRhythm() {
        val filler = (1..12).map { paid("f$it", null, it, 1_000) }
        val visits = listOf("01-10", "04-11", "05-02", "07-11").map { on(it, "outfitter", "2026-$it", 9_000) }

        assertEquals(emptySet(), yearReviewRegularBills(filler + visits, emptySet()))
    }

    @Test
    fun twoPaymentsHalfAYearApartAreNotABill() {
        val stays = listOf(on("a", "hotel", "2026-02-01", 40_000), on("b", "hotel", "2026-08-02", 40_000))

        assertEquals(emptySet(), yearReviewRegularBills(stays, emptySet()))
    }

    @Test
    fun placesLeaveBillsOutWhileThreeRemain() {
        val places = yearReviewPlaces(payees("landlord" to 600, "a" to 50, "b" to 40, "c" to 30), mapOf("landlord" to 600L), 5)

        assertTrue(places.billsLeftOut)
        assertEquals(listOf("a", "b", "c"), places.payees.map { it.id })
    }

    @Test
    fun withFewerThanThreePlacesLeftThePageKeepsTheBills() {
        val places = yearReviewPlaces(payees("landlord" to 600, "a" to 50, "b" to 40), mapOf("landlord" to 600L), 5)

        assertFalse(places.billsLeftOut)
        assertEquals(listOf("landlord", "a", "b"), places.payees.map { it.id })
    }

    @Test
    fun aCategoryKeepsItsColourAndOthersCountOn() {
        assertEquals(1, yearReviewColorIndex("food", listOf("rent", "food"), 0))
        assertEquals(3, yearReviewColorIndex(null, listOf("rent", "food"), 1))
    }

    private fun paid(
        id: String,
        payee: String?,
        month: Int,
        amount: Long,
    ) = on(id, payee, "2026-${month.toString().padStart(2, '0')}-05", amount)

    private fun on(
        id: String,
        payee: String?,
        date: String,
        amount: Long,
    ) = YearReviewPaidPurchase(id, payee, date, amount)

    private fun payees(vararg amounts: Pair<String, Long>) = amounts.map { YearReviewPayee(it.first, it.first, it.second) }
}
