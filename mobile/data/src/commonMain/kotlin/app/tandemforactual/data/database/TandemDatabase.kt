package app.tandemforactual.data.database

import androidx.room3.ConstructedBy
import androidx.room3.Database
import androidx.room3.RoomDatabase
import androidx.room3.RoomDatabaseConstructor

/** Raising this needs a migration in [TANDEM_MIGRATIONS] and the exported schema, or updating would fail. */
const val SCHEMA_VERSION = 17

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
        DraftPhotoEntity::class,
    ],
    version = SCHEMA_VERSION,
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

    abstract fun draftPhotoDao(): DraftPhotoDao

    abstract fun planningRecordDao(): app.tandemforactual.data.planning.PlanningRecordDao
}

@Suppress("KotlinNoActualForExpect")
expect object TandemDatabaseConstructor : RoomDatabaseConstructor<TandemDatabase> {
    override fun initialize(): TandemDatabase
}
