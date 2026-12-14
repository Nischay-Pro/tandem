package app.tandemforactual.ui.core.session

import app.tandemforactual.api.client.BudgetCatalogItem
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
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put

/** Another Actual server this device stays signed in to, with its saved sign-in and the budgets it last listed. */
internal data class SavedServer(
    val serverUrl: String,
    val session: String,
    val owner: String,
    val budgets: List<BudgetCatalogItem>,
)

internal fun encodeSavedServers(servers: List<SavedServer>): String =
    JsonArray(
        servers.map { server ->
            buildJsonObject {
                put(SERVER_URL_KEY, server.serverUrl)
                put(SAVED_SERVER_SESSION_FIELD, server.session)
                put(SAVED_SERVER_OWNER_FIELD, server.owner)
                put(SAVED_SERVER_BUDGETS_FIELD, encodeCachedBudgetCatalog(server.budgets))
            }
        },
    ).toString()

internal fun decodeSavedServers(value: String?): List<SavedServer> {
    if (value.isNullOrBlank()) return emptyList()
    val root =
        try {
            Json.parseToJsonElement(value)
        } catch (_: SerializationException) {
            return emptyList()
        }
    return (root as? JsonArray).orEmpty().mapNotNull { element ->
        val server = element as? JsonObject ?: return@mapNotNull null
        SavedServer(
            serverUrl = server.stringValue(SERVER_URL_KEY) ?: return@mapNotNull null,
            session = server.stringValue(SAVED_SERVER_SESSION_FIELD) ?: return@mapNotNull null,
            owner = server.stringValue(SAVED_SERVER_OWNER_FIELD) ?: return@mapNotNull null,
            budgets = decodeCachedBudgetCatalog(server.stringValue(SAVED_SERVER_BUDGETS_FIELD).orEmpty()),
        )
    }
}

internal fun sameServer(
    first: String?,
    second: String?,
): Boolean = first != null && second != null && first.trim().trimEnd('/').equals(second.trim().trimEnd('/'), ignoreCase = true)

/** Budget ids that belong to a saved server, so the signed-in server's list leaves them out. */
internal fun TandemMobileSession.savedServerBudgetIds(): Set<String> =
    savedServers.flatMapTo(mutableSetOf()) { server -> server.budgets.map { it.budgetId } }
