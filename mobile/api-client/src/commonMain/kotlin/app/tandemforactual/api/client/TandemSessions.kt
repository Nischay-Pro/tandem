package app.tandemforactual.api.client

import kotlinx.coroutines.sync.withLock
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.put

fun TandemApiClient.readServerCapabilities(): ServerCapabilities? = if (isAuthenticated) ServerCapabilities(DIRECT_FEATURES) else null

suspend fun <T> TandemApiClient.withExclusiveSession(block: suspend () -> T): T = sessionMutex.withLock { block() }

fun TandemApiClient.exportStoredSession(): String? {
    val url = serverUrl
    val token = server?.token
    val current = device
    if (url == null || token == null || current == null) return null
    return buildJsonObject {
        put("serverUrl", url)
        put("token", token)
        put("deviceId", current.deviceId)
        put("principalId", current.principalId)
        put(PERSON_CONFIRMED_FIELD, current.personConfirmed)
        put("budgetIds", JsonArray(current.budgetIds.map(::JsonPrimitive)))
        if (customHeaders.isNotEmpty()) put("headers", JsonObject(customHeaders.mapValues { JsonPrimitive(it.value) }))
        savedServerAnswers?.let { put("serverAnswers", it) }
        localServerUrl?.let { put("localServerUrl", it) }
    }.toString()
}

suspend fun TandemApiClient.restoreStoredSession(value: String): AuthenticatedDevice {
    val root =
        runCatching { Json.parseToJsonElement(value).jsonObject }.getOrNull()
            ?: throw TandemApiProtocolException("Stored session is invalid")

    fun text(key: String) = (root[key] as? JsonPrimitive)?.contentOrNull ?: throw TandemApiProtocolException("Stored session is invalid")
    val restored =
        AuthenticatedDevice(
            text("deviceId"),
            text("principalId"),
            (root["budgetIds"] as? JsonArray)?.map { (it as JsonPrimitive).content }
                ?: throw TandemApiProtocolException("Stored session is invalid"),
            root.personConfirmed(),
        )
    return sessionMutex.withLock {
        customHeaders = (root["headers"] as? JsonObject)?.mapValues { (it.value as? JsonPrimitive)?.contentOrNull.orEmpty() }.orEmpty()
        connect(text("serverUrl")).token = text("token")
        savedServerAnswers = root["serverAnswers"] as? JsonArray
        localServerUrl = (root["localServerUrl"] as? JsonPrimitive)?.contentOrNull
        device = restored
        restored
    }
}

suspend fun TandemApiClient.listBudgets(): List<BudgetCatalogItem> =
    sessionMutex.withLock {
        val client = requireServer()
        call { client.listFiles() }.filter { !it.deleted && !it.groupId.isNullOrBlank() }.map {
            BudgetCatalogItem(it.groupId!!, it.name, it.encryptKeyId != null)
        }
    }

suspend fun TandemApiClient.revokeCurrentDevice() = forgetSession()

suspend fun TandemApiClient.forgetSession() {
    sessionMutex.withLock {
        closeBudgets()
        server = null
        signedOutServerUrl = serverUrl ?: signedOutServerUrl
        serverUrl = null
        verifiedLocalServerUrl = null
        device = null
        budgetPasswords.clear()
        forgetExtension()
    }
}

internal fun TandemApiClient.requireServer(): ActualServerClient =
    server?.takeIf { it.token != null } ?: throw TandemApiException("sign_in_required")

private val DIRECT_FEATURES = setOf("hold-total", "budget-order-merge", "rule-edit")
