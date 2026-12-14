package app.tandemforactual.ui.core.session

import app.tandemforactual.api.client.BudgetCatalogItem
import app.tandemforactual.ui.core.ADDING_SERVER_HEADERS_FIELD
import app.tandemforactual.ui.core.SAVED_SERVERS_FIELD
import app.tandemforactual.ui.core.SAVED_SERVER_BUDGETS_FIELD
import app.tandemforactual.ui.core.SAVED_SERVER_OWNER_FIELD
import app.tandemforactual.ui.core.SAVED_SERVER_SESSION_FIELD
import app.tandemforactual.ui.core.SERVER_URL_KEY
import app.tandemforactual.ui.core.state.decodeCachedBudgetCatalog
import app.tandemforactual.ui.core.state.encodeCachedBudgetCatalog
import kotlinx.serialization.SerializationException
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.put

/** Another Actual server this device stays signed in to, with its saved sign-in and the budgets it last listed. */
internal data class SavedServer(
    val serverUrl: String,
    val session: String,
    val owner: String,
    val budgets: List<BudgetCatalogItem>,
)

/**
 * What the saved-servers store holds: the servers, and while "Add another server" is open, the headers typed for the
 * new server, so they survive the app restarting during a browser sign-in.
 */
internal data class SavedServerState(
    val servers: List<SavedServer> = emptyList(),
    val addingServerHeaders: Map<String, String>? = null,
)

internal fun encodeSavedServers(state: SavedServerState): String =
    buildJsonObject {
        put(
            SAVED_SERVERS_FIELD,
            JsonArray(
                state.servers.map { server ->
                    buildJsonObject {
                        put(SERVER_URL_KEY, server.serverUrl)
                        put(SAVED_SERVER_SESSION_FIELD, server.session)
                        put(SAVED_SERVER_OWNER_FIELD, server.owner)
                        put(SAVED_SERVER_BUDGETS_FIELD, encodeCachedBudgetCatalog(server.budgets))
                    }
                },
            ),
        )
        state.addingServerHeaders?.let { headers ->
            put(ADDING_SERVER_HEADERS_FIELD, JsonObject(headers.mapValues { (_, value) -> JsonPrimitive(value) }))
        }
    }.toString()

internal fun decodeSavedServers(value: String?): SavedServerState {
    if (value.isNullOrBlank()) return SavedServerState()
    val root =
        try {
            Json.parseToJsonElement(value) as? JsonObject
        } catch (_: SerializationException) {
            null
        } ?: return SavedServerState()
    val servers =
        (root[SAVED_SERVERS_FIELD] as? JsonArray).orEmpty().mapNotNull { element ->
            val server = element as? JsonObject ?: return@mapNotNull null
            SavedServer(
                serverUrl = server.stringValue(SERVER_URL_KEY) ?: return@mapNotNull null,
                session = server.stringValue(SAVED_SERVER_SESSION_FIELD) ?: return@mapNotNull null,
                owner = server.stringValue(SAVED_SERVER_OWNER_FIELD) ?: return@mapNotNull null,
                budgets = decodeCachedBudgetCatalog(server.stringValue(SAVED_SERVER_BUDGETS_FIELD).orEmpty()),
            )
        }
    val headers =
        (root[ADDING_SERVER_HEADERS_FIELD] as? JsonObject)?.mapNotNull { (name, header) ->
            (header as? JsonPrimitive)?.contentOrNull?.let { name to it }
        }
    return SavedServerState(servers, headers?.toMap())
}

internal fun sameServer(
    first: String?,
    second: String?,
): Boolean = first != null && second != null && first.trim().trimEnd('/').equals(second.trim().trimEnd('/'), ignoreCase = true)

/** Budget ids that belong to another server, so the signed-in server's list leaves them out. */
internal fun TandemMobileSession.savedServerBudgetIds(): Set<String> =
    savedServers.flatMapTo(otherServerBudgetIds.toMutableSet()) { server -> server.budgets.map { it.budgetId } }

/** The server a switch signed in to, and its own address on the home network or VPN, blank when it has none. */
internal data class SwitchedServer(
    val serverUrl: String,
    val localServerUrl: String,
)
