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
}
