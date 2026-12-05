package app.tandemforactual.ui.core.session

import app.tandemforactual.data.database.TandemDatabase
import app.tandemforactual.data.store.PreferenceWriteLock
import app.tandemforactual.data.store.ReadOnlyReason
import app.tandemforactual.data.store.WriteLock

/**
 * The app's write lock: locked as soon as the session turns read-only, before the setting is saved, and by the saved
 * settings from the first moment, before the session has read them.
 */
class SessionWriteLock(
    database: TandemDatabase?,
) : WriteLock {
    private val saved = database?.let(::PreferenceWriteLock)

    var current: ReadOnlyReason? = null
        internal set

    override suspend fun reason(): ReadOnlyReason? = current ?: saved?.reason()
}
