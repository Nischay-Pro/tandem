package app.tandemforactual.api.client

import io.ktor.client.HttpClient
import io.ktor.client.HttpClientConfig
import io.ktor.client.plugins.HttpTimeout
import io.ktor.client.request.prepareGet
import io.ktor.client.statement.bodyAsChannel
import io.ktor.http.HttpHeaders
import io.ktor.http.HttpStatusCode
import io.ktor.http.URLProtocol
import io.ktor.http.Url
import io.ktor.http.isSuccess
import io.ktor.utils.io.readBuffer
import kotlinx.coroutines.CancellationException
import kotlinx.io.readByteArray

enum class BankIconFormat {
    ICO,
    PNG,
    JPEG,
    WEBP,
}

class BankIcon(
    val bytes: ByteArray,
    val format: BankIconFormat,
)

/**
 * Finds a bank's icon on its own website: `/favicon.ico` first, then the icons its home page declares. Only the bank's
 * domain is ever sent, over HTTPS, with every redirect checked, small size limits and short timeouts.
 */
class BankIconFetcher private constructor(
    private val http: HttpClient,
    @Suppress("UNUSED_PARAMETER") configured: Unit,
) : AutoCloseable {
    constructor(http: HttpClient) : this(http.config { limits() }, Unit)

    override fun close() = http.close()

    /** The icon for [domain], or null when the site has none Tandem can use; throws when the site can't be reached. */
    suspend fun fetch(domain: String): BankIcon? {
        val host = bankIconHost(domain) ?: return null
        return iconAt(Url("https://$host/favicon.ico")) ?: declaredIcon(Url("https://$host/"))
    }

    private suspend fun declaredIcon(origin: Url): BankIcon? {
        val (page, html) = download(origin, MAX_PAGE_BYTES) ?: return null
        return declaredIcons(html.decodeToString(), page)
            .take(MAX_CANDIDATES)
            .firstNotNullOfOrNull { iconAt(it) }
    }

    private suspend fun iconAt(url: Url): BankIcon? {
        val bytes =
            try {
                download(url, MAX_ICON_BYTES)?.second
            } catch (error: CancellationException) {
                throw error
            } catch (_: Exception) {
                null
            } ?: return null
        return bankIconFormat(bytes)?.let { BankIcon(bytes, it) }
    }

    /** The final address and body, following up to a few HTTPS redirects within public hosts. */
    private suspend fun download(
        url: Url,
        limit: Int,
        redirectsLeft: Int = MAX_REDIRECTS,
    ): Pair<Url, ByteArray>? =
        when (val outcome = get(url, limit)) {
            null -> {
                null
            }

            is Fetched.Body -> {
                url to outcome.bytes
            }

            is Fetched.Redirect -> {
                safeUrl(outcome.location, url)?.takeIf { redirectsLeft > 0 }?.let { download(it, limit, redirectsLeft - 1) }
            }
        }

    private suspend fun get(
        url: Url,
        limit: Int,
    ): Fetched? =
        http.prepareGet(url).execute { response ->
            val status = response.status
            val location = response.headers[HttpHeaders.Location]
            when {
                status.value in REDIRECT_STATUSES && location != null -> {
                    Fetched.Redirect(location)
                }

                !status.isSuccess() || status == HttpStatusCode.NoContent -> {
                    null
                }

                (response.headers[HttpHeaders.ContentLength]?.toLongOrNull() ?: 0) > limit -> {
                    null
                }

                else -> {
                    response
                        .bodyAsChannel()
                        .readBuffer(limit + 1L)
                        .readByteArray()
                        .takeIf { it.isNotEmpty() && it.size <= limit }
                        ?.let { Fetched.Body(it) }
                }
            }
        }

    private sealed interface Fetched {
        class Body(
            val bytes: ByteArray,
        ) : Fetched

        class Redirect(
            val location: String,
        ) : Fetched
    }

    companion object {
        const val MAX_ICON_BYTES = 200 * 1024
        const val MAX_PAGE_BYTES = 512 * 1024
        private const val MAX_REDIRECTS = 3
        private const val MAX_CANDIDATES = 4
        private const val TIMEOUT_MILLIS = 10_000L

        /** A fetcher with the platform's default HTTP engine. */
        fun connect() = BankIconFetcher(HttpClient { limits() }, Unit)

        private fun HttpClientConfig<*>.limits() {
            followRedirects = false
            install(HttpTimeout) {
                requestTimeoutMillis = TIMEOUT_MILLIS
                connectTimeoutMillis = TIMEOUT_MILLIS
            }
        }
    }
}

private val REDIRECT_STATUSES = 300..399
private const val MAX_LABEL_LENGTH = 63
private const val HTTPS_PORT = 443
private val HOST_LABEL = Regex("^[a-z0-9]([a-z0-9-]*[a-z0-9])?$")
private val PRIVATE_SUFFIXES = listOf(".local", ".localhost", ".internal", ".lan", ".home", ".arpa")

/** The public host name in a SimpleFIN domain or website address, or null for anything else, IP addresses included. */
fun bankIconHost(domain: String): String? {
    val host =
        domain
            .trim()
            .lowercase()
            .substringAfter("://")
            .substringBefore('/')
            .substringBefore('?')
            .substringBefore('#')
            .removeSuffix(".")
    val labels = host.split('.')
    return host.takeIf {
        labels.size >= 2 &&
            labels.all { label -> label.length <= MAX_LABEL_LENGTH && HOST_LABEL.matches(label) } &&
            labels.last().all { it in 'a'..'z' } &&
            PRIVATE_SUFFIXES.none { suffix -> host.endsWith(suffix) }
    }
}

/** Resolves [reference] against [base], keeping it only when it is an HTTPS address on a public host. */
internal fun safeUrl(
    reference: String,
    base: Url,
): Url? {
    val value = reference.trim().replace("&amp;", "&")
    val absolute =
        when {
            value.isEmpty() -> null
            value.startsWith("//") -> "https:$value"
            value.contains("://") -> value
            value.startsWith("/") -> "https://${base.host}$value"
            value.contains(':') -> null
            else -> "https://${base.host}${base.encodedPath.substringBeforeLast('/')}/$value"
        }
    return absolute?.let { runCatching { Url(it) }.getOrNull() }?.takeIf {
        it.protocol == URLProtocol.HTTPS && it.port == HTTPS_PORT && it.user == null && bankIconHost(it.host) == it.host
    }
}

private val LINK_TAG = Regex("<link\\b[^>]*>", RegexOption.IGNORE_CASE)

/** Icon addresses a home page declares, the large touch icons first, then the biggest of the rest. */
internal fun declaredIcons(
    html: String,
    page: Url,
): List<Url> =
    LINK_TAG
        .findAll(html)
        .mapNotNull { tag ->
            val rel = attribute(tag.value, "rel")?.lowercase()?.split(' ')?.filter { it.isNotBlank() } ?: return@mapNotNull null
            val touch = rel.any { it.startsWith("apple-touch-icon") }
            if (!touch && "icon" !in rel) return@mapNotNull null
            val url = attribute(tag.value, "href")?.let { safeUrl(it, page) } ?: return@mapNotNull null
            val size =
                attribute(tag.value, "sizes")
                    ?.split(' ')
                    ?.maxOfOrNull { it.lowercase().substringBefore('x').toIntOrNull() ?: 0 } ?: 0
            Triple(url, touch, size)
        }.sortedWith(compareByDescending<Triple<Url, Boolean, Int>> { it.second }.thenByDescending { it.third })
        .map { it.first }
        .distinct()
        .toList()

private fun attribute(
    tag: String,
    name: String,
): String? {
    val match =
        Regex("""\s$name\s*=\s*("([^"]*)"|'([^']*)'|([^\s>]+))""", RegexOption.IGNORE_CASE).find(tag) ?: return null
    return match.groupValues
        .drop(2)
        .firstOrNull { it.isNotEmpty() }
        .orEmpty()
}

/** The image format from the file's first bytes, or null when it isn't an icon Tandem can show safely. */
internal fun bankIconFormat(bytes: ByteArray): BankIconFormat? {
    fun startsWith(prefix: IntArray) = bytes.size >= prefix.size && prefix.indices.all { bytes[it] == prefix[it].toByte() }
    return when {
        startsWith(ICO_SIGNATURE) -> BankIconFormat.ICO
        startsWith(PNG_SIGNATURE) -> BankIconFormat.PNG
        startsWith(JPEG_SIGNATURE) -> BankIconFormat.JPEG
        isWebp(bytes) -> BankIconFormat.WEBP
        else -> null
    }
}

private val ICO_SIGNATURE = intArrayOf(0, 0, 1, 0)
private val PNG_SIGNATURE = intArrayOf(0x89, 0x50, 0x4E, 0x47, 0x0D, 0x0A, 0x1A, 0x0A)
private val JPEG_SIGNATURE = intArrayOf(0xFF, 0xD8, 0xFF)
private const val RIFF_TAG_END = 4
private const val WEBP_TAG_START = 8
private const val WEBP_TAG_END = 12

private fun isWebp(bytes: ByteArray) =
    bytes.size >= WEBP_TAG_END &&
        bytes.decodeToString(0, RIFF_TAG_END) == "RIFF" &&
        bytes.decodeToString(WEBP_TAG_START, WEBP_TAG_END) == "WEBP"
