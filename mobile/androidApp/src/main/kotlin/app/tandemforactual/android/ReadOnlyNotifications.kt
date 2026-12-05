package app.tandemforactual.android

import android.content.Context
import app.tandemforactual.data.database.TandemDatabase
import app.tandemforactual.data.store.LocalBudgetRepository
import app.tandemforactual.ui.core.automation.AutomationErrorCode
import app.tandemforactual.ui.core.automation.AutomationException
import app.tandemforactual.ui.core.session.ReadOnlyAlerts

/** Tells the person outside the app what read-only held back, in the one notification [BudgetSystemNotifications] keeps. */
internal object ReadOnlyNotifications {
    /** Runs an automated change, posting the read-only notice when it is refused for read-only; the refusal still throws. */
    suspend fun <T> refusing(
        context: Context,
        block: suspend () -> T,
    ): T =
        try {
            block()
        } catch (error: AutomationException) {
            if (error.code == AutomationErrorCode.READ_ONLY) refused(context)
            throw error
        }

    suspend fun refused(context: Context) {
        runCatching { BudgetSystemNotifications.readOnly(context, ReadOnlyAlerts.refused(TandemProcess.database(context))) }
    }

    /** At most once per background run, and only when there's something new to say. */
    suspend fun afterSync(
        context: Context,
        database: TandemDatabase,
        repository: LocalBudgetRepository,
        budgetId: String,
    ) {
        runCatching { ReadOnlyAlerts.afterSync(database, repository, budgetId)?.let { BudgetSystemNotifications.readOnly(context, it) } }
    }
}
