package app.tandemforactual.api.client

import java.io.IOException
import java.net.URI
import java.util.concurrent.ConcurrentHashMap
import okhttp3.Interceptor
import okhttp3.Response

/** How requests reach a server: with hybrid post-quantum key exchange, or with standard TLS. */
enum class NetworkPath { POST_QUANTUM, STANDARD }

/**
 * Sends a request through the platform engine only when it's HTTPS to a public host whose certificate the device trusts
 * on its own, and the engine is ready. Anything else, and a host the engine couldn't complete a handshake with, stays
 * on OkHttp.
 */
internal fun networkPath(
    scheme: String,
    host: String,
    engineReady: Boolean,
    handshakeRefused: Boolean,
): NetworkPath =
    when {
        !engineReady || handshakeRefused || scheme != "https" -> NetworkPath.STANDARD
        isLocalNetworkName(host) || TrustedCertificates.hasTrusted(host) -> NetworkPath.STANDARD
        else -> NetworkPath.POST_QUANTUM
    }

private fun isLocalNetworkName(host: String): Boolean {
    val name = host.lowercase().removeSuffix(".")
    return isLocalHttpHost(name) || '.' !in name || name.endsWith(".local") || name.endsWith(".home.arpa")
}

private class Engine(
    val interceptor: Interceptor,
    val isHandshakeFailure: (IOException) -> Boolean,
    val offersPostQuantum: Boolean,
)

/** Routes each request of the platform client through the platform engine when [networkPath] allows it. */
object PostQuantumTransport {
    @Volatile
    private var engine: Engine? = null
    private val refusedHosts = ConcurrentHashMap.newKeySet<String>()

    /**
     * Starts sending eligible requests through [interceptor]; a failure [isHandshakeFailure] accepts is sent again on
     * OkHttp. Those requests count as post-quantum only when [offersPostQuantum] is set.
     */
    fun use(
        interceptor: Interceptor,
        isHandshakeFailure: (IOException) -> Boolean,
        offersPostQuantum: Boolean,
    ) {
        engine = Engine(interceptor, isHandshakeFailure, offersPostQuantum)
    }

    /** The path requests to [serverUrl] take right now, post-quantum only when the engine offers it. */
    fun pathFor(serverUrl: String): NetworkPath {
        val url = runCatching { URI(serverUrl.trim()) }.getOrNull()
        val routed = path(url?.scheme?.lowercase().orEmpty(), url?.host.orEmpty())
        return if (engine?.offersPostQuantum == true) routed else NetworkPath.STANDARD
    }

    internal fun reset() {
        engine = null
        refusedHosts.clear()
    }

    private fun path(
        scheme: String,
        host: String,
    ) = networkPath(scheme, host, engine != null, host.lowercase() in refusedHosts)

    internal val interceptor =
        Interceptor { chain ->
            val url = chain.request().url
            val engine = engine
            if (engine == null || path(url.scheme, url.host) == NetworkPath.STANDARD) return@Interceptor chain.proceed(chain.request())
            sendThrough(engine, chain)
        }

    private fun sendThrough(
        engine: Engine,
        chain: Interceptor.Chain,
    ): Response =
        try {
            engine.interceptor.intercept(chain)
        } catch (failure: IOException) {
            if (!engine.isHandshakeFailure(failure)) throw failure
            val request = chain.request()
            refusedHosts += request.url.host.lowercase()
            chain.proceed(request)
        }
}
