package app.tandemforactual.data.actual

import androidx.sqlite.driver.bundled.BundledSQLiteDriver
import java.io.File
import java.util.UUID
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlinx.coroutines.runBlocking
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put

class LoggedChangesTest {
    private val db: ActualDatabase
    private val writer: ActualWriter
    private var today = "2026-12-02"
    private val transactions: ActualTransactions
    private val schedules: ActualScheduleEdits

    init {
        val name = "parity-envelope"
        val entries = ZipArchive.read(checkNotNull(javaClass.getResource("/actual/$name/budget.zip")).readBytes())
        val file =
            File.createTempFile("logged", ".sqlite").apply {
                writeBytes(entries.getValue("db.sqlite"))
                deleteOnExit()
            }
        db = ActualDatabase(BundledSQLiteDriver().open(file.path))
        val store = ActualMessageStore(db)
        val clock = store.loadClock()
        val server = SyncProtocol.decodeResponse(checkNotNull(javaClass.getResource("/actual/$name/sync-response.bin")).readBytes())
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
        writer = ActualWriter(store, clock, System::currentTimeMillis) { UUID.randomUUID().toString() }
        transactions = ActualTransactions(writer)
        schedules = ActualScheduleEdits(writer, { today }, transactions)
    }

    private fun id(
        table: String,
        name: String,
    ) = db.first("SELECT id FROM $table WHERE name = ? AND tombstone = 0", name)!!["id"] as String

    private fun changesBy(block: () -> Unit): Int {
        val logged = db.lastLogged()
        block()
        return db.loggedAfter(logged, checkNotNull(db.savedNode()))
    }

    private fun add(
        vararg added: Map<String, Any?>,
        runTransfers: Boolean = false,
    ) = transactions.addTransactions(id("accounts", "Checking"), added.toList(), runTransfers)

    private fun expense(amount: Long) = mapOf("date" to "2026-12-01", "amount" to amount)

    @Test
    fun twoPostedSchedulesAndAnExpenseAreThreeChanges() {
        schedules.create(
            "insurance",
            buildJsonObject {
                put("name", "Car insurance")
                put("accountId", id("accounts", "Checking"))
                put("payeeId", id("payees", "Market"))
                put("amountOp", "is")
                put("amountMinor", JsonPrimitive(-90_000))
                put("date", "2026-12-02")
                put("postsTransaction", true)
            },
        )
        db.execute("UPDATE schedules SET posts_transaction = 1")

        val changes =
            changesBy {
                schedules.runService(syncSuccess = true)
                add(expense(-1_250))
            }

        assertEquals(3, changes)
    }

    @Test
    fun aSplitAndATransferAreOneChangeEachAndSeparateAdditionsCountSingly() {
        val split = expense(-300) + ("subtransactions" to listOf(mapOf("amount" to -200L), mapOf("amount" to -100L)))
        val toSavings = db.first("SELECT id FROM payees WHERE transfer_acct = ?", id("accounts", "Savings"))!!["id"]

        assertEquals(1, changesBy { add(split) })
        assertEquals(1, changesBy { add(expense(-500) + ("payee" to toSavings), runTransfers = true) })
        assertEquals(3, changesBy { add(expense(-1), expense(-2), expense(-3)) })
        assertEquals(1, changesBy { writer.update("payees", id("payees", "Market"), mapOf("name" to "Corner market")) })
    }

    @Test
    fun appliedOperationsAreFoundAmongTransactionWritesAndBudgetEdits() {
        val queued = listOf("written", "edited", "waiting")
        assertEquals(emptySet(), db.appliedOperations(queued))

        ActualTransactionOperations(writer).submit(
            "written",
            "missing",
            "delete",
            buildJsonObject {},
            buildJsonObject {},
        )
        ActualBudgetEditLog(writer).applyOnce(EditOnce("edited", { _: Unit -> "" }, { })) {}

        assertEquals(setOf("written", "edited"), db.appliedOperations(queued))
    }
}
