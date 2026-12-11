package app.tandemforactual.data.database

import androidx.room3.AutoMigration
import androidx.room3.ConstructedBy
import androidx.room3.Database
import androidx.room3.DeleteColumn
import androidx.room3.RoomDatabase
import androidx.room3.RoomDatabaseConstructor
import androidx.room3.migration.AutoMigrationSpec
import androidx.sqlite.SQLiteConnection

@Database(
    entities = [
        BudgetRecordEntity::class,
        BudgetSnapshotRecordEntity::class,
        BudgetSnapshotProgressEntity::class,
        BudgetSyncStateEntity::class,
        AppPreferenceEntity::class,
        OutboxOperationEntity::class,
        app.tandemforactual.data.planning.PlanningRecordEntity::class,
        app.tandemforactual.data.planning.PlanningMessageEntity::class,
        app.tandemforactual.data.planning.PlanningClockEntity::class,
        app.tandemforactual.data.planning.PlanningHistoryEntity::class,
    ],
    version = 12,
    autoMigrations = [
        AutoMigration(from = 1, to = 2),
        AutoMigration(from = 2, to = 3, spec = BudgetRecordDisplayMetadataMigration::class),
        AutoMigration(from = 3, to = 4, spec = BudgetRecordSearchMetadataMigration::class),
        AutoMigration(from = 4, to = 5),
        AutoMigration(from = 5, to = 6, spec = BudgetRecordParentMetadataMigration::class),
        AutoMigration(from = 6, to = 7),
        AutoMigration(from = 7, to = 8),
        AutoMigration(from = 8, to = 9),
        AutoMigration(from = 9, to = 10),
        AutoMigration(from = 10, to = 11),
        AutoMigration(from = 11, to = 12, spec = PlanningMessagesMigration::class),
    ],
    exportSchema = true,
)
@ConstructedBy(TandemDatabaseConstructor::class)
abstract class TandemDatabase : RoomDatabase() {
    abstract fun budgetRecordDao(): BudgetRecordDao

    abstract fun budgetSnapshotDao(): BudgetSnapshotDao

    abstract fun outboxDao(): OutboxDao

    abstract fun budgetSyncStateDao(): BudgetSyncStateDao

    abstract fun appPreferenceDao(): AppPreferenceDao

    abstract fun budgetUsageDao(): BudgetUsageDao

    abstract fun planningRecordDao(): app.tandemforactual.data.planning.PlanningRecordDao
}

class BudgetRecordDisplayMetadataMigration : AutoMigrationSpec {
    override suspend fun onPostMigrate(connection: SQLiteConnection) {
        connection
            .prepare(
                """
                UPDATE budget_records
                SET displayName = CASE
                    WHEN json_valid(COALESCE(localJson, remoteJson)) THEN
                        CASE
                            WHEN json_type(COALESCE(localJson, remoteJson)) = 'object'
                            THEN NULLIF(json_extract(COALESCE(localJson, remoteJson), '$.name'), '')
                            ELSE NULL
                        END
                    ELSE NULL
                    END,
                    notes = CASE
                    WHEN json_valid(COALESCE(localJson, remoteJson)) THEN
                        CASE
                            WHEN json_type(COALESCE(localJson, remoteJson)) = 'object'
                            THEN NULLIF(json_extract(COALESCE(localJson, remoteJson), '$.notes'), '')
                            ELSE NULL
                        END
                    ELSE NULL
                    END
                """.trimIndent(),
            ).use { statement -> statement.step() }
    }
}

class BudgetRecordSearchMetadataMigration : AutoMigrationSpec {
    override suspend fun onPostMigrate(connection: SQLiteConnection) {
        val body = "COALESCE(localJson, remoteJson)"
        connection
            .prepare(
                """
                UPDATE budget_records
                SET cleared = CASE
                    WHEN json_valid($body) = 0 THEN NULL
                    WHEN json_extract($body, '$.cleared') = 1 THEN 1
                    WHEN json_extract($body, '$.cleared') = 0 THEN 0
                    WHEN lower(CAST(json_extract($body, '$.cleared') AS TEXT)) IN ('cleared', 'reconciled') THEN 1
                    WHEN lower(CAST(json_extract($body, '$.cleared') AS TEXT)) = 'uncleared' THEN 0
                    ELSE NULL
                END,
                reconciled = CASE
                    WHEN json_valid($body) = 0 THEN NULL
                    WHEN json_extract($body, '$.reconciled') = 1 THEN 1
                    WHEN json_extract($body, '$.reconciled') = 0 THEN 0
                    WHEN lower(CAST(json_extract($body, '$.cleared') AS TEXT)) = 'reconciled' THEN 1
                    ELSE NULL
                END,
                approved = CASE
                    WHEN json_valid($body) = 1 AND json_type($body, '$.approved') IN ('true', 'false')
                    THEN json_extract($body, '$.approved')
                    ELSE NULL
                END,
                matched = CASE
                    WHEN json_valid($body) = 1 AND json_type($body, '$.matched') IN ('true', 'false')
                    THEN json_extract($body, '$.matched')
                    ELSE NULL
                END,
                transfer = CASE
                    WHEN json_valid($body) = 0 THEN NULL
                    WHEN NULLIF(json_extract($body, '$.transfer_id'), '') IS NOT NULL
                      OR NULLIF(json_extract($body, '$.transferId'), '') IS NOT NULL
                      OR json_extract($body, '$.is_transfer') = 1
                      OR json_extract($body, '$.isTransfer') = 1
                    THEN 1
                    ELSE 0
                END
                WHERE recordType = 'transaction'
                """.trimIndent(),
            ).use { statement -> statement.step() }
    }
}

class BudgetRecordParentMetadataMigration : AutoMigrationSpec {
    override suspend fun onPostMigrate(connection: SQLiteConnection) {
        connection
            .prepare(
                """
                UPDATE budget_records
                SET isParent = CASE
                    WHEN json_valid(localJson) = 1 AND COALESCE(
                        json_extract(localJson, '$.is_parent'),
                        json_extract(localJson, '$.isParent'),
                        0
                    ) = 1 THEN 1
                    WHEN json_valid(remoteJson) = 1 AND COALESCE(
                        json_extract(remoteJson, '$.is_parent'),
                        json_extract(remoteJson, '$.isParent'),
                        0
                    ) = 1 THEN 1
                    ELSE 0
                END
                WHERE recordType = 'transaction'
                """.trimIndent(),
            ).use { statement -> statement.step() }
    }
}

/** Planning records are rebuilt from per-field messages now; records in the old whole-record format are dropped. */
@DeleteColumn(tableName = "planning_records", columnName = "schemaVersion")
@DeleteColumn(tableName = "planning_records", columnName = "revision")
@DeleteColumn(tableName = "planning_records", columnName = "pendingUpload")
@DeleteColumn(tableName = "planning_records", columnName = "syncedRevision")
class PlanningMessagesMigration : AutoMigrationSpec {
    override suspend fun onPostMigrate(connection: SQLiteConnection) {
        connection.prepare("DELETE FROM planning_records").use { statement -> statement.step() }
    }
}

@Suppress("KotlinNoActualForExpect")
expect object TandemDatabaseConstructor : RoomDatabaseConstructor<TandemDatabase> {
    override fun initialize(): TandemDatabase
}
