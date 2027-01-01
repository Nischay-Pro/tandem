package app.tandemforactual.data.database

import androidx.room3.Room
import androidx.sqlite.SQLiteConnection
import androidx.sqlite.driver.bundled.BundledSQLiteDriver
import androidx.sqlite.execSQL
import app.tandemforactual.data.planning.DebtTerms
import app.tandemforactual.data.planning.PlanningCipher
import app.tandemforactual.data.planning.PlanningStore
import app.tandemforactual.data.planning.ReceiptPhotos
import app.tandemforactual.data.planning.SavingsGoal
import java.io.File
import kotlin.io.path.createTempDirectory
import kotlin.test.Test
import kotlin.test.assertContentEquals
import kotlin.test.assertEquals
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.runBlocking
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive

private val SCHEMAS = File("schemas/app.tandemforactual.data.database.TandemDatabase")

/** Every exported version opens in the current one with everything it held. */
class SchemaUpgradeTest {
    private val cipher = PlanningCipher(PlanningCipher.newKey())
    private val photo = ByteArray(ReceiptPhotos.PART_BYTES * 2 + 10) { (it % 251).toByte() }
    private val goal = JsonObject(mapOf("name" to JsonPrimitive("Holiday"), "target" to JsonPrimitive(250_000)))
    private val debt = JsonObject(mapOf("apr" to JsonPrimitive(1999), "minimum" to JsonPrimitive(3_500)))

    @Test
    fun aRaisedVersionNeedsAnExportedSchemaAndAMigrationFromTheOneBefore() {
        val exported =
            SCHEMAS
                .list()
                .orEmpty()
                .map { it.removeSuffix(".json").toInt() }
                .sorted()
        assertEquals((OLDEST_UPGRADABLE_SCHEMA..SCHEMA_VERSION).toList(), exported)
        assertEquals(
            (OLDEST_UPGRADABLE_SCHEMA..<SCHEMA_VERSION).map { it to it + 1 },
            TANDEM_MIGRATIONS.map { it.startVersion to it.endVersion },
        )
    }

    @Test
    fun everyExportedVersionKeepsEverythingItHeld() =
        runBlocking {
            val folder = createTempDirectory("tandem-upgrade-").toFile()
            try {
                val source = File(folder, "source.db")
                fill(source)
                for (version in OLDEST_UPGRADABLE_SCHEMA..SCHEMA_VERSION) {
                    val file = File(folder, "v$version.db")
                    val before = writeVersion(file, version, source)

                    val database = open(file)
                    try {
                        assertKept(database, version)
                    } finally {
                        database.close()
                    }

                    val connection = BundledSQLiteDriver().open(file.path)
                    try {
                        before.forEach { (table, rows) ->
                            assertEquals(rows.second, connection.rows(table, rows.first), "$table from $version")
                        }
                    } finally {
                        connection.close()
                    }
                }
            } finally {
                folder.deleteRecursively()
            }
        }

    private fun open(file: File) =
        openTandemDatabase(Room.databaseBuilder<TandemDatabase>(name = file.path).setQueryCoroutineContext(Dispatchers.IO))

    private suspend fun fill(file: File) {
        val database = open(file)
        try {
            database.appPreferenceDao().putAll(
                listOf(AppPreferenceEntity("theme", "dark"), AppPreferenceEntity("appLockEnabled", "true")),
            )
            val store = PlanningStore(database.planningRecordDao(), "budget", cipher) { 1_000L }
            store.put("goal", SavingsGoal.TYPE, goal)
            store.put("debt", DebtTerms.TYPE, debt)
            ReceiptPhotos(store, { 1_000L }) { "v1" }.save("whole", photo)
            database.draftPhotoDao().put(DraftPhotoEntity("budget", "draft", 5L, byteArrayOf(1, 2, 3)))
        } finally {
            database.close()
        }
        val connection = BundledSQLiteDriver().open(file.path)
        try {
            connection.execSQL(record("whole", """{"sortOrder":7.5,"amount":-1200}""", isParent = 1, parentId = "NULL"))
            connection.execSQL(record("whole/part", """{"parent_id":"whole"}""", isParent = 0, parentId = "'whole'"))
            listOf("queued", "sending", "conflict").forEach { connection.execSQL(outbox(it)) }
            connection.execSQL(
                "INSERT INTO budget_sync_state (budgetId, generation, cursor, status) VALUES ('budget', 'g', 'c', 'idle')",
            )
        } finally {
            connection.close()
        }
    }

    private fun record(
        id: String,
        json: String,
        isParent: Int,
        parentId: String,
    ) = "INSERT INTO budget_records (budgetId, recordType, recordId, localJson, localDeleted, remoteDeleted, syncGeneration, " +
        "recordDate, accountId, amountMinor, notes, isParent, sortOrder, parentId, searchText, searchTags) VALUES ('budget', " +
        "'transaction', '$id', '$json', 0, 0, 'g', '2026-12-01', 'checking', -1200, 'Lunch', $isParent, " +
        "${if (isParent == 1) 7.5 else 0.0}, $parentId, '', '')"

    private fun outbox(status: String) =
        "INSERT INTO sync_outbox (operationId, idempotencyKey, budgetId, recordType, recordId, action, patchJson, status, " +
            "attemptCount, createdAtEpochMs, updatedAtEpochMs) VALUES ('$status', 'key-$status', 'budget', 'transaction', " +
            "'$status', 'CREATE', '{\"amount\":-500}', '$status', 1, 10, 20)"

    /** Writes [file] as version [version] laid it out, with the rows of [source], and returns them by table. */
    private fun writeVersion(
        file: File,
        version: Int,
        source: File,
    ): Map<String, Pair<String, List<List<String?>>>> {
        val schema =
            Json
                .parseToJsonElement(File(SCHEMAS, "$version.json").readText())
                .jsonObject
                .getValue("database")
                .jsonObject
        val connection = BundledSQLiteDriver().open(file.path)
        try {
            connection.execSQL("ATTACH DATABASE '${source.path}' AS source")
            val kept =
                schema.getValue("entities").jsonArray.map { it.jsonObject }.associate { entity ->
                    val table = entity.getValue("tableName").jsonPrimitive.content
                    val creates =
                        listOf(entity) + entity["indices"]?.jsonArray.orEmpty().map { it.jsonObject }
                    creates.forEach {
                        connection.execSQL(
                            it
                                .getValue("createSql")
                                .jsonPrimitive.content
                                .replace("\${TABLE_NAME}", table),
                        )
                    }
                    val columns =
                        entity.getValue("fields").jsonArray.joinToString {
                            it.jsonObject
                                .getValue("columnName")
                                .jsonPrimitive.content
                        }
                    connection.execSQL("INSERT INTO main.$table ($columns) SELECT $columns FROM source.$table")
                    table to (columns to connection.rows("main.$table", columns))
                }
            schema.getValue("setupQueries").jsonArray.forEach { connection.execSQL(it.jsonPrimitive.content) }
            connection.execSQL("PRAGMA user_version = $version")
            return kept
        } finally {
            connection.close()
        }
    }

    private fun SQLiteConnection.rows(
        table: String,
        columns: String,
    ): List<List<String?>> {
        val quoted = columns.split(", ").joinToString { "quote($it)" }
        val statement = prepare("SELECT $quoted FROM $table ORDER BY $columns")
        try {
            return buildList {
                while (statement.step()) add(List(statement.getColumnCount()) { statement.getText(it) })
            }
        } finally {
            statement.close()
        }
    }

    private suspend fun assertKept(
        database: TandemDatabase,
        version: Int,
    ) {
        val message = "from $version"
        val store = PlanningStore(database.planningRecordDao(), "budget", cipher) { 2_000L }
        assertEquals(goal, store.find("goal"), message)
        assertEquals(debt, store.find("debt"), message)
        assertContentEquals(photo, ReceiptPhotos(store, { 2_000L }) { "v2" }.load("whole"), message)
        assertEquals(
            listOf("conflict", "queued", "sending"),
            database
                .outboxDao()
                .findByRecordType("transaction")
                .map { it.operationId }
                .sorted(),
            message,
        )
        assertEquals(listOf("whole/part"), database.budgetRecordDao().findSplitChildren("budget", "whole").map { it.recordId }, message)
        assertEquals(7.5, database.budgetRecordDao().find("budget", "transaction", "whole")?.sortOrder, message)
        assertEquals(
            "dark",
            database
                .appPreferenceDao()
                .readAll()
                .single { it.name == "theme" }
                .value,
            message,
        )
        val drafted =
            database
                .draftPhotoDao()
                .find("budget", "draft")
                ?.jpeg
                ?.size
        assertEquals(3.takeIf { version >= 17 }, drafted, message)
    }
}
