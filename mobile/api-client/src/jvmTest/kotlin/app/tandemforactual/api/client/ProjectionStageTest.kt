package app.tandemforactual.api.client

import androidx.sqlite.driver.bundled.BundledSQLiteDriver
import app.tandemforactual.data.actual.ActualDatabase
import app.tandemforactual.data.store.BudgetChange
import app.tandemforactual.data.store.BudgetRecordDisplayMetadata
import app.tandemforactual.data.store.RemoteBudgetRecord
import java.io.File
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

class ProjectionStageTest {
    private val db = ActualDatabase(BundledSQLiteDriver().open(File.createTempFile("stage", ".sqlite").apply { deleteOnExit() }.path))
    private val stage = ProjectionStage(db, "budget", "generation")

    init {
        db.execute("CREATE TABLE tandem_projection (type TEXT NOT NULL, id TEXT NOT NULL, revision TEXT NOT NULL, PRIMARY KEY (type, id))")
    }

    private fun record(
        type: String,
        id: String,
        revision: String = "r1",
    ) = RemoteBudgetRecord(
        "budget",
        type,
        id,
        revision,
        """{"id":"$id"}""",
        "generation",
        recordDate = "2026-01-01",
        accountId = "a",
        categoryId = "c",
        payeeId = "p",
        amountMinor = -5,
        budgetMonth = "2026-01",
        displayMetadata = BudgetRecordDisplayMetadata("name", "notes"),
    )

    private fun fill(
        cursor: String,
        records: List<RemoteBudgetRecord>,
    ) = stage.fill(cursor) { sink -> records.forEach(sink).let { records.size } }

    private fun ids(records: List<RemoteBudgetRecord>) = records.map { it.recordType to it.recordId }

    @Test
    fun writesLargeSnapshotsInBatchesAndPagesThemInKeyOrder() {
        assertNull(stage.owner())
        val all = (2_499 downTo 0).map { record("transaction", "t%05d".format(it)) } + record("account", "z") + record("payee", "p")

        assertEquals(all.size, fill("7", all))

        assertEquals("7", stage.owner())
        val first = stage.page(null, null, 1_000)
        assertEquals(1_000, first.size)
        assertEquals(listOf("account" to "z", "payee" to "p", "transaction" to "t00000"), ids(first).take(3))
        assertEquals(all.first { it.recordId == "t00000" }, first[2])
        val next = stage.page(first.last().recordType, first.last().recordId, 5_000)
        assertEquals(all.size - 1_000, next.size)
        assertEquals("t02499", next.last().recordId)
        assertTrue(stage.has("payee", "p"))
        assertFalse(stage.has("payee", "gone"))
        assertFalse(stage.has("payee", null))
    }

    @Test
    fun comparesTheStageWithWhatWasServedAndForgetsItOnDrop() {
        fill("1", listOf(record("payee", "a"), record("payee", "b"), record("payee", "c")))
        assertEquals(3, stage.changed(10).size)
        stage.adopt()
        assertEquals(emptyList(), stage.changed(10))
        assertEquals(emptyList(), stage.removed(10))

        fill("2", listOf(record("payee", "a"), record("payee", "b", "r2"), record("payee", "d")))

        assertEquals(listOf("b", "d"), stage.changed(10).map { (it as BudgetChange.Upsert).record.recordId })
        assertEquals(1, stage.changed(1).size)
        assertEquals(listOf(BudgetChange.Delete("budget", "payee", "c", "r1")), stage.removed(10))
        stage.adopt()
        assertEquals(emptyList(), stage.changed(10))
        assertEquals(emptyList(), stage.removed(10))

        stage.drop()
        assertNull(stage.owner())
        assertEquals(3, db.query("SELECT * FROM tandem_projection").size)
    }

    @Test
    fun keepsRecordsWithoutDisplayMetadata() {
        fill("1", listOf(record("payee", "a").copy(displayMetadata = null, amountMinor = null, recordDate = null)))

        val read = stage.page(null, null, 10).single()

        assertEquals(BudgetRecordDisplayMetadata(null, null), read.displayMetadata)
        assertNull(read.amountMinor)
    }
}
