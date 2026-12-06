package app.tandemforactual.api.client

import app.tandemforactual.data.planning.PlanningTransport
import app.tandemforactual.data.planning.RemotePlanningPage
import app.tandemforactual.data.planning.RemotePlanningRecord
import app.tandemforactual.data.planning.RemoteWrite
import app.tandemforactual.data.planning.WrappedPlanningKey
import io.ktor.client.HttpClient
import io.ktor.client.request.HttpRequestBuilder
import io.ktor.client.request.get
import io.ktor.client.request.header
import io.ktor.client.request.put
import io.ktor.client.request.setBody
import io.ktor.client.statement.HttpResponse
import io.ktor.client.statement.bodyAsText
import io.ktor.http.ContentType
import io.ktor.http.HttpStatusCode
import io.ktor.http.contentType
import io.ktor.http.encodeURLParameter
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
import kotlinx.serialization.json.boolean
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.int
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.long
import kotlinx.serialization.json.longOrNull
import kotlinx.serialization.json.put

/**
 * Extension sync failed; [status] is the HTTP status, or null when the service couldn't be reached, and [code] the
 * error code it gave, such as "quota_exceeded".
 */
class ExtensionSyncException(
    val status: Int?,
    val code: String? = null,
) : IllegalStateException(status?.let { "Extension sync answered HTTP $it" } ?: "Extension sync is unreachable")

/** What a server's extension sync offers; [budgetBytes] is how much it stores per budget, or null when it doesn't say. */
data class ExtensionCapabilities(
    val planningRecords: Boolean,
    val budgetBytes: Long?,
)

/** Talks to Tandem's optional extension sync for one budget, authorized by the Actual session token. */
@OptIn(ExperimentalEncodingApi::class)
class ExtensionSyncClient(
    private val http: () -> HttpClient,
    serverUrl: String,
    budgetId: String,
    private val token: () -> String?,
) : PlanningTransport {
    private val base = "${serverUrl.trimEnd('/')}/extension/v1/budgets/${budgetId.encodeURLPathPart()}"

    private suspend fun send(block: suspend HttpClient.() -> HttpResponse): HttpResponse =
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

    private suspend fun errorCode(response: HttpResponse): String? =
        runCatching {
            (Json.parseToJsonElement(response.bodyAsText()).jsonObject["error"] as? JsonObject)?.get("code")?.jsonPrimitive?.content
        }.getOrNull()

    override suspend fun key(): WrappedPlanningKey? {
        val response = send { get("$base/key") { auth() } }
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
            send {
                put("$base/key") {
                    auth()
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
            }
        if (response.status == HttpStatusCode.Conflict) return false
        json(response)
        return true
    }

    override suspend fun changes(
        after: Long,
        anchor: String?,
    ): RemotePlanningPage {
        val query = anchor?.let { "&anchor=${it.encodeURLParameter()}" }.orEmpty()
        val body = json(send { get("$base/changes?after=$after&limit=200$query") { auth() } })
        return RemotePlanningPage(
            body.getValue("records").jsonArray.map { record(it.jsonObject) },
            body.getValue("cursor").jsonPrimitive.long,
            body.getValue("hasMore").jsonPrimitive.boolean,
            body["restored"]?.jsonPrimitive?.boolean ?: false,
            body["pruned"]?.jsonPrimitive?.boolean ?: false,
        )
    }

    override suspend fun put(
        recordId: String,
        recordType: String,
        schemaVersion: Int,
        revision: Long,
        baseRevision: Long?,
        deleted: Boolean,
        iv: ByteArray,
        ciphertext: ByteArray,
    ): RemoteWrite {
        val response =
            send {
                put("$base/records/${recordId.encodeURLPathPart()}") {
                    auth()
                    contentType(ContentType.Application.Json)
                    setBody(
                        buildJsonObject {
                            put("recordType", recordType)
                            put("schemaVersion", schemaVersion)
                            put("revision", revision)
                            put("baseRevision", baseRevision?.let(::JsonPrimitive) ?: JsonNull)
                            put("deleted", deleted)
                            put("iv", Base64.encode(iv))
                            put("ciphertext", Base64.encode(ciphertext))
                        }.toString(),
                    )
                }
            }
        if (response.status == HttpStatusCode.Conflict) {
            val text = response.bodyAsText()
            val body = runCatching { Json.parseToJsonElement(text).jsonObject }.getOrNull() ?: throw ExtensionSyncException(409)
            return RemoteWrite.Conflict((body["current"] as? JsonObject)?.let(::record))
        }
        return RemoteWrite.Stored(json(response).getValue("seq").jsonPrimitive.long)
    }

    private fun record(body: JsonObject) =
        RemotePlanningRecord(
            recordId = body.text("recordId"),
            recordType = body.text("recordType"),
            schemaVersion = body.getValue("schemaVersion").jsonPrimitive.int,
            revision = body.getValue("revision").jsonPrimitive.long,
            deleted = body.getValue("deleted").jsonPrimitive.boolean,
            iv = Base64.decode(body.text("iv")),
            ciphertext = Base64.decode(body.text("ciphertext")),
            seq = body.getValue("seq").jsonPrimitive.long,
        )

    private fun JsonObject.text(name: String) = getValue(name).jsonPrimitive.content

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
                        runCatching {
                            val body = Json.parseToJsonElement(response.bodyAsText()).jsonObject
                            ExtensionCapabilities(
                                body["features"]?.jsonArray.orEmpty().any { it.jsonPrimitive.content == "planning-records" },
                                (body["budgetQuota"] as? JsonObject)?.get("bytes")?.jsonPrimitive?.longOrNull,
                            )
                        }.getOrDefault(ExtensionCapabilities(planningRecords = false, budgetBytes = null))
                    }

                    response.status.value == 408 || response.status.value == 429 || response.status.value >= 500 -> {
                        null
                    }

                    else -> {
                        ExtensionCapabilities(planningRecords = false, budgetBytes = null)
                    }
                }
            } catch (error: CancellationException) {
                throw error
            } catch (_: Exception) {
                null
            }
    }
}
