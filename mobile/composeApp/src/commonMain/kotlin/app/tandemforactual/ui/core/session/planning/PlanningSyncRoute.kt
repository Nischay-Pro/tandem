package app.tandemforactual.ui.core.session.planning

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import app.tandemforactual.api.client.TandemApiClient
import app.tandemforactual.api.client.WebDavClient
import app.tandemforactual.api.client.WebDavException
import app.tandemforactual.api.client.WebDavProblem
import app.tandemforactual.api.client.planningTransport
import app.tandemforactual.data.database.TandemDatabase
import app.tandemforactual.data.planning.FolderPlanningTransport
import app.tandemforactual.data.planning.PlanningFolder
import app.tandemforactual.data.planning.PlanningFolderException
import app.tandemforactual.data.planning.PlanningFolderMemory
import app.tandemforactual.data.planning.PlanningFolderProblem
import app.tandemforactual.data.planning.PlanningTransport
import app.tandemforactual.data.store.AppPreferencesStore
import app.tandemforactual.ui.core.HEX_RADIX
import app.tandemforactual.ui.core.session.AutomaticBackupSettings
import app.tandemforactual.ui.core.session.HttpStatus
import app.tandemforactual.ui.core.state.PlanningSyncStatus
import io.ktor.http.Url

/** Where this device syncs planning details. Each device chooses for itself; the choice never syncs. */
enum class PlanningSyncBackend {
    OFF,
    GATEWAY,
    WEBDAV,

    /** A folder on this device that a cloud provider keeps in step: iCloud Drive or Files on iOS, a document tree on Android. */
    FOLDER,
    ;

    companion object {
        const val KEY = "planningSyncBackend"
        const val FOLDER_KEY = "planningSyncFolder"
        const val FOLDER_LABEL_KEY = "planningSyncFolderLabel"

        fun restore(name: String?): PlanningSyncBackend? = entries.firstOrNull { it.name == name }
    }
}

/**
 * The chosen backend and how to reach its folder: the WebDAV folder automatic backups use, with its saved password, or
 * a folder picked on this device and how the platform opens it.
 */
internal data class PlanningSyncAccess(
    val backend: PlanningSyncBackend = PlanningSyncBackend.GATEWAY,
    val webDavUrl: String? = null,
    val webDavUser: String? = null,
    val webDavPassword: () -> String? = { null },
    val folder: String? = null,
    val openFolder: ((String) -> PlanningFolder)? = null,
)

/**
 * This device's planning sync choice as its saved settings hold it, so every path that syncs planning details reads
 * the same backend, WebDAV folder and picked folder.
 */
internal fun planningSyncAccess(
    preferences: Map<String, String>,
    webDavPassword: () -> String?,
    openFolder: ((String) -> PlanningFolder)?,
): PlanningSyncAccess {
    val backup = AutomaticBackupSettings.from(preferences)
    return PlanningSyncAccess(
        PlanningSyncBackend.restore(preferences[PlanningSyncBackend.KEY]) ?: PlanningSyncBackend.GATEWAY,
        backup.webDavUrl,
        backup.webDavUser,
        webDavPassword,
        preferences[PlanningSyncBackend.FOLDER_KEY]?.takeIf(String::isNotBlank),
        openFolder,
    )
}

/**
 * Opens the transport the chosen backend uses for one budget: Tandem's extension service, or a shared folder carrying
 * the same sealed messages. A WebDAV connection lasts one exchange.
 */
internal class PlanningSyncRoute(
    private val apiClient: TandemApiClient,
    private val database: (budgetId: String) -> TandemDatabase?,
    private val key: (String) -> ByteArray,
    var connect: (url: String, user: String, password: String) -> WebDavClient,
) {
    /** The device's choice once its settings are read; until then nothing syncs, so a choice of Off is never skipped. */
    var access by mutableStateOf<PlanningSyncAccess?>(null)

    /**
     * Runs [exchange] over the chosen backend; false before the choice is known, when sync is off, or when the server
     * doesn't run the extension service.
     */
    suspend fun run(
        budgetId: String,
        exchange: suspend (PlanningTransport) -> Unit,
    ): Boolean {
        val chosen = access ?: return false
        return when (chosen.backend) {
            PlanningSyncBackend.OFF -> {
                false
            }

            PlanningSyncBackend.GATEWAY -> {
                apiClient.planningTransport(budgetId)?.let {
                    exchange(it)
                    true
                } ?: false
            }

            PlanningSyncBackend.WEBDAV -> {
                exchangeOverWebDav(chosen, budgetId, exchange)
                true
            }

            PlanningSyncBackend.FOLDER -> {
                exchangeInFolder(chosen, budgetId, exchange)
                true
            }
        }
    }

    private suspend fun exchangeOverWebDav(
        chosen: PlanningSyncAccess,
        budgetId: String,
        exchange: suspend (PlanningTransport) -> Unit,
    ) {
        val url = chosen.webDavUrl ?: throw PlanningFolderException(PlanningFolderProblem.MISSING)
        val password = chosen.webDavPassword() ?: throw WebDavException(null, WebDavProblem.SIGN_IN_REJECTED)
        // Looked up before connecting: the budget's vault may be locked while that waits.
        val storage = checkNotNull(database(budgetId))
        connect(url, chosen.webDavUser.orEmpty(), password).use { folder ->
            folder.check()
            exchange(transport(folder, storage, budgetId, url))
        }
    }

    private suspend fun exchangeInFolder(
        chosen: PlanningSyncAccess,
        budgetId: String,
        exchange: suspend (PlanningTransport) -> Unit,
    ) {
        val location = chosen.folder ?: throw PlanningFolderException(PlanningFolderProblem.MISSING)
        val open = chosen.openFolder ?: throw PlanningFolderException(PlanningFolderProblem.ACCESS_LOST)
        val storage = checkNotNull(database(budgetId))
        exchange(transport(open(location), storage, budgetId, location))
    }

    private fun transport(
        folder: PlanningFolder,
        storage: TandemDatabase,
        budgetId: String,
        location: String,
    ): PlanningTransport {
        val memory = PreferenceFolderMemory(AppPreferencesStore(storage), memoryKey(budgetId, location))
        return FolderPlanningTransport(folder, budgetId, { key(budgetId) }, memory)
    }
}

/** What a failed folder exchange means for the person: a password or folder to fix, or a wait; null for other failures. */
internal fun folderFailureStatus(error: Exception): PlanningSyncStatus? =
    when (error) {
        is PlanningFolderException -> {
            when (error.problem) {
                PlanningFolderProblem.ACCESS_LOST -> PlanningSyncStatus.FOLDER_ACCESS_LOST
                PlanningFolderProblem.MISSING -> PlanningSyncStatus.FOLDER_MISSING
            }
        }

        is WebDavException -> {
            when {
                error.problem == WebDavProblem.SIGN_IN_REJECTED -> PlanningSyncStatus.FOLDER_REJECTED
                error.status == HttpStatus.FORBIDDEN -> PlanningSyncStatus.FOLDER_ACCESS_LOST
                error.status == HttpStatus.NOT_FOUND -> PlanningSyncStatus.FOLDER_MISSING
                error.status == HttpStatus.INSUFFICIENT_STORAGE -> PlanningSyncStatus.FOLDER_FULL
                else -> PlanningSyncStatus.WAITING
            }
        }

        else -> {
            null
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

/** What every folder's memory of [budgetId] is kept under. */
internal fun folderMemoryPrefix(budgetId: String): String = "internal:planning-folder:$budgetId:"

/** One budget in one folder, so choosing another folder starts reading it from the beginning. */
private fun memoryKey(
    budgetId: String,
    folder: String,
): String {
    val normalized =
        runCatching {
            val parsed = Url(folder.trim())
            val port = if (parsed.port == parsed.protocol.defaultPort) "" else ":${parsed.port}"
            "${parsed.protocol.name}://${parsed.host.lowercase()}$port${parsed.encodedPath.trimEnd('/')}"
        }.getOrElse { folder.trim().trimEnd('/') }
    return folderMemoryPrefix(budgetId) + normalized.hashCode().toUInt().toString(HEX_RADIX)
}
