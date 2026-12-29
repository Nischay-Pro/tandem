package app.tandemforactual.data.actual

import androidx.sqlite.SQLiteConnection
import androidx.sqlite.driver.bundled.BundledSQLiteDriver
import java.io.File
import java.util.UUID
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlinx.coroutines.runBlocking
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject

internal const val EDITS_TODAY = "2026-11-21"

internal class BudgetEditsFixture(
    val db: ActualDatabase,
    val edits: ActualBudgetEdits,
    val transactions: ActualTransactionOperations,
    val writer: ActualWriter,
) {
    fun one(
        sql: String,
        vararg args: Any?,
    ) = db.first(sql, *args)

    fun id(
        table: String,
        name: String,
    ) = one("SELECT id FROM $table WHERE name = ? AND tombstone = 0", name)!!["id"] as String

    fun month(
        month: String,
        today: String = EDITS_TODAY,
    ) = ActualBudgetReader(db)
        .read(today)
        .records
        .first { it.type == "budget-month" && it.id == month }
        .body

    fun category(
        month: String,
        id: String,
    ) = month(
        month,
    ).getValue("categoryGroups").jsonArray.flatMap { it.jsonObject["categories"]!!.jsonArray }.map { it.jsonObject }.first {
        it.value("id") ==
            id
    }
}

internal fun editsFixture(
    name: String = "parity-envelope",
    release: ActualRelease = ActualRelease.newest,
    wrap: (SQLiteConnection) -> SQLiteConnection = { it },
): BudgetEditsFixture {
    val entries = ZipArchive.read(checkNotNull(BudgetEditsFixture::class.java.getResource("/actual/$name/budget.zip")).readBytes())
    val file =
        File.createTempFile("edits", ".sqlite").apply {
            writeBytes(entries.getValue("db.sqlite"))
            deleteOnExit()
        }
    val db = ActualDatabase(wrap(BundledSQLiteDriver().open(file.path)))
    val store = ActualMessageStore(db)
    val clock = store.loadClock()
    store.resetNode(clock)
    val server =
        SyncProtocol.decodeResponse(
            checkNotNull(BudgetEditsFixture::class.java.getResource("/actual/$name/sync-response.bin")).readBytes(),
        )
    runBlocking {
        ActualSyncEngine(
            store,
            { request -> SyncResponse(server.messages.filter { it.timestamp > request.since }, server.merkle) },
            "g",
            "f",
        ) {
            System.currentTimeMillis()
        }.fullSync(clock, null)
    }
    val writer = ActualWriter(store, clock, System::currentTimeMillis) { UUID.randomUUID().toString() }
    return BudgetEditsFixture(
        db,
        ActualBudgetEdits(writer, {
            EDITS_TODAY
        }, release = { release }),
        ActualTransactionOperations(writer),
        writer,
    )
}

internal fun BudgetEditsFixture.rejects(
    message: String,
    block: ActualBudgetEdits.() -> Unit,
) = assertEquals(message, assertFailsWith<ActualEditException> { edits.block() }.message)
