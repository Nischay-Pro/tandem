package app.tandemforactual.watch

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

class WatchCodecTest {
    private fun summary(
        nameLength: Int = 12,
        state: WatchState = WatchState.VISIBLE,
    ): WatchSummary {
        val name = "N".repeat(nameLength)
        return WatchSummary(
            version = WatchSummary.VERSION,
            state = state,
            budgetName = "Household $name",
            sentAtEpochMs = 1_800_000_000_000,
            syncedAtEpochMs = 1_799_999_000_000,
            toBudgetMinor = 12_345,
            leftToSpendMinor = 98_765,
            categories =
                (1..8).map { index ->
                    WatchCategory(
                        id = "category-$index-0000-0000-0000-000000000000",
                        name = "Category $index $name",
                        budgetedMinor = 50_000,
                        spentMinor = 20_000L * index,
                        leftMinor = 50_000 - 20_000L * index,
                        recent = (1..5).map { WatchTransaction("Payee $it $name", -1_234L * it, "2026-11-2$it") },
                    )
                },
            quickCategories = (1..8).map { WatchChoice("recent-$it-0000-0000-0000-000000000000", "Recent $it $name") },
            recentPayees = (1..8).map { "Payee $it $name" },
            accountName = "Everyday $name",
            bills = (1..5).map { WatchBill("Bill $it $name", "2026-12-0$it", -9_900L * it) },
        )
    }

    @Test
    fun aTypicalSummaryKeepsEverythingWithinTheLimit() {
        val typical = summary()
        val bytes = WatchCodec.encode(typical)

        assertTrue(bytes.size <= WatchCodec.MAX_SUMMARY_BYTES, "${bytes.size} bytes")
        val decoded = assertNotNull(WatchCodec.decodeSummary(bytes))
        assertEquals(WatchSummary.MAX_CATEGORIES, decoded.categories.size)
        assertEquals(WatchSummary.MAX_BILLS, decoded.bills.size)
        assertEquals(typical.leftToSpendMinor, decoded.leftToSpendMinor)
        assertEquals("Category 1 ${"N".repeat(12)}", decoded.categories.first().name)
    }

    @Test
    fun aRangeARoughAmountAndTheCountOfMoreBillsSurviveTheTrip() {
        val sent =
            summary().copy(
                bills =
                    listOf(
                        WatchBill("Power", "2026-12-02", -9_000, -5_000),
                        WatchBill("Water", "2026-12-03", -4_000, approximate = true),
                    ),
                billsMore = 4,
            )

        val decoded = assertNotNull(WatchCodec.decodeSummary(WatchCodec.encode(sent)))

        assertEquals(-5_000L, decoded.bills[0].amountHighMinor)
        assertTrue(decoded.bills[1].approximate)
        assertEquals(4, decoded.billsMore)
    }

    @Test
    fun anOlderSummaryWithoutTheNewFieldsStillReads() {
        val decoded = assertNotNull(WatchCodec.decodeSummary(WatchCodec.encode(summary())))

        assertEquals(0, decoded.billsMore)
        assertFalse(decoded.bills.first().approximate)
    }

    @Test
    fun longNamesAreTrimmedUntilTheSummaryFits() {
        val bytes = WatchCodec.encode(summary(nameLength = 400))

        assertTrue(bytes.size <= WatchCodec.MAX_SUMMARY_BYTES, "${bytes.size} bytes")
        val decoded = assertNotNull(WatchCodec.decodeSummary(bytes))
        assertEquals(98_765, decoded.leftToSpendMinor)
        assertTrue(decoded.categories.all { it.recent.isEmpty() })
    }

    @Test
    fun aSummaryFromANewerPhoneIsIgnoredButExtraFieldsAreNot() {
        val newer = """{"v":2,"st":"ok","bn":"Home","at":1}""".encodeToByteArray()
        val extra = """{"v":1,"st":"locked","bn":"Home","at":1,"later":true}""".encodeToByteArray()

        assertNull(WatchCodec.decodeSummary(newer))
        assertEquals(WatchState.LOCKED, WatchCodec.decodeSummary(extra)?.state)
        assertNull(WatchCodec.decodeSummary("not json".encodeToByteArray()))
    }

    @Test
    fun theBudgetTagTravelsInTheSummaryAndAnOldSummaryHasNone() {
        val tagged = summary().copy(budgetTag = "tag-1")
        val old = """{"v":1,"st":"ok","bn":"Home","at":1}""".encodeToByteArray()

        assertEquals("tag-1", WatchCodec.decodeSummary(WatchCodec.encode(tagged))?.budgetTag)
        assertNull(WatchCodec.decodeSummary(old)?.budgetTag)
    }

    @Test
    fun numbersWithAnUnclosedQuoteAreIgnored() {
        val quoted = """{"v":1,"st":"ok","bn":"Home","at":"\"8"}"""
        val cutShort = """{"v":1,"st":"ok","bn":"Home","at":"8"""
        val queue = """[{"e":{"id":"a","a":"\"8","at":1}}]"""

        assertNull(WatchCodec.decodeSummary(quoted.encodeToByteArray()))
        assertNull(WatchCodec.decodeSummary(cutShort.encodeToByteArray()))
        assertTrue(WatchCodec.decodeQueue(queue).isEmpty())
    }

    @Test
    fun aSummaryThatCannotFitKeepsOnlyItsShortenedName() {
        val oversized =
            summary(nameLength = 40).copy(
                bills = listOf(WatchBill("Rent", "d".repeat(WatchCodec.MAX_SUMMARY_BYTES))),
                money = WatchMoneyFormat(group = "g".repeat(WatchCodec.MAX_SUMMARY_BYTES)),
            )

        val fitted = WatchCodec.fitted(oversized)

        assertTrue(fitted.categories.isEmpty())
        assertTrue(fitted.bills.isEmpty())
        assertNull(fitted.accountName)
        assertEquals(18, fitted.budgetName.length)
        assertTrue(WatchCodec.encode(oversized).size <= WatchCodec.MAX_SUMMARY_BYTES)
    }

    @Test
    fun pinnedCategoriesComeFirstInTheQuickAddChoices() {
        val choices =
            summary()
                .copy(
                    categories = listOf(WatchCategory("a", "Food")),
                    quickCategories = listOf(WatchChoice("a", "Food"), WatchChoice("b", "Fuel")),
                ).categoryChoices

        assertEquals(listOf("a", "b"), choices.map { it.id })
    }
}
