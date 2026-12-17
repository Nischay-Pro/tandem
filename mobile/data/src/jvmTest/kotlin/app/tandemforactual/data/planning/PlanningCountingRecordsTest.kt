package app.tandemforactual.data.planning

import androidx.room3.Room
import app.tandemforactual.data.counting.CountingOptions
import app.tandemforactual.data.database.TandemDatabase
import app.tandemforactual.data.database.openTandemDatabase
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive

class PlanningCountingRecordsTest {
    @Test
    fun everyChoiceRoundTripsAndAMissingOneIsActualsDefault() {
        val choices = CountingOptions(false, true, false, true, false, true)
        assertEquals(choices, CountingChoices.fromJson(CountingChoices.toJson(choices)))
        val flipped = CountingOptions(true, false, true, false, true, false)
        assertEquals(flipped, CountingChoices.fromJson(CountingChoices.toJson(flipped)))
        assertEquals(CountingOptions(), CountingChoices.fromJson(JsonObject(emptyMap())))
        assertEquals(
            CountingOptions(hiddenCategoriesInSpending = false),
            CountingChoices.fromJson(
                JsonObject(mapOf("hiddenCategoriesInSpending" to JsonPrimitive(false), "debtsInNetWorth" to JsonPrimitive("x"))),
            ),
        )
    }

    @Test
    fun theBudgetKeepsOneRecordOfItsChoices(): Unit =
        runBlocking {
            val database = openTandemDatabase(Room.inMemoryDatabaseBuilder<TandemDatabase>().setQueryCoroutineContext(Dispatchers.IO))
            try {
                val store = PlanningStore(database.planningRecordDao(), "b", PlanningCipher(PlanningCipher.newKey())) { 1L }
                assertEquals(CountingOptions(), store.countingOptions().first())
                store.save(CountingOptions(retirementInNetWorth = false))
                store.save(CountingOptions(cryptoInNetWorth = false))
                assertEquals(CountingOptions(cryptoInNetWorth = false), store.countingOptions().first())
                assertEquals(listOf(CountingChoices.TYPE), store.backupRecords().map { it.second })
            } finally {
                database.close()
            }
        }

    @Test
    fun thePlanGathersEveryChoiceKindCurrencyAndRate(): Unit =
        runBlocking {
            val database = openTandemDatabase(Room.inMemoryDatabaseBuilder<TandemDatabase>().setQueryCoroutineContext(Dispatchers.IO))
            try {
                val store = PlanningStore(database.planningRecordDao(), "b", PlanningCipher(PlanningCipher.newKey())) { 1L }
                val monthStart = MonthStart(15, false)
                assertEquals(CountingPlan.actual(monthStart, "EUR"), store.countingPlan(monthStart, "EUR"))
                store.save(CountingOptions(debtsInNetWorth = false))
                store.save(AccountKindChoice("house", AccountKind.MORTGAGE))
                store.save(RetirementProfile("au-super-concessional", listOf("super")))
                store.save(RetirementProfile("not-a-plan", listOf("other")))
                store.saveCryptoHolding(CryptoHolding("btc", "90", "BTC", "Bitcoin", "1", "coins", null, null, null))
                store.saveCryptoHolding(CryptoHolding("loose", "80", "ETH", "Ether", "1", null, null, null, null))
                store.save(AccountCurrency("travel", "USD"))
                val rate = ExchangeRate("USD", "EUR", "0.9", "2026-11-01")
                store.save(rate)
                assertEquals(
                    CountingPlan(
                        CountingOptions(debtsInNetWorth = false),
                        mapOf("house" to AccountKind.MORTGAGE),
                        mapOf("coins" to AccountKind.CRYPTO, "super" to AccountKind.RETIREMENT),
                        mapOf("travel" to "USD"),
                        listOf(rate),
                        monthStart,
                        "EUR",
                    ),
                    store.countingPlan(monthStart, "EUR"),
                )
            } finally {
                database.close()
            }
        }

    @Test
    fun accountsHoldingInvestmentsAreNotCrypto() {
        val holding = Holding("fund", "mixed", "Fund", "1", 0L)
        assertEquals(emptyMap(), planningLinkedKinds(emptyList(), listOf("mixed"), listOf(holding)))
    }
}
