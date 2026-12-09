package app.tandemforactual.api.client

import io.ktor.client.HttpClient
import io.ktor.client.HttpClientConfig
import io.ktor.client.engine.okhttp.OkHttp
import java.net.Socket
import java.security.KeyStore
import java.security.cert.CertificateException
import java.security.cert.X509Certificate
import javax.net.ssl.HttpsURLConnection
import javax.net.ssl.SSLContext
import javax.net.ssl.SSLEngine
import javax.net.ssl.SSLSocket
import javax.net.ssl.TrustManagerFactory
import javax.net.ssl.X509ExtendedTrustManager
import okhttp3.OkHttpClient

internal actual fun platformHttpClient(block: HttpClientConfig<*>.() -> Unit): HttpClient =
    HttpClient(OkHttp) {
        engine {
            config { trustPinnedCertificates() }
            addInterceptor(PostQuantumTransport.interceptor)
        }
        block()
    }

/** Android's own trust, plus any certificate the user trusted for the host it's presented by. */
internal fun OkHttpClient.Builder.trustPinnedCertificates(): OkHttpClient.Builder {
    val trustManager = PinnedCertificateTrustManager(systemTrustManager())
    val context = SSLContext.getInstance("TLS").apply { init(null, arrayOf(trustManager), null) }
    val platformVerifier = HttpsURLConnection.getDefaultHostnameVerifier()
    return sslSocketFactory(context.socketFactory, trustManager).hostnameVerifier { host, session ->
        platformVerifier.verify(host, session) ||
            session.peerCertificates.firstOrNull()?.let { TrustedCertificates.trusts(host, certificateFingerprint(it.encoded)) } == true
    }
}

internal fun systemTrustManager(): X509ExtendedTrustManager {
    val factory = TrustManagerFactory.getInstance(TrustManagerFactory.getDefaultAlgorithm())
    factory.init(null as KeyStore?)
    return factory.trustManagers.filterIsInstance<X509ExtendedTrustManager>().first()
}

/** Checks a server with [system] first; a certificate it refuses passes only when trusted for the host presenting it. */
internal class PinnedCertificateTrustManager(
    private val system: X509ExtendedTrustManager,
) : X509ExtendedTrustManager() {
    override fun checkServerTrusted(
        chain: Array<X509Certificate>,
        authType: String,
        socket: Socket,
    ) = check(chain, (socket as? SSLSocket)?.handshakeSession?.peerHost) { system.checkServerTrusted(chain, authType, socket) }

    override fun checkServerTrusted(
        chain: Array<X509Certificate>,
        authType: String,
        engine: SSLEngine,
    ) = check(chain, engine.peerHost) { system.checkServerTrusted(chain, authType, engine) }

    override fun checkServerTrusted(
        chain: Array<X509Certificate>,
        authType: String,
    ) = check(chain, null) { system.checkServerTrusted(chain, authType) }

    override fun checkClientTrusted(
        chain: Array<X509Certificate>,
        authType: String,
        socket: Socket,
    ) = system.checkClientTrusted(chain, authType, socket)

    override fun checkClientTrusted(
        chain: Array<X509Certificate>,
        authType: String,
        engine: SSLEngine,
    ) = system.checkClientTrusted(chain, authType, engine)

    override fun checkClientTrusted(
        chain: Array<X509Certificate>,
        authType: String,
    ) = system.checkClientTrusted(chain, authType)

    override fun getAcceptedIssuers(): Array<X509Certificate> = system.acceptedIssuers

    private inline fun check(
        chain: Array<X509Certificate>,
        host: String?,
        verify: () -> Unit,
    ) {
        try {
            verify()
        } catch (refused: CertificateException) {
            val leaf = chain.firstOrNull() ?: throw refused
            val presented = PresentedCertificate(host.orEmpty(), certificateFingerprint(leaf.encoded))
            if (host != null && TrustedCertificates.trusts(host, presented.fingerprint)) return
            TrustedCertificates.refused(presented)
            throw refused
        }
    }
}
