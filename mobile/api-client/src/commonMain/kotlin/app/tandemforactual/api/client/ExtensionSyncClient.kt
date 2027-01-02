package app.tandemforactual.api.client

import app.tandemforactual.data.json.int
import app.tandemforactual.data.json.long
import app.tandemforactual.data.json.longOrNull
import app.tandemforactual.data.planning.PlanningMessagePage
import app.tandemforactual.data.planning.PlanningResetUnsupportedException
import app.tandemforactual.data.planning.PlanningStartOverRefusal
import app.tandemforactual.data.planning.PlanningStartOverRefused
import app.tandemforactual.data.planning.PlanningTransport
import app.tandemforactual.data.planning.PlanningTransportException
import app.tandemforactual.data.planning.SealedPlanningMessage
import app.tandemforactual.data.planning.WrappedPlanningKey
import io.ktor.client.HttpClient
import io.ktor.client.request.HttpRequestBuilder
import io.ktor.client.request.get
import io.ktor.client.request.header
import io.ktor.client.request.post
import io.ktor.client.request.put
import io.ktor.client.request.setBody
import io.ktor.client.statement.HttpResponse
import io.ktor.client.statement.bodyAsText
import io.ktor.http.ContentType
import io.ktor.http.HttpStatusCode
import io.ktor.http.contentType
import io.ktor.http.encodeURLPathPart
import io.ktor.http.isSuccess
import kotlin.io.encoding.Base64
import kotlin.io.encoding.ExperimentalEncodingApi
import kotlinx.coroutines.CancellationException
import kotlinx.io.IOException
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.addJsonObject
import kotlinx.serialization.json.boolean
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.put
import kotlinx.serialization.json.putJsonArray

/**
 * Extension sync failed; [status] is the HTTP status, or null when the service couldn't be reached, and [code] the
 * error code it gave, such as "quota_exceeded".
 */
class ExtensionSyncException(
    val status: Int?,
    val code: String? = null,
) : PlanningTransportException(status?.let { "Extension sync answered HTTP $it" } ?: "Extension sync is unreachable")

/**
 * What a server's extension sync offers; [budgetBytes] is how much it stores per budget, or null when it doesn't say, and
 * [planningKeyReset] whether it can start planning sync over.
 */
data class ExtensionCapabilities(
    val planningMessages: Boolean,
    val budgetBytes: Long?,
    val planningKeyReset: Boolean,
)

private val NO_EXTENSION = ExtensionCapabilities(planningMessages = false, budgetBytes = null, planningKeyReset = false)

/** Talks to Tandem's optional extension sync for one budget, authorized by the Actual session token. */
@OptIn(ExperimentalEncodingApi::class)
class ExtensionSyncClient(
    private val http: () -> HttpClient,
    serverUrl: String,
    budgetId: String,
    private val token: () -> String?,
) : PlanningTransport {
    private val base = "${serverUrl.trimEnd('/')}/extension/v1/budgets/${budgetId.encodeURLPathPart()}"

    private suspend fun request(block: suspend HttpClient.() -> HttpResponse): HttpResponse =
        try {
            http().block()
        } catch (_: IOException) {
            throw ExtensionSyncException(null)
        }

    private fun HttpRequestBuilder.auth() = header("x-actual-token", token() ?: throw TandemApiException("sign_in_required"))

    private suspend fun json(response: HttpResponse): JsonObject {
        if (!response.status.isSuccess()) throw ExtensionSyncException(response.status.value, errorCode(response))
        return Json.parseToJsonElement(response.bodyAsText()).jsonObject
    }

    override suspend fun key(): WrappedPlanningKey? {
        val response = request { get("$base/key") { auth() } }
        if (response.status == HttpStatusCode.NotFound) return null
        val body = json(response)
        return WrappedPlanningKey(
            body.text("keyId"),
            Base64.decode(body.text("wrappedKey")),
            Base64.decode(body.text("wrapSalt")),
            Base64.decode(body.text("keyCheck")),
        )
    }

    override suspend fun putKey(
        key: WrappedPlanningKey,
        expectedKeyId: String?,
    ): Boolean {
        val response =
            request {
                put("$base/key") {
                    auth()
                    keyChange(key, expectedKeyId)
                }
            }
        if (response.status == HttpStatusCode.Conflict) return false
        json(response)
        return true
    }

    /** Nothing to do: the service drops the old key's messages in the same step that swaps the key. */
    override suspend fun dropOtherKeys() = Unit

    /** A refusal names the key the service holds, or none when the reply doesn't say. */
    override suspend fun resetKey(
        key: WrappedPlanningKey,
        expectedKeyId: String?,
    ): PlanningStartOverRefused? {
        val response =
            request {
                post("$base/key/reset") {
                    auth()
                    keyChange(key, expectedKeyId)
                }
            }
        if (response.status ==
            HttpStatusCode.Conflict
        ) {
            return PlanningStartOverRefused(PlanningStartOverRefusal.CHANGED, currentKeyId(response))
        }
        if (response.status == HttpStatusCode.NotFound && errorCode(response) == "not_found") {
            throw PlanningResetUnsupportedException()
        }
        json(response)
        return null
    }

    private suspend fun currentKeyId(response: HttpResponse): String? =
        runCatching {
            (Json.parseToJsonElement(response.bodyAsText()).jsonObject["currentKeyId"] as? JsonPrimitive)?.contentOrNull
        }.onFailure { if (it is CancellationException) throw it }
            .getOrNull()

    private fun HttpRequestBuilder.keyChange(
        key: WrappedPlanningKey,
        expectedKeyId: String?,
    ) {
        contentType(ContentType.Application.Json)
        setBody(
            buildJsonObject {
                put("keyId", key.keyId)
                put("wrappedKey", Base64.encode(key.wrappedKey))
                put("wrapSalt", Base64.encode(key.wrapSalt))
                put("keyCheck", Base64.encode(key.keyCheck))
                put("expectedKeyId", expectedKeyId?.let(::JsonPrimitive) ?: JsonNull)
            }.toString(),
        )
    }

    override suspend fun messages(after: Long): PlanningMessagePage {
        val body = json(request { get("$base/messages?after=$after&limit=200") { auth() } })
        return PlanningMessagePage(
            body.getValue("messages").jsonArray.map { message(it.jsonObject) },
            body.getValue("cursor").jsonPrimitive.long,
            body.getValue("hasMore").jsonPrimitive.boolean,
            body.getValue("hash").jsonPrimitive.int,
        )
    }

    override suspend fun send(messages: List<SealedPlanningMessage>) {
        json(
            request {
                post("$base/messages") {
                    auth()
                    contentType(ContentType.Application.Json)
                    setBody(
                        buildJsonObject {
                            putJsonArray("messages") {
                                for (message in messages) {
                                    addJsonObject {
                                        put("timestamp", message.timestamp)
                                        put("cell", message.cell)
                                        put("iv", Base64.encode(message.iv))
                                        put("ciphertext", Base64.encode(message.ciphertext))
                                    }
                                }
                            }
                        }.toString(),
                    )
                }
            },
        )
    }

    companion object {
        /**
         * What this server's extension sync offers; budgets work the same without it. Null when the server couldn't say
         * right now (offline, timed out, overloaded), so the answer isn't remembered.
         */
        suspend fun capabilities(
            http: HttpClient,
            serverUrl: String,
        ): ExtensionCapabilities? =
            try {
                val response = http.get("${serverUrl.trimEnd('/')}/extension/v1/capabilities")
                when {
                    response.status.isSuccess() -> {
                        val text = response.bodyAsText()
                        runCatching {
                            val body = Json.parseToJsonElement(text).jsonObject
                            val features = body["features"]?.jsonArray.orEmpty().map { it.jsonPrimitive.content }
                            ExtensionCapabilities(
                                "planning-messages" in features,
                                (body["budgetQuota"] as? JsonObject)?.get("bytes")?.jsonPrimitive?.longOrNull,
                                "planning-key-reset" in features,
                            )
                        }.getOrDefault(NO_EXTENSION)
                    }

                    response.status.value in RETRYABLE_STATUSES || response.status.value >= HttpStatusCode.InternalServerError.value -> {
                        null
                    }

                    else -> {
                        NO_EXTENSION
                    }
                }
            } catch (error: CancellationException) {
                throw error
            } catch (_: Exception) {
                null
            }
    }
}

private val RETRYABLE_STATUSES = setOf(408, 429)

private suspend fun errorCode(response: HttpResponse): String? =
    runCatching {
        (Json.parseToJsonElement(response.bodyAsText()).jsonObject["error"] as? JsonObject)?.get("code")?.jsonPrimitive?.content
    }.getOrNull()

private fun message(body: JsonObject) =
    SealedPlanningMessage(
        timestamp = body.text("timestamp"),
        cell = body.text("cell"),
        iv = Base64.decode(body.text("iv")),
        ciphertext = Base64.decode(body.text("ciphertext")),
    )

private fun JsonObject.text(name: String) = getValue(name).jsonPrimitive.content
