package app.tandemforactual.ui.core.session.planning

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import app.tandemforactual.api.client.TandemApiClient
import app.tandemforactual.api.client.WebDavClient
import app.tandemforactual.api.client.WebDavException
import app.tandemforactual.api.client.WebDavProblem
import app.tandemforactual.data.database.TandemDatabase
import app.tandemforactual.data.planning.FolderPlanningTransport
import app.tandemforactual.data.planning.PlanningFolderMemory
import app.tandemforactual.data.planning.PlanningTransport
import app.tandemforactual.data.store.AppPreferencesStore

/** Where this device syncs planning details. Each device chooses for itself; the choice never syncs. */
enum class PlanningSyncBackend {
    OFF,
    GATEWAY,
    WEBDAV,
    ;

    companion object {
        const val KEY = "planningSyncBackend"

        fun restore(name: String?): PlanningSyncBackend? = entries.firstOrNull { it.name == name }
    }
}

/** The chosen backend and how to reach a WebDAV folder: the one automatic backups use, with its saved password. */
internal data class PlanningSyncAccess(
    val backend: PlanningSyncBackend = PlanningSyncBackend.GATEWAY,
    val webDavUrl: String? = null,
    val webDavUser: String? = null,
    val webDavPassword: () -> String? = { null },
)

/**
 * Opens the transport the chosen backend uses for one budget: Tandem's extension service, or a shared folder carrying
 * the same sealed messages. A WebDAV connection lasts one exchange.
 */
internal class PlanningSyncRoute(
    private val apiClient: TandemApiClient,
    private val database: () -> TandemDatabase?,
    private val key: (String) -> ByteArray,
    var connect: (url: String, user: String, password: String) -> WebDavClient,
) {
    var access by mutableStateOf(PlanningSyncAccess())

    /** Runs [exchange] over the chosen backend; false when sync is off or the server doesn't run the extension service. */
    suspend fun run(
        budgetId: String,
        exchange: suspend (PlanningTransport) -> Unit,
    ): Boolean {
        val chosen = access
        when (chosen.backend) {
            PlanningSyncBackend.OFF -> {
                return false
            }

            PlanningSyncBackend.GATEWAY -> {
                exchange(apiClient.planningTransport(budgetId) ?: return false)
            }

            PlanningSyncBackend.WEBDAV -> {
                val url = chosen.webDavUrl ?: throw WebDavException(null, WebDavProblem.OPEN_FOLDER)
                val password = chosen.webDavPassword() ?: throw WebDavException(null, WebDavProblem.SIGN_IN_REJECTED)
                val store = AppPreferencesStore(checkNotNull(database()))
                val memory = PreferenceFolderMemory(store, memoryKey(budgetId, url))
                connect(url, chosen.webDavUser.orEmpty(), password).use { folder ->
                    folder.check()
                    exchange(FolderPlanningTransport(folder, budgetId, { key(budgetId) }, memory))
                }
            }
        }
        return true
    }
}

/** What this device knows about one budget's folder, kept with the app's internal settings so it never syncs. */
private class PreferenceFolderMemory(
    private val store: AppPreferencesStore,
    private val name: String,
) : PlanningFolderMemory {
    override suspend fun load(): String? = store.read()[name]

    override suspend fun save(state: String) = store.putValue(name, state)
}

/** One budget in one folder, so choosing another folder starts reading it from the beginning. */
private fun memoryKey(
    budgetId: String,
    folder: String,
) = "internal:planning-folder:$budgetId:${folder.hashCode().toUInt().toString(16)}"
