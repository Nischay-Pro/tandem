package app.tandemforactual.data.database

import androidx.room3.migration.Migration
import androidx.sqlite.SQLiteConnection
import androidx.sqlite.execSQL

/**
 * Adds when this device or Actual first applied each outbox write, keeping every edit still waiting through the upgrade.
 * A write this device's copy already holds but couldn't upload is taken as applied when it last changed; one retried after
 * an unknown answer, which has no error, is not.
 */
internal val KEEP_OUTBOX_14_TO_15: Migration =
    object : Migration(14, 15) {
        override suspend fun migrate(connection: SQLiteConnection) {
            connection.execSQL("ALTER TABLE sync_outbox ADD COLUMN appliedAtEpochMs INTEGER")
            connection.execSQL(
                "UPDATE sync_outbox SET appliedAtEpochMs = updatedAtEpochMs " +
                    "WHERE serverOperationId IS NOT NULL AND lastErrorCode IS NOT NULL AND status IN ('queued', 'sending')",
            )
        }
    }

/** Adds which split a transaction is a part of, as an indexed column read from each stored body, so balances and part lookups skip the bodies. */
internal val INDEX_SPLIT_PARTS_15_TO_16: Migration =
    object : Migration(15, 16) {
        override suspend fun migrate(connection: SQLiteConnection) {
            connection.execSQL("ALTER TABLE budget_records ADD COLUMN parentId TEXT")
            connection.execSQL(
                "UPDATE budget_records SET parentId = NULLIF(TRIM(CAST(COALESCE(" +
                    "CASE WHEN json_valid(COALESCE(localJson, remoteJson)) = 1 THEN COALESCE(" +
                    "json_extract(COALESCE(localJson, remoteJson), '$.parentId'), " +
                    "json_extract(COALESCE(localJson, remoteJson), '$.parent_id')) END, " +
                    "CASE WHEN instr(recordId, '/') > 1 THEN substr(recordId, 1, instr(recordId, '/') - 1) END) AS TEXT)), '') " +
                    "WHERE recordType = 'transaction'",
            )
            connection.execSQL(
                "CREATE INDEX IF NOT EXISTS index_budget_records_budgetId_recordType_parentId " +
                    "ON budget_records (budgetId, recordType, parentId)",
            )
        }
    }
