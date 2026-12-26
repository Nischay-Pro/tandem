package app.tandemforactual.api.client

import app.tandemforactual.data.planning.PlanningFolder
import io.ktor.client.HttpClient
import io.ktor.client.call.body
import io.ktor.client.request.HttpRequestBuilder
import io.ktor.client.request.header
import io.ktor.client.request.request
import io.ktor.client.request.setBody
import io.ktor.client.statement.HttpResponse
import io.ktor.client.statement.bodyAsText
import io.ktor.http.ContentType
import io.ktor.http.HttpMethod
import io.ktor.http.HttpStatusCode
import io.ktor.http.URLBuilder
import io.ktor.http.Url
import io.ktor.http.content.ByteArrayContent
import io.ktor.http.decodeURLPart
import io.ktor.http.encodeURLPathPart
import io.ktor.http.isSuccess
import io.ktor.http.takeFrom
import kotlin.io.encoding.Base64
import kotlin.io.encoding.ExperimentalEncodingApi
import kotlin.random.Random
import kotlinx.coroutines.CancellationException

/** Which step with the WebDAV server failed, so the app can explain it in the person's language. */
enum class WebDavProblem {
    INSECURE_ADDRESS,
    UNREACHABLE,
    SIGN_IN_REJECTED,
    CREATE_FOLDER,
    OPEN_FOLDER,
    UPLOAD,
    LIST_FOLDER,
    DELETE_OLD,
}

class WebDavException(
    val status: Int?,
    val problem: WebDavProblem,
) : IllegalStateException("WebDAV ${problem.name.lowercase()} failed" + (status?.let { " with HTTP $it" } ?: ""))

/**
 * A folder on a WebDAV server, such as Nextcloud, ownCloud or a NAS, where automatic backups are copied and planning
 * sync keeps its files. Only HTTPS addresses are accepted, except on the local network, so the password never crosses
 * the internet in the clear. The client owns [http] and closes it, including when the address is rejected.
 */
@OptIn(ExperimentalEncodingApi::class)
class WebDavClient(
    private val http: HttpClient,
    folderUrl: String,
    private val username: String,
    private val password: String,
) : AutoCloseable,
    PlanningFolder {
    private val folder =
        try {
            parseServerUrl(folderUrl, allowInsecurePrivateNetwork = true).toString().trimEnd('/') + "/"
        } catch (_: TandemApiException) {
            http.close()
            throw WebDavException(null, WebDavProblem.INSECURE_ADDRESS)
        }

    /** Checks the address and sign-in, creating the folder when it doesn't exist yet. */
    suspend fun check() {
        val found = send(PROPFIND, folder) { header("Depth", "0") }
        if (found.status == HttpStatusCode.NotFound) {
            val created = send(MKCOL, folder)
            if (created.status == HttpStatusCode.MethodNotAllowed) {
                val rechecked = send(PROPFIND, folder) { header("Depth", "0") }
                if (rechecked.status != HttpStatusCode.MultiStatus) fail(created, WebDavProblem.CREATE_FOLDER)
            } else if (created.status != HttpStatusCode.Created && created.status != HttpStatusCode.NoContent) {
                fail(created, WebDavProblem.CREATE_FOLDER)
            }
        } else if (found.status != HttpStatusCode.MultiStatus) {
            fail(found, WebDavProblem.OPEN_FOLDER)
        }
    }

    suspend fun upload(
        name: String,
        bytes: ByteArray,
    ) {
        val response =
            send(HttpMethod.Put, file(name)) { setBody(ByteArrayContent(bytes, ContentType.Application.OctetStream)) }
        if (!response.status.isSuccess()) fail(response, WebDavProblem.UPLOAD)
    }

    override suspend fun write(
        name: String,
        bytes: ByteArray,
    ) {
        val temp = "$name.${tempTag()}.partial"
        uploadTemp(temp, bytes)
        moveOrFallback(temp, name, bytes)
    }

    private suspend fun uploadTemp(
        temp: String,
        bytes: ByteArray,
    ) {
        try {
            upload(temp, bytes)
        } catch (error: CancellationException) {
            throw error
        } catch (error: WebDavException) {
            if (error.problem != WebDavProblem.UNREACHABLE && error.problem != WebDavProblem.SIGN_IN_REJECTED) {
                deleteQuietly(temp)
            }
            throw error
        }
    }

    private suspend fun moveOrFallback(
        temp: String,
        name: String,
        bytes: ByteArray,
    ) {
        try {
            move(temp, name)
        } catch (error: CancellationException) {
            throw error
        } catch (error: WebDavException) {
            deleteQuietly(temp)
            if (error.status in MOVE_FALLBACK_STATUSES) upload(name, bytes) else throw error
        }
    }

    private suspend fun deleteQuietly(name: String) {
        try {
            delete(name)
        } catch (error: CancellationException) {
            throw error
        } catch (_: WebDavException) {
            // Best-effort temp cleanup.
        }
    }

    override suspend fun read(name: String): ByteArray? {
        val response = send(HttpMethod.Get, file(name))
        if (response.status == HttpStatusCode.NotFound) return null
        if (!response.status.isSuccess()) fail(response, WebDavProblem.OPEN_FOLDER)
        return response.body<ByteArray>()
    }

    /** Renames [from] to [to], replacing any file already called [to]. */
    suspend fun move(
        from: String,
        to: String,
    ) {
        val response =
            send(MOVE, file(from)) {
                header("Destination", file(to))
                header("Overwrite", "T")
            }
        if (!response.status.isSuccess()) fail(response, WebDavProblem.UPLOAD)
    }

    /** The names of the files directly inside the folder. */
    override suspend fun list(): List<String> {
        val response = send(PROPFIND, folder) { header("Depth", "1") }
        if (response.status != HttpStatusCode.MultiStatus) fail(response, WebDavProblem.LIST_FOLDER)
        val base = Url(folder)
        val own = normalizePercentEncoding(base.encodedPath.trimEnd('/'))
        return hrefs(response.bodyAsText())
            .mapNotNull { resolveHref(base, it) }
            .filter { it != own && it.substringBeforeLast('/') == own }
            .map { it.substringAfterLast('/').decodeURLPart() }
            .filter { it.isNotEmpty() }
            .distinct()
    }

    private fun resolveHref(
        base: Url,
        href: String,
    ): String? =
        runCatching {
            val trimmed = href.trim()
            val absolute = SCHEME_PREFIX.containsMatchIn(trimmed)
            val relative = trimmed.replace(LEADING_DOT_SLASH, "")
            val resolved =
                if (trimmed.startsWith("/") || absolute) {
                    URLBuilder(folder).takeFrom(trimmed).build()
                } else {
                    URLBuilder(folder).takeFrom(folder + relative).build()
                }
            if (!sameOrigin(base, resolved)) return null
            normalizePercentEncoding(resolved.encodedPath.trimEnd('/'))
        }.getOrNull()

    private fun sameOrigin(
        a: Url,
        b: Url,
    ): Boolean = a.protocol == b.protocol && a.host.equals(b.host, ignoreCase = true) && a.port == b.port

    private fun normalizePercentEncoding(path: String): String = PERCENT_HEX.replace(path) { it.value.uppercase() }

    override suspend fun delete(name: String) {
        val response = send(HttpMethod.Delete, file(name))
        if (!response.status.isSuccess() && response.status != HttpStatusCode.NotFound) fail(response, WebDavProblem.DELETE_OLD)
    }

    private fun file(name: String) = folder + name.encodeURLPathPart()

    private suspend fun send(
        method: HttpMethod,
        url: String,
        configure: HttpRequestBuilder.() -> Unit = {},
    ): HttpResponse =
        requestWork({ WebDavException(null, WebDavProblem.UNREACHABLE) }) {
            http.request(url) {
                this.method = method
                header("Authorization", "Basic " + Base64.encode("$username:$password".encodeToByteArray()))
                configure()
            }
        }

    override fun close() = http.close()

    private fun fail(
        response: HttpResponse,
        problem: WebDavProblem,
    ): Nothing =
        throw WebDavException(
            response.status.value,
            if (response.status == HttpStatusCode.Unauthorized) WebDavProblem.SIGN_IN_REJECTED else problem,
        )

    companion object {
        /** A client with the platform's default HTTP engine; close it when done. */
        fun connect(
            folderUrl: String,
            username: String,
            password: String,
        ) = WebDavClient(actualHttpClient(), folderUrl, username, password)

        private val PROPFIND = HttpMethod("PROPFIND")
        private val MKCOL = HttpMethod("MKCOL")
        private val MOVE = HttpMethod("MOVE")
        private val MOVE_FALLBACK_STATUSES = setOf(405, 501)
        private val ENTITY_REGEX = Regex("&(amp|lt|gt|quot|apos|#x[0-9a-fA-F]+|#[0-9]+);")
        private val SCHEME_PREFIX = Regex("^[A-Za-z][A-Za-z0-9+.-]*://")
        private val LEADING_DOT_SLASH = Regex("^(?:\\./)+")
        private val PERCENT_HEX = Regex("%[0-9a-fA-F]{2}")

        private const val TEMP_TAG_BYTES = 4
        private const val HEX_RADIX = 16
        private const val DECIMAL_RADIX = 10
        private const val MAX_CODE_POINT = 0x10FFFF
        private const val BMP_MAX = 0xFFFF
        private const val SUPPLEMENTARY_OFFSET = 0x10000
        private const val SURROGATE_HIGH_START = 0xD800
        private const val SURROGATE_LOW_START = 0xDC00
        private const val SURROGATE_END = 0xDFFF
        private const val SURROGATE_SHIFT = 10
        private const val SURROGATE_MASK = 0x3FF

        private fun tempTag(): String = Random.nextBytes(TEMP_TAG_BYTES).toHexString()

        private fun hrefs(xml: String): List<String> =
            Regex("<(?:[A-Za-z_][A-Za-z0-9._-]*:)?href(?:\\s[^>]*)?>([^<]*)</(?:[A-Za-z_][A-Za-z0-9._-]*:)?href>", RegexOption.IGNORE_CASE)
                .findAll(xml)
                .map { unescapeXml(it.groupValues[1].trim()) }
                .toList()

        private fun unescapeXml(text: String): String =
            ENTITY_REGEX.replace(text) { match ->
                when (val entity = match.groupValues[1]) {
                    "amp" -> "&"
                    "lt" -> "<"
                    "gt" -> ">"
                    "quot" -> "\""
                    "apos" -> "'"
                    else -> decodeNumericEntity(entity) ?: match.value
                }
            }

        private fun decodeNumericEntity(entity: String): String? {
            val codePoint =
                if (entity.startsWith("#x")) {
                    entity.substring(2).toIntOrNull(HEX_RADIX)
                } else {
                    entity.substring(1).toIntOrNull(DECIMAL_RADIX)
                } ?: return null
            if (codePoint !in 0..MAX_CODE_POINT || codePoint in SURROGATE_HIGH_START..SURROGATE_END) return null
            return if (codePoint <= BMP_MAX) {
                codePoint.toChar().toString()
            } else {
                val adjusted = codePoint - SUPPLEMENTARY_OFFSET
                val high = (SURROGATE_HIGH_START + (adjusted shr SURROGATE_SHIFT)).toChar()
                val low = (SURROGATE_LOW_START + (adjusted and SURROGATE_MASK)).toChar()
                charArrayOf(high, low).concatToString()
            }
        }
    }
}
