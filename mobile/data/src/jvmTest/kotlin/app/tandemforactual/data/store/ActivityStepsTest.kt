package app.tandemforactual.data.store

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlinx.coroutines.runBlocking

/** What each row takes off an account's balance, as the balance before a row counts it. */
class ActivityStepsTest : LocalBudgetRepositoryFixtures() {
    private fun split(
        id: String,
        amount: Long,
        account: String,
        parentId: String? = null,
    ) = transaction(
        recordId = id,
        accountId = account,
        amountMinor = amount,
        bodyJson =
            listOfNotNull(
                """"id":"$id"""",
                """"amount":$amount""",
                if (parentId == null) """"isParent":true""" else """"parentId":"$parentId"""",
            ).joinToString(prefix = "{", postfix = "}", separator = ","),
    )

    @Test
    fun aSplitTakesItsTotalOffAtItsLastPartInItsAccountAndNothingAtTheOthers() =
        runBlocking {
            val database = newDatabase()
            try {
                val repository = LocalBudgetRepository(database) { 100L }
                repository.applySnapshot(
                    BUDGET,
                    GENERATION,
                    "c1",
                    listOf(
                        split("mortgage", -9_000L, "checking"),
                        split("mortgage-1", -4_000L, "checking", "mortgage"),
                        split("mortgage-2", -3_000L, "checking", "mortgage"),
                        split("mortgage-3", -2_000L, "savings", "mortgage"),
                        split("groceries", -500L, "checking"),
                    ),
                )
                val rows =
                    listOf("mortgage-1", "mortgage-2", "mortgage-3", "groceries").map {
                        checkNotNull(repository.findRecord(BUDGET, "transaction", it))
                    }

                val steps = repository.activitySteps(BUDGET, rows)

                assertEquals(-9_000L, steps.take(3).sum())
                assertEquals(1, steps.take(3).count { it == -9_000L })
                assertEquals(0L, steps[2])
                assertEquals(-500L, steps[3])
            } finally {
                database.close()
            }
        }

    @Test
    fun aRowWithoutAnAmountAPartWithoutItsSplitAndASplitWithoutATotalTakeNothingOff() =
        runBlocking {
            val database = newDatabase()
            try {
                val repository = LocalBudgetRepository(database) { 100L }
                repository.applySnapshot(
                    BUDGET,
                    GENERATION,
                    "c1",
                    listOf(
                        split("rent", -80_000L, "checking"),
                        split("rent-1", -80_000L, "checking", "rent"),
                        split("tuition", -1_000L, "checking"),
                        split("tuition-1", -1_000L, "checking", "tuition"),
                    ),
                )
                val records = database.budgetRecordDao()
                records.put(checkNotNull(records.find(BUDGET, "transaction", "tuition")).copy(amountMinor = null))
                val part = checkNotNull(repository.findRecord(BUDGET, "transaction", "rent-1"))
                val rows =
                    listOf(
                        part.copy(amountMinor = null, parentId = null),
                        part.copy(parentId = "closed-split"),
                        checkNotNull(repository.findRecord(BUDGET, "transaction", "tuition-1")),
                    )

                assertEquals(listOf(0L, 0L, 0L), repository.activitySteps(BUDGET, rows))
            } finally {
                database.close()
            }
        }
}
