package app.tandemforactual.ui.core.session

import app.tandemforactual.data.database.TandemDatabase
import app.tandemforactual.data.store.BudgetServerLock
import app.tandemforactual.data.store.PreferenceWriteLock
import app.tandemforactual.data.store.ReadOnlyReason
import app.tandemforactual.data.store.WriteLock

/**
 * The app's write lock: locked as soon as the session turns read-only, before the setting is saved, and by the saved
 * settings from the first moment, before the session has read them.
 */
class SessionWriteLock(
    database: TandemDatabase?,
) : WriteLock,
    BudgetServerLock {
    private val saved = database?.let(::PreferenceWriteLock)

    var current: ReadOnlyReason? = null
        internal set

    override suspend fun reason(): ReadOnlyReason? = current ?: saved?.reason()

    override suspend fun serverReason(budgetId: String): ReadOnlyReason? = saved?.serverReason(budgetId)

    override suspend fun claim(budgetId: String): Boolean = saved?.claim(budgetId) ?: true
}

/**
 * Lock editing, which the sample budget always has on (it never syncs, so its changes would have nowhere to go), as
 * does an Actual server Tandem no longer supports.
 */
internal fun TandemMobileSession.setReadOnlyMode(
    enabled: Boolean,
    sample: Boolean = false,
    actualUnsupported: Boolean = false,
) {
    writeLock.current =
        when {
            sample -> ReadOnlyReason.SAMPLE_BUDGET
            actualUnsupported -> ReadOnlyReason.ACTUAL_UNSUPPORTED
            enabled -> ReadOnlyReason.LOCKED
            else -> null
        }
}
