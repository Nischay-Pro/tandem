package app.tandemforactual.android

import android.content.Context
import androidx.core.net.toUri
import app.tandemforactual.android.tasker.recheckTaskerStates
import app.tandemforactual.android.tasker.sendToTasker
import app.tandemforactual.data.database.TandemDatabase
import app.tandemforactual.data.planning.DevicePlanningFolder
import app.tandemforactual.ui.core.automation.announceAfterSync
import app.tandemforactual.ui.core.automation.budgetEventsAllowed
import app.tandemforactual.ui.core.automation.openSealedInbox
import app.tandemforactual.ui.core.session.planning.BackgroundPlanningSync
import app.tandemforactual.ui.core.session.readUnlessLost
import java.time.LocalDate
import kotlin.time.DurationUnit
import kotlin.time.toDuration

/** Well inside WorkManager's ten minutes, leaving room for alerts after planning sync. */
private val PLANNING_SYNC_TIME_LIMIT = 2.toDuration(DurationUnit.MINUTES)

internal suspend fun applyBackgroundSealedInbox(
    context: Context,
    database: TandemDatabase,
    budgetDatabase: TandemDatabase,
    budgetId: String,
    password: String,
) {
    runCatching {
        val inbox = AndroidInboxFile.forBudget(context, budgetId)
        openSealedInbox(budgetDatabase, database, inbox, budgetId, password, LocalDate.now().toString())
    }
}

internal suspend fun announceSyncToTasker(
    context: Context,
    database: TandemDatabase,
    budgetDatabase: TandemDatabase,
    budgetId: String,
    preferences: Map<String, String>,
) {
    runCatching {
        announceAfterSync(database, budgetDatabase, budgetId, preferences, LocalDate.now().toString(), System.currentTimeMillis()) {
            sendToTasker(context, it)
        }
        if (budgetEventsAllowed(preferences)) recheckTaskerStates(context)
    }
}

internal fun backgroundPlanningSync(context: Context) =
    BackgroundPlanningSync(
        AndroidDeviceCredentialStore(context, PLANNING_KEY_STORE),
        webDavPassword = { AndroidDeviceCredentialStore(context, BACKUP_WEBDAV_STORE).readUnlessLost() },
        openFolder = { location -> DevicePlanningFolder(PlanningFolderFiles(context, location.toUri())) },
        timeLimit = PLANNING_SYNC_TIME_LIMIT,
        now = System::currentTimeMillis,
    )

/** Forgets the saved budget password only when it's confirmed wrong, not when the copy just can't be read now. */
internal suspend fun openBackgroundVault(
    context: Context,
    budgetId: String,
    password: String,
): TandemDatabase? {
    val opened = AndroidEncryptedBudgetVault(context).open(budgetId, password)
    if (opened == null && vaultRejects(context, budgetId, password)) {
        AndroidDeviceCredentialStore(context, BACKGROUND_KEY_STORE).clear()
    }
    return opened
}
