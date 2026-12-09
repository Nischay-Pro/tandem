package app.tandemforactual.api.client

import java.io.IOException
import java.net.URI
import java.util.concurrent.ConcurrentHashMap
import okhttp3.Interceptor
import okhttp3.Response

/** How requests reach a server: through Cronet with hybrid post-quantum key exchange, or through standard TLS. */
enum class NetworkPath { POST_QUANTUM, STANDARD }

/**
 * Sends a request through Cronet only when it's HTTPS to a public host whose certificate the device trusts on its own,
 * and Cronet is ready. Anything else, and a host Cronet couldn't complete a handshake with, stays on OkHttp.
 */
internal fun networkPath(
    scheme: String,
    host: String,
    cronetReady: Boolean,
    handshakeRefused: Boolean,
): NetworkPath =
    when {
        !cronetReady || handshakeRefused || scheme != "https" -> NetworkPath.STANDARD
        isLocalNetworkName(host) || TrustedCertificates.hasTrusted(host) -> NetworkPath.STANDARD
        else -> NetworkPath.POST_QUANTUM
    }

private fun isLocalNetworkName(host: String): Boolean {
    val name = host.lowercase().removeSuffix(".")
    return isLocalHttpHost(name) || '.' !in name || name.endsWith(".local") || name.endsWith(".home.arpa")
}

private class Cronet(
    val interceptor: Interceptor,
    val isHandshakeFailure: (IOException) -> Boolean,
)

/** Routes each request of the platform client through Cronet when [networkPath] allows it. */
object PostQuantumTransport {
    @Volatile
    private var cronet: Cronet? = null
    private val refusedHosts = ConcurrentHashMap.newKeySet<String>()

    /** Starts sending eligible requests through [interceptor]; a failure [isHandshakeFailure] accepts is sent again on OkHttp. */
    fun use(
        interceptor: Interceptor,
        isHandshakeFailure: (IOException) -> Boolean,
    ) {
        cronet = Cronet(interceptor, isHandshakeFailure)
    }

    /** The path requests to [serverUrl] take right now. */
    fun pathFor(serverUrl: String): NetworkPath {
        val url = runCatching { URI(serverUrl.trim()) }.getOrNull()
        return path(url?.scheme?.lowercase().orEmpty(), url?.host.orEmpty())
    }

    internal fun reset() {
        cronet = null
        refusedHosts.clear()
    }

    private fun path(
        scheme: String,
        host: String,
    ) = networkPath(scheme, host, cronet != null, host.lowercase() in refusedHosts)

    internal val interceptor =
        Interceptor { chain ->
            val url = chain.request().url
            val cronet = cronet
            if (cronet == null || path(url.scheme, url.host) == NetworkPath.STANDARD) return@Interceptor chain.proceed(chain.request())
            sendThrough(cronet, chain)
        }

    private fun sendThrough(
        cronet: Cronet,
        chain: Interceptor.Chain,
    ): Response =
        try {
            cronet.interceptor.intercept(chain)
        } catch (failure: IOException) {
            if (!cronet.isHandshakeFailure(failure)) throw failure
            val request = chain.request()
            refusedHosts += request.url.host.lowercase()
            chain.proceed(request)
        }
}
