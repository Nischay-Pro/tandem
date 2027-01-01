package app.tandemforactual.data.database

import androidx.room3.migration.Migration
import androidx.sqlite.SQLiteConnection
import androidx.sqlite.execSQL

/**
 * Every step from [OLDEST_UPGRADABLE_SCHEMA] to [SCHEMA_VERSION]. There is no destructive fallback: a database no step
 * leads from fails to open and stays as it is.
 */
internal val TANDEM_MIGRATIONS: Array<Migration>
    get() =
        arrayOf(
            SAME_SCHEMA_12_TO_13,
            ADD_SAME_DAY_ORDER_13_TO_14,
            KEEP_OUTBOX_14_TO_15,
            INDEX_SPLIT_PARTS_15_TO_16,
            UPGRADE_16_TO_17,
        )

/** Version 13 only renumbered version 12. */
internal val SAME_SCHEMA_12_TO_13: Migration =
    object : Migration(12, 13) {
        override suspend fun migrate(connection: SQLiteConnection) = Unit
    }

/** Adds each transaction's place within its day, read from its stored body, and the indexes that list in that order. */
internal val ADD_SAME_DAY_ORDER_13_TO_14: Migration =
    object : Migration(13, 14) {
        override suspend fun migrate(connection: SQLiteConnection) {
            connection.execSQL("ALTER TABLE budget_records ADD COLUMN sortOrder REAL NOT NULL DEFAULT 0")
            connection.execSQL(
                "UPDATE budget_records SET sortOrder = COALESCE(CAST(" +
                    "json_extract(COALESCE(localJson, remoteJson), '$.sortOrder') AS REAL), 0) " +
                    "WHERE recordType = 'transaction' AND json_valid(COALESCE(localJson, remoteJson)) = 1",
            )
            listOf("accountId", "payeeId", null).forEach { connection.orderByDay(it) }
        }

        private fun SQLiteConnection.orderByDay(column: String?) {
            val prefix = listOfNotNull("budgetId", "recordType", column)
            val old = "index_budget_records_" + (prefix + "recordDate" + "recordId").joinToString("_")
            val name = "index_budget_records_" + (prefix + "recordDate" + "sortOrder" + "recordId").joinToString("_")
            val columns = prefix.joinToString { "$it ASC" } + ", recordDate DESC, sortOrder DESC, recordId ASC"
            execSQL("DROP INDEX IF EXISTS $old")
            execSQL("CREATE INDEX IF NOT EXISTS $name ON budget_records ($columns)")
        }
    }
