package app.tandemforactual.ui.core.session

import app.tandemforactual.data.store.LocalBudgetRepository
import app.tandemforactual.data.store.RemoteBudgetRecord
import app.tandemforactual.data.store.applyFullSnapshot
import app.tandemforactual.data.store.forEachVisibleRecord
import app.tandemforactual.data.store.readSyncCheckpoint
import app.tandemforactual.ui.TestDatabases
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlinx.coroutines.runBlocking
import org.junit.Rule
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

/** Android's own database driver throws on a missing text, where the one the other tests use gives an empty one. */
@RunWith(RobolectricTestRunner::class)
class VisibleRecordsOnAndroidTest {
    @get:Rule
    val databases = TestDatabases()

    @Test
    fun aSyncedTransactionWithoutLocalEditsIsRead() =
        runBlocking {
            val repository = LocalBudgetRepository(databases.open()) { 1_000L }
            val json = """{"date":"2026-12-01","amount":-1200}"""
            val synced =
                RemoteBudgetRecord("household", "transaction", "bakery", "r1", json, "g1", recordDate = "2026-12-01", amountMinor = -1_200)
            repository.applyFullSnapshot("household", "g1", "c1", repository.readSyncCheckpoint("household"), listOf(synced))

            val read = mutableListOf<Triple<String, String?, String?>>()
            repository.forEachVisibleRecord("household", "transaction") { read += Triple(it.recordId, it.localJson, it.remoteJson) }

            assertEquals(listOf<Triple<String, String?, String?>>(Triple("bakery", null, json)), read)
        }
}
