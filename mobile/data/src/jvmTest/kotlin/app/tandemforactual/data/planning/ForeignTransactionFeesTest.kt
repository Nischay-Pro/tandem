package app.tandemforactual.data.planning

import androidx.room3.Room
import app.tandemforactual.data.database.TandemDatabase
import app.tandemforactual.data.database.openTandemDatabase
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive

class ForeignTransactionFeesTest {
    private val card = ForeignTransactionFee("visa", 300, 50, ForeignFeeSplit.SEPARATE, "fees")

    @Test
    fun takesAPercentOfTheConvertedAmountRoundingHalvesAwayFromZero() {
        assertEquals(138L, foreignTransactionFeeMinor(4_590, 300, 0))
        assertEquals(2L, foreignTransactionFeeMinor(50, 300, 0))
        assertEquals(1L, foreignTransactionFeeMinor(49, 300, 0))
        assertEquals(-138L, foreignTransactionFeeMinor(-4_590, 300, 0))
        assertEquals(1_000_000_000_000L, foreignTransactionFeeMinor(1_000_000_000_000L, 20_000, 0))
        assertEquals(0L, foreignTransactionFeeMinor(4_590, -5, 0))
    }

    @Test
    fun addsAFlatFeeAloneOrOnTopOfThePercent() {
        assertEquals(50L, foreignTransactionFeeMinor(4_590, 0, 50))
        assertEquals(188L, foreignTransactionFeeMinor(4_590, 300, 50))
        assertEquals(-188L, foreignTransactionFeeMinor(-4_590, 300, 50))
        assertEquals(138L, foreignTransactionFeeMinor(4_590, 300, -50))
        assertEquals(0L, foreignTransactionFeeMinor(0, 300, 50))
        assertEquals(0L, foreignTransactionFeeMinor(4_590, 0, 0))
    }

    @Test
    fun aCardsFeeRoundTripsThroughItsRecord() {
        assertEquals(card, ForeignTransactionFee.fromJson(card.toJson()))
        assertEquals("fxFee:visa", card.id)
        val bare = ForeignTransactionFee("visa", 0, 0, ForeignFeeSplit.UNSET, null)
        assertEquals(setOf("accountId", "percentBasisPoints", "flatMinor", "split"), bare.toJson().keys)
        assertEquals(bare, ForeignTransactionFee.fromJson(JsonObject(mapOf("accountId" to JsonPrimitive("visa")))))
        val odd =
            JsonObject(
                mapOf(
                    "accountId" to JsonPrimitive("visa"),
                    "percentBasisPoints" to JsonPrimitive(99_999),
                    "flatMinor" to JsonPrimitive(-5),
                    "split" to JsonPrimitive("sideways"),
                    "categoryId" to JsonPrimitive(""),
                ),
            )
        assertEquals(ForeignTransactionFee("visa", 10_000, 0, ForeignFeeSplit.UNSET, null), ForeignTransactionFee.fromJson(odd))
        assertNull(ForeignTransactionFee.fromJson(JsonObject(mapOf("accountId" to JsonPrimitive(" ")))))
        assertNull(ForeignTransactionFee.fromJson(JsonObject(emptyMap())))
        assertEquals(ForeignFeeSplit.INCLUDED, ForeignFeeSplit.fromKey("included"))
    }

    @Test
    fun knowsWhetherACardChargesAndWhetherAnythingIsSet() {
        val bare = ForeignTransactionFee("visa", 0, 0, ForeignFeeSplit.UNSET, null)
        assertFalse(bare.charges)
        assertFalse(bare.isSet)
        assertTrue(bare.copy(percentBasisPoints = 1).charges)
        assertTrue(bare.copy(flatMinor = 1).charges)
        assertTrue(bare.copy(split = ForeignFeeSplit.INCLUDED).isSet)
        assertFalse(bare.copy(split = ForeignFeeSplit.INCLUDED).charges)
        assertTrue(bare.copy(categoryId = "fees").isSet)
        assertTrue(bare.copy(flatMinor = 1).isSet)
    }

    @Test
    fun recentCurrenciesKeepTheNewestFiveWithoutRepeats() {
        val recent = RecentCurrencies(listOf("B", "C", "D", "E", "F"))
        assertEquals(listOf("A", "B", "C", "D", "E"), recent.using("A").codes)
        assertEquals(listOf("D", "B", "C", "E", "F"), recent.using("D").codes)
        assertEquals(listOf("EUR"), RecentCurrencies(listOf("", "EUR")).using("EUR").codes)
        assertEquals(recent, RecentCurrencies.fromJson(recent.toJson()))
        val messy = JsonObject(mapOf("codes" to JsonPrimitive(" USD,,EUR,USD,A,B,C,D")))
        assertEquals(listOf("USD", "EUR", "A", "B", "C"), RecentCurrencies.fromJson(messy).codes)
        assertEquals(emptyList(), RecentCurrencies.fromJson(JsonObject(emptyMap())).codes)
    }

    @Test
    fun theStoreKeepsFeesPerCardAndRecentCurrenciesForTheBudget(): Unit =
        runBlocking {
            val db = openTandemDatabase(Room.inMemoryDatabaseBuilder<TandemDatabase>().setQueryCoroutineContext(Dispatchers.IO))
            try {
                val store = PlanningStore(db.planningRecordDao(), "budget-1", PlanningCipher(PlanningCipher.newKey())) { 1L }
                store.saveForeignTransactionFee(card)
                assertEquals(listOf(card), store.foreignTransactionFees().first())
                assertTrue(PlanningStore.isBackedUp(ForeignTransactionFee.TYPE))
                store.saveForeignTransactionFee(
                    card.copy(percentBasisPoints = 0, flatMinor = 0, split = ForeignFeeSplit.UNSET, categoryId = null),
                )
                assertEquals(emptyList(), store.foreignTransactionFees().first())

                assertEquals(emptyList(), store.recentCurrencies().first())
                val history = store.history(50).changes.size
                store.useRecentCurrency("EUR")
                store.useRecentCurrency("JPY")
                store.useRecentCurrency("EUR")
                assertEquals(listOf("EUR", "JPY"), store.recentCurrencies().first())
                assertEquals(history, store.history(50).changes.size)
            } finally {
                db.close()
            }
        }
}
