package app.tandemforactual.api.client

import app.tandemforactual.data.actual.ActualRelease
import app.tandemforactual.data.actual.SyncProtocol
import app.tandemforactual.data.actual.SyncRequest
import app.tandemforactual.data.actual.SyncResponse
import app.tandemforactual.data.actual.decodeResponseFile
import io.ktor.client.HttpClient
import io.ktor.client.request.header
import io.ktor.client.request.preparePost
import io.ktor.client.request.setBody
import io.ktor.client.statement.HttpResponse
import io.ktor.client.statement.bodyAsText
import io.ktor.http.ContentType
import io.ktor.http.Url
import io.ktor.http.contentType
import io.ktor.http.isSuccess
import io.ktor.utils.io.ClosedByteChannelException
import kotlin.uuid.Uuid
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.io.IOException
import kotlinx.io.files.Path
import kotlinx.io.files.SystemFileSystem
import kotlinx.io.files.SystemTemporaryDirectory
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.contentOrNull

/** A failure reported by an Actual server; [reason] is Actual's own code, such as `file-has-reset` or `invalid-password`. */
class ActualServerException(
    val reason: String,
    val httpStatus: Int? = null,
    cause: Throwable? = null,
) : Exception(reason, cause)

internal const val FILE_HAS_RESET = "file-has-reset"
internal const val FILE_NEEDS_UPLOAD = "file-needs-upload"
internal const val FILE_NOT_FOUND = "file-not-found"

/** Reasons a sync fails for good, because the server replaced or no longer has the budget this copy came from. */
internal val REPLACED_BUDGET_REASONS = setOf(FILE_HAS_RESET, FILE_NEEDS_UPLOAD, FILE_NOT_FOUND)

data class ActualLoginMethod(
    val method: String,
    val active: Boolean,
    val displayName: String?,
)

data class ActualServerStatus(
    val bootstrapped: Boolean,
    val loginMethods: List<ActualLoginMethod>,
)

data class ActualRemoteFile(
    val fileId: String,
    val groupId: String?,
    val name: String,
    val encryptKeyId: String?,
    val deleted: Boolean,
    val users: List<ActualFileUser>,
)

/** Someone Actual lets open a budget file, from its user directory. */
data class ActualFileUser(
    val userId: String,
    val displayName: String?,
    val userName: String?,
    val owner: Boolean,
)

data class ActualFileInfo(
    val fileId: String,
    val groupId: String?,
    val name: String,
    val encryptMeta: JsonObject?,
)

data class ActualKeyInfo(
    val id: String?,
    val salt: String?,
    val test: String?,
)

/** Talks to an Actual server's own HTTP API, the same endpoints Actual's web client uses. */
class ActualServerClient(
    internal var http: HttpClient,
    serverUrl: String,
) {
    internal var base = serverUrl.trimEnd('/')
    private var release: ActualRelease? = null

    init {
        Url(base)
    }

    /** The Actual release this server runs, read once from `/info`; the newest while it can't be read. */
    internal suspend fun actualRelease(): ActualRelease = readRelease() ?: ActualRelease.newest

    /** The Actual release this server runs, read once from `/info`; null while it can't be read. */
    internal suspend fun readRelease(): ActualRelease? {
        if (release == null) rememberActualVersion(fetchActualVersion(http, base))
        return release
    }

    /** The release last read from the server, without asking it again; the newest until one is known. */
    internal val knownRelease get() = release ?: ActualRelease.newest

    /** The release last read from the server, or null until one is known. */
    internal val knownReleaseOrNull get() = release

    /** Follows the Actual [version] the server reports, keeping the last one known while it can't say. */
    internal fun rememberActualVersion(version: String?) {
        if (version == null) return
        release = ActualRelease.of(version)
    }

    var token: String? = null

    /** Where a sync reply is kept while it is read; the budget storage's scratch folder, which is swept when the app starts. */
    internal var scratchDirectory: String = SystemTemporaryDirectory.toString()

    /**
     * The server's reply is written to a file and read from it a message at a time, so a reply as big as the budget is
     * never held in memory; the file goes with [SyncResponse.release].
     */
    suspend fun sync(request: SyncRequest): SyncResponse =
        http
            .preparePost("$base/sync/sync") {
                auth()
                contentType(ContentType("application", "actual-sync"))
                setBody(SyncProtocol.encode(request))
            }.execute { response ->
                if (!response.status.isSuccess()) throw failure(response)
                val path = "$scratchDirectory/sync-reply-${Uuid.random()}"
                var read = false
                try {
                    response.saveTo(path, MAX_SYNC_REPLY_BYTES, "invalid-sync-reply")
                    SyncProtocol.decodeResponseFile(path).also { read = true }
                } finally {
                    if (!read) storage { SystemFileSystem.delete(Path(path), mustExist = false) }
                }
            }

    /** Signs a request; a request an API key can't make fails here instead of reading as an expired sign-in. */
    internal fun io.ktor.client.request.HttpRequestBuilder.auth() {
        val token = token ?: throw ActualServerException("unauthorized")
        val path = url.build().encodedPath.removePrefix(Url(base).encodedPath)
        if (token.startsWith(API_KEY_PREFIX) && !acceptsApiKey(path)) throw ActualServerException("api-key-not-allowed")
        header("x-actual-token", token)
    }

    internal suspend fun json(response: HttpResponse): JsonObject {
        val text = response.bodyAsText()
        val body = runCatching { Json.parseToJsonElement(text) as JsonObject }.getOrNull()
        if (!response.status.isSuccess() || body == null || body.serverText("status") == "error") {
            throw ActualServerException(body?.serverText("reason") ?: reasonFor(response.status.value, text), response.status.value)
        }
        return body
    }

    internal suspend fun failure(response: HttpResponse): ActualServerException = failure(response.status.value) { response.bodyAsText() }

    internal suspend fun failure(
        status: Int,
        readBody: suspend () -> String,
    ): ActualServerException {
        val text =
            try {
                readBody()
            } catch (error: ClosedByteChannelException) {
                closedBodyText(error)
            } catch (error: CancellationException) {
                throw error
            } catch (_: IOException) {
                ""
            } catch (_: IllegalStateException) {
                ""
            }
        val reason =
            runCatching { (Json.parseToJsonElement(text) as JsonObject).serverText("reason") }.getOrNull()
                ?: reasonFor(status, text)
        return ActualServerException(reason, status)
    }
}

/** No body text for a response whose channel closed, unless it closed because the call was cancelled. */
private suspend fun closedBodyText(error: ClosedByteChannelException): String {
    currentCoroutineContext().ensureActive()
    (error.cause as? CancellationException)?.let { throw it }
    return ""
}

private fun reasonFor(
    status: Int,
    text: String,
): String =
    when {
        text.trim().matches(Regex("^[a-z-]{3,40}$")) -> text.trim()
        status in HTTP_SUCCESS -> "invalid-response"
        else -> STATUS_REASONS[status] ?: if (status in HTTP_SERVER_ERRORS) "server-unavailable" else "network-failure"
    }

/** The text an Actual reply holds under [key], or null when it has none. */
internal fun JsonObject.serverText(key: String): String? = (this[key] as? JsonPrimitive)?.contentOrNull

/** Actual's API keys, which open only the budgets they were made for. */
internal const val API_KEY_PREFIX = "actual_"

private val API_KEY_ROUTES =
    setOf(
        "/account/validate",
        "/sync/list-user-files",
        "/sync/get-user-file-info",
        "/sync/download-user-file",
        "/sync/sync",
        "/sync/user-get-key",
    )

private val API_KEY_BANK_SERVICES = setOf("simplefin", "pluggyai", "gocardless", "enablebanking", "akahu")

/** Whether Actual accepts an API key on [path]; bank sync then decides by the key's permissions. */
private fun acceptsApiKey(path: String): Boolean = path in API_KEY_ROUTES || path.split('/').getOrNull(1) in API_KEY_BANK_SERVICES

private val HTTP_SUCCESS = 200..299
private val HTTP_SERVER_ERRORS = 500..599
private val STATUS_REASONS =
    mapOf(
        401 to "unauthorized",
        403 to "unauthorized",
        404 to "not-found",
        413 to "file-too-large",
        429 to "rate-limited",
    )

private const val MAX_SYNC_REPLY_BYTES = 1L shl 30
