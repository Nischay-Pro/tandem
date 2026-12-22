package app.tandemforactual.data.store

import kotlinx.serialization.SerializationException
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.put

/** How a server and the account signed in to it are named in this device's settings. */
fun serverIdentity(
    serverUrl: String,
    principalId: String,
): String =
    buildJsonObject {
        put(SERVER_URL_FIELD, serverUrl.trim().trimEnd('/'))
        put(PRINCIPAL_FIELD, principalId)
    }.toString()

/** Which server each budget on this device came from, by budget id. The edit queue's own entry isn't one. */
fun budgetServers(preferences: Map<String, String?>): Map<String, String> {
    val text = preferences[AppPreferencesStore.BUDGET_SERVERS_KEY]
    if (text.isNullOrBlank()) return emptyMap()
    val root =
        try {
            Json.parseToJsonElement(text)
        } catch (_: SerializationException) {
            return emptyMap()
        }
    return (root as? JsonObject)
        .orEmpty()
        .minus(BUDGET_MUTATION_METADATA_BUDGET_ID)
        .mapNotNull { (budgetId, server) -> (server as? JsonPrimitive)?.contentOrNull?.let { budgetId to it } }
        .toMap()
}

private fun encodeBudgetServers(servers: Map<String, String>): String? =
    servers.takeIf { it.isNotEmpty() }?.let { JsonObject(it.mapValues { (_, server) -> JsonPrimitive(server) }).toString() }

/** True when [budgetId] is kept under another sign-in than the active one, so it is neither shown, edited nor synced here. */
fun ownedByAnotherServer(
    preferences: Map<String, String?>,
    budgetId: String?,
): Boolean {
    if (budgetId.isNullOrBlank()) return false
    val server = budgetServers(preferences)[budgetId] ?: return false
    return server != preferences[AppPreferencesStore.ACTIVE_SERVER_KEY].orEmpty()
}

/** Budgets on this device kept under other sign-ins to the server this device is signed in to, with their owners. */
fun budgetsOfOtherPeople(preferences: Map<String, String?>): Map<String, String> {
    val active = preferences[AppPreferencesStore.ACTIVE_SERVER_KEY].orEmpty()
    return budgetServers(preferences).filterValues { it != active && sameActualServer(it, active) }
}

/** Signs this device in as [owner] and gives them [budgetIds], both or neither. */
suspend fun AppPreferencesStore.signInAs(
    owner: String,
    budgetIds: Collection<String>,
) = updateAll { saved ->
    val servers = encodeBudgetServers(budgetServers(saved) + budgetIds.associateWith { owner })
    mapOf(AppPreferencesStore.ACTIVE_SERVER_KEY to owner) +
        listOfNotNull(servers?.let { AppPreferencesStore.BUDGET_SERVERS_KEY to it })
}

/** Records [server] for each of [budgetIds] that has no server yet. */
suspend fun AppPreferencesStore.claimBudgets(
    server: String,
    budgetIds: Collection<String>,
) {
    if (server.isBlank() || budgetIds.isEmpty()) return
    update(AppPreferencesStore.BUDGET_SERVERS_KEY) { saved ->
        val servers = budgetServers(mapOf(AppPreferencesStore.BUDGET_SERVERS_KEY to saved))
        encodeBudgetServers(servers + budgetIds.filterNot { it in servers || isDemoBudgetId(it) }.associateWith { server })
    }
}

/** Forgets which server [budgetIds] came from, once their data is gone from this device. */
suspend fun AppPreferencesStore.forgetBudgetServers(budgetIds: Collection<String>) {
    update(AppPreferencesStore.BUDGET_SERVERS_KEY) { saved ->
        encodeBudgetServers(budgetServers(mapOf(AppPreferencesStore.BUDGET_SERVERS_KEY to saved)) - budgetIds.toSet())
    }
}
