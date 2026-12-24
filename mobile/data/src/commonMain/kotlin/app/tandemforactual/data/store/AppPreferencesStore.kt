package app.tandemforactual.data.store

import androidx.room3.withWriteTransaction
import app.tandemforactual.data.database.AppPreferenceEntity
import app.tandemforactual.data.database.TandemDatabase
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map

/** Stores non-sensitive app preferences separately from the financial-data tables. */
class AppPreferencesStore(
    private val database: TandemDatabase,
) {
    companion object {
        const val PENDING_BUDGET_REORDERS_KEY = "internal:pending-budget-reorders-v1"

        /** The server and account this device is signed in to, as `{serverUrl, principalId}`. */
        const val ACTIVE_SERVER_KEY = "internal:budget-cache-owner-v1"

        /** Which server each budget on this device came from, as a JSON object of budget id to server. */
        const val BUDGET_SERVERS_KEY = "internal:budget-servers"
    }

    private val dao = database.appPreferenceDao()

    suspend fun read(): Map<String, String> = dao.readAll().associate { it.name to it.value }

    /** The saved values of [names] now and after each change to them, as a background task writes them. */
    fun observe(names: List<String>): Flow<Map<String, String>> =
        dao
            .observe(names)
            .map { rows -> rows.associate { it.name to it.value } }
            .distinctUntilChanged()

    suspend fun save(preferences: Map<String, String>) {
        database.withWriteTransaction {
            val internalPreferences = dao.readAll().filter { it.name.startsWith("internal:") }
            dao.clearAll()
            val updated =
                internalPreferences.associate { it.name to it.value } + preferences
            if (updated.isNotEmpty()) {
                dao.putAll(updated.map { (name, value) -> AppPreferenceEntity(name, value) })
            }
        }
    }

    suspend fun putValue(
        name: String,
        value: String,
    ) {
        database.withWriteTransaction {
            dao.putAll(listOf(AppPreferenceEntity(name, value)))
        }
    }

    /** Replaces [name] with what [change] makes of it in one transaction; null removes it. */
    suspend fun update(
        name: String,
        change: (String?) -> String?,
    ) {
        database.withWriteTransaction {
            val next = change(dao.readAll().firstOrNull { it.name == name }?.value)
            if (next == null) dao.delete(name) else dao.putAll(listOf(AppPreferenceEntity(name, next)))
        }
    }

    /** Saves the values [change] makes from the saved ones, in one transaction. */
    suspend fun updateAll(change: (Map<String, String>) -> Map<String, String>) {
        database.withWriteTransaction {
            dao.putAll(change(read()).map { (name, value) -> AppPreferenceEntity(name, value) })
        }
    }

    suspend fun remove(name: String) {
        database.withWriteTransaction { dao.delete(name) }
    }
}
