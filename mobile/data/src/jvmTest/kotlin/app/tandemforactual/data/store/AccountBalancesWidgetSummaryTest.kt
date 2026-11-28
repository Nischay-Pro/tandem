package app.tandemforactual.data.store

import androidx.room3.Room
import app.tandemforactual.data.database.TandemDatabase
import app.tandemforactual.data.database.openTandemDatabase
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.runBlocking

class AccountBalancesWidgetSummaryTest {
    @Test
    fun chosenOpenAccountsShowTheirBalancesInTheOrderChosen() =
        runBlocking {
            val database = openTandemDatabase(Room.inMemoryDatabaseBuilder<TandemDatabase>().setQueryCoroutineContext(Dispatchers.IO))
            try {
                val repository = LocalBudgetRepository(database) { 1L }
                repository.applyFullSnapshot(
                    budgetId = "budget",
                    generation = "g",
                    cursor = "1",
                    expectedCheckpoint = null,
                    records =
                        listOf(
                            RemoteBudgetRecord("budget", "account", "checking", "r1", """{"id":"checking","name":"Checking"}""", "g"),
                            RemoteBudgetRecord("budget", "account", "card", "r2", """{"id":"card","name":"Card"}""", "g"),
                            RemoteBudgetRecord("budget", "account", "old", "r3", """{"id":"old","name":"Old","closed":true}""", "g"),
                            RemoteBudgetRecord(
                                "budget",
                                "transaction",
                                "shop",
                                "r4",
                                """{"date":"2026-11-02","account":"card","amount":-4050}""",
                                "g",
                                recordDate = "2026-11-02",
                                accountId = "card",
                                amountMinor = -4050,
                            ),
                        ),
                )
                val open = mapOf("selectedBudgetId" to "budget", "selectedBudget" to "Home")
                val summary = accountBalancesWidgetSummary(repository, open, listOf("card", "old", "gone", "checking", "card"))!!
                assertEquals(listOf("Card", "Checking"), summary.accounts.map { it.name })
                assertEquals(-4_050L, summary.accounts.first().balanceMinor)
                assertTrue(
                    accountBalancesWidgetSummary(repository, open + ("privacyModeEnabled" to "true"), listOf("card"))!!.amountsHidden,
                )
                assertNull(accountBalancesWidgetSummary(repository, emptyMap(), listOf("card")))
            } finally {
                database.close()
            }
        }
}
