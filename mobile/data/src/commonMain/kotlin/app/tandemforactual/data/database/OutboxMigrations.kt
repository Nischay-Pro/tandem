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
