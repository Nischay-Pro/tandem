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
            if (!created.status.isSuccess()) fail(created, WebDavProblem.CREATE_FOLDER)
        } else if (!found.status.isSuccess()) {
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
    ) = upload(name, bytes)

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
        if (!response.status.isSuccess()) fail(response, WebDavProblem.LIST_FOLDER)
        val own = Url(folder).encodedPath.trimEnd('/').decodeURLPart()
        return hrefs(response.bodyAsText())
            .map {
                URLBuilder(folder)
                    .takeFrom(it)
                    .build()
                    .encodedPath
                    .trimEnd('/')
            }.filter { it.decodeURLPart() != own }
            .map { it.substringAfterLast('/').decodeURLPart() }
            .filter { it.isNotEmpty() }
            .distinct()
    }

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
        runCatching {
            http.request(url) {
                this.method = method
                header("Authorization", "Basic " + Base64.encode("$username:$password".encodeToByteArray()))
                configure()
            }
        }.getOrElse { error ->
            if (error is kotlin.coroutines.cancellation.CancellationException || error !is Exception) throw error
            throw WebDavException(null, WebDavProblem.UNREACHABLE)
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

        private fun hrefs(xml: String): List<String> =
            Regex("<(?:[A-Za-z0-9]+:)?href>([^<]*)</(?:[A-Za-z0-9]+:)?href>", RegexOption.IGNORE_CASE)
                .findAll(xml)
                .map {
                    it.groupValues[1].trim()
                }.toList()
    }
}
