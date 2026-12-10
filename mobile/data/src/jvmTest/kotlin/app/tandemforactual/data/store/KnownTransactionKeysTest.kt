package app.tandemforactual.data.store

import androidx.room3.Room
import app.tandemforactual.data.database.BudgetRecordEntity
import app.tandemforactual.data.database.TandemDatabase
import app.tandemforactual.data.database.openTandemDatabase
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.runBlocking

class KnownTransactionKeysTest {
    private fun record(
        id: String,
        remote: String? = """{"id":"$id"}""",
        local: String? = null,
        localDeleted: Boolean = false,
        remoteDeleted: Boolean = false,
        type: String = "transaction",
        budget: String = "budget",
    ) = BudgetRecordEntity(
        budgetId = budget,
        recordType = type,
        recordId = id,
        remoteJson = remote,
        remoteRevision = null,
        localJson = local,
        localDeleted = localDeleted,
        remoteDeleted = remoteDeleted,
        syncGeneration = "g",
        recordDate = null,
        accountId = null,
        categoryId = null,
        payeeId = null,
        amountMinor = null,
        budgetMonth = null,
    )

    @Test
    fun findsTransactionsByIdOrTandemIdAndKeepsUnsyncedDeletions(): Unit =
        runBlocking {
            val database =
                openTandemDatabase(Room.inMemoryDatabaseBuilder<TandemDatabase>().setQueryCoroutineContext(Dispatchers.IO))
            try {
                val dao = database.budgetRecordDao()
                listOf(
                    record("live"),
                    record("synced", remote = """{"id":"synced","importedId":"tandem:made-here"}"""),
                    record("tandem:queued", remote = null, local = """{"id":"tandem:queued"}"""),
                    record("deleting", localDeleted = true),
                    record("gone", remote = null, remoteDeleted = true),
                    record("broken", remote = "not json"),
                    record("payee", type = "payee"),
                    record("elsewhere", budget = "other"),
                ).forEach { dao.put(it) }
                val repository = LocalBudgetRepository(database) { 1L }
                val keys = listOf("live", "tandem:made-here", "tandem:queued", "deleting", "gone", "broken", "payee", "elsewhere", "x")

                assertEquals(
                    setOf("live", "tandem:made-here", "tandem:queued", "deleting", "broken"),
                    repository.knownTransactionKeys("budget", keys),
                )
                assertEquals(emptySet(), repository.knownTransactionKeys("budget", emptyList()))
                assertFailsWith<InvalidLocalWriteException> { repository.knownTransactionKeys("", keys) }

                assertEquals(
                    mapOf("tandem:made-here" to "synced"),
                    repository.actualTransactionIds("budget", listOf("tandem:made-here", "tandem:queued", "tandem:none")),
                )
                assertEquals(emptyMap(), repository.actualTransactionIds("budget", emptyList()))
                assertFailsWith<InvalidLocalWriteException> { repository.actualTransactionIds("", listOf("x")) }
            } finally {
                database.close()
            }
        }

    @Test
    fun looksUpMoreKeysThanSqliteCanBindAtOnce(): Unit =
        runBlocking {
            val database =
                openTandemDatabase(Room.inMemoryDatabaseBuilder<TandemDatabase>().setQueryCoroutineContext(Dispatchers.IO))
            try {
                val dao = database.budgetRecordDao()
                val matched = listOf(0, 399, 400, 32_999)
                matched.forEach { dao.put(record("t$it", remote = """{"id":"t$it","importedId":"tandem:$it"}""")) }
                val repository = LocalBudgetRepository(database) { 1L }
                val ids = (0 until 33_000).map { "t$it" }
                val tandemIds = (0 until 33_000).map { "tandem:$it" }

                assertEquals(matched.map { "t$it" }.toSet(), repository.knownTransactionKeys("budget", ids + ids.take(10)))
                assertEquals(matched.map { "tandem:$it" }.toSet(), repository.knownTransactionKeys("budget", tandemIds))
                assertEquals(
                    matched.associate { "tandem:$it" to "t$it" },
                    repository.actualTransactionIds("budget", tandemIds + tandemIds.take(10)),
                )
            } finally {
                database.close()
            }
        }
}
