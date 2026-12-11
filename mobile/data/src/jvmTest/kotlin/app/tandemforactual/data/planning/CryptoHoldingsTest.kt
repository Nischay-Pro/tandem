package app.tandemforactual.data.planning

import androidx.room3.Room
import app.tandemforactual.data.database.TandemDatabase
import app.tandemforactual.data.database.openTandemDatabase
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import kotlinx.serialization.json.JsonObject

class CryptoHoldingsTest {
    private fun holding(
        id: String = "c-1",
        quantity: String = "0.5",
        accountId: String? = null,
        manual: Long? = null,
        price: String? = "40000",
        name: String = "Bitcoin",
    ) = CryptoHolding(id, "90", "BTC", name, quantity, accountId, manual, price, 1_000L)

    private val usdToEur = ExchangeRate("USD", "EUR", "0.9", "2026-12-01")

    @Test
    fun aHoldingRoundTripsThroughItsRecordAndToleratesMissingFields() {
        val full = holding(accountId = "wallet", manual = 12_345)
        assertEquals(full, CryptoHolding.fromJson("c-1", full.toJson()))
        val bare = CryptoHolding("c-2", "", "", "", "0", null, null, null, null)
        assertEquals(bare, CryptoHolding.fromJson("c-2", JsonObject(emptyMap())))
        assertEquals(setOf("coinId", "symbol", "name", "quantity"), bare.toJson().keys)
        val blanks = holding(accountId = "", price = "").toJson()
        assertNull(CryptoHolding.fromJson("c-1", blanks).accountId)
        assertNull(CryptoHolding.fromJson("c-1", blanks).priceUsd)
    }

    @Test
    fun multipliesQuantityByPriceInCents() {
        assertEquals(2_000_000L, CryptoMath.usdMinor("0.5", "40000"))
        assertEquals(1L, CryptoMath.usdMinor("1000", "1.0e-5"))
        assertNull(CryptoMath.usdMinor("lots", "1"))
        assertNull(CryptoMath.usdMinor("1", "free"))
        assertNull(CryptoMath.usdMinor("-1", "1"))
        assertNull(CryptoMath.usdMinor("1e300", "1e300"))
        assertNull(CryptoMath.usdMinor("1e16", "1"))
    }

    @Test
    fun valuesAtTheMarketInTheBudgetCurrencyOrDollarsWithoutARate() {
        val market = CryptoMath.value(holding(), marketPrices = true, "EUR", listOf(usdToEur))
        assertEquals(CryptoValue(holding(), 1_800_000, "EUR", CryptoValueSource.MARKET), market)
        val dollars = CryptoMath.value(holding(), marketPrices = true, "EUR", emptyList())
        assertEquals(CryptoValue(holding(), 2_000_000, "USD", CryptoValueSource.MARKET), dollars)
        val usdBudget = CryptoMath.value(holding(), marketPrices = true, "USD", emptyList())
        assertEquals("USD", usdBudget.currency)
        assertEquals(2_000_000L, usdBudget.valueMinor)
    }

    @Test
    fun withPricesOffOnlyTheEnteredValueCounts() {
        val manual = holding(manual = 50_000)
        assertEquals(CryptoValue(manual, 50_000, "EUR", CryptoValueSource.MANUAL), CryptoMath.value(manual, false, "EUR", listOf(usdToEur)))
        assertEquals(CryptoValue(holding(), null, null, CryptoValueSource.NONE), CryptoMath.value(holding(), false, "EUR", emptyList()))
        val unpriced = holding(price = null, manual = 7)
        assertEquals(CryptoValueSource.MANUAL, CryptoMath.value(unpriced, true, "EUR", emptyList()).source)
        val broken = holding(price = "x")
        assertEquals(CryptoValueSource.NONE, CryptoMath.value(broken, true, "EUR", emptyList()).source)
    }

    @Test
    fun addsUpValuesPerCurrency() {
        val values =
            listOf(
                CryptoMath.value(holding("a"), true, "EUR", listOf(usdToEur)),
                CryptoMath.value(holding("b", manual = 100), false, "EUR", emptyList()),
                CryptoMath.value(holding("c"), true, "EUR", emptyList()),
                CryptoMath.value(holding("d"), false, "EUR", emptyList()),
            )
        assertEquals(mapOf("EUR" to 1_800_100L, "USD" to 2_000_000L), CryptoMath.totals(values))
    }

    @Test
    fun valuesALinkedAccountInItsOwnCurrency() {
        val linked = listOf(holding("a", accountId = "w"), holding("b", quantity = "1", manual = 1_000, price = null))
        assertEquals(2_001_111L, CryptoMath.accountValueMinor(linked, true, "USD", "EUR", listOf(usdToEur)))
        assertEquals(1_801_000L, CryptoMath.accountValueMinor(linked, true, "EUR", "EUR", listOf(usdToEur)))
        assertNull(CryptoMath.accountValueMinor(emptyList(), true, "EUR", "EUR", emptyList()))
        assertNull(CryptoMath.accountValueMinor(linked, false, "EUR", "EUR", emptyList()))
        assertNull(CryptoMath.accountValueMinor(linked, true, "GBP", "EUR", listOf(usdToEur)))
    }

    @Test
    fun theStoreKeepsHoldingsAsPlanningRecords(): Unit =
        runBlocking {
            val db = openTandemDatabase(Room.inMemoryDatabaseBuilder<TandemDatabase>().setQueryCoroutineContext(Dispatchers.IO))
            try {
                val store = PlanningStore(db.planningRecordDao(), "budget-1", PlanningCipher(PlanningCipher.newKey())) { 1L }
                val eth = holding("c-2", name = "ethereum")
                val btc = holding("c-1")
                val cold = holding("c-0", name = "bitcoin")
                store.saveCryptoHolding(eth)
                store.saveCryptoHolding(btc)
                store.saveCryptoHolding(cold)
                assertEquals(listOf(cold, btc, eth), store.cryptoHoldings().first())
                assertTrue(PlanningStore.isBackedUp(CryptoHolding.TYPE))
                store.deleteCryptoHolding("c-1")
                assertEquals(listOf(cold, eth), store.cryptoHoldings().first())
            } finally {
                db.close()
            }
        }
}
