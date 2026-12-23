package app.tandemforactual.data.store

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlinx.coroutines.runBlocking

class SplitPartIdPrefixTest : LocalBudgetRepositoryFixtures() {
    @Test
    fun aPartThatOnlyItsIdTiesToItsSplitIsNotCountedBesideTheSplit() =
        runBlocking {
            val database = newDatabase()
            try {
                val repository = LocalBudgetRepository(database) { 100L }

                fun record(
                    id: String,
                    amount: Long,
                    extra: String,
                ) = RemoteBudgetRecord(
                    BUDGET,
                    "transaction",
                    id,
                    "r-$id",
                    """{"id":"$id","account":"checking","date":"2026-11-20","amount":$amount$extra}""",
                    GENERATION,
                    "2026-11-20",
                    "checking",
                    null,
                    null,
                    amount,
                )
                repository.applySnapshot(
                    BUDGET,
                    GENERATION,
                    "c1",
                    listOf(
                        record("split", -1_000L, ""","isParent":true"""),
                        record("split/a", -600L, ""),
                        record("split/b", -400L, ""),
                    ),
                )

                assertEquals(-1_000L, repository.readAccountBalance(BUDGET, "checking"))
                assertEquals(
                    listOf("split/a", "split/b"),
                    database
                        .budgetRecordDao()
                        .findSplitChildren(BUDGET, "split")
                        .map { it.recordId }
                        .sorted(),
                )
            } finally {
                database.close()
            }
        }
}
