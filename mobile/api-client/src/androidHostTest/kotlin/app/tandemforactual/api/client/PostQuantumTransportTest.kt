package app.tandemforactual.api.client

import java.io.IOException
import kotlin.test.AfterTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import okhttp3.Interceptor
import okhttp3.OkHttpClient
import okhttp3.Protocol
import okhttp3.Request
import okhttp3.Response
import okhttp3.ResponseBody

class PostQuantumTransportTest {
    private class HandshakeRefused : IOException("handshake")

    private fun answer(
        chain: Interceptor.Chain,
        body: String,
    ): Response =
        Response
            .Builder()
            .request(chain.request())
            .protocol(Protocol.HTTP_2)
            .code(200)
            .message("OK")
            .body(with(ResponseBody) { body.toResponseBody() })
            .build()

    private val client =
        OkHttpClient
            .Builder()
            .addInterceptor(PostQuantumTransport.interceptor)
            .addInterceptor { answer(it, "standard") }
            .build()

    private fun fetch(url: String): String =
        client
            .newCall(Request.Builder().url(url).build())
            .execute()
            .use { it.body.string() }

    @AfterTest
    fun reset() {
        PostQuantumTransport.reset()
        TrustedCertificates.restore(null)
    }

    @Test
    fun onlyHttpsToAPublicHostWithDeviceTrustUsesCronetOnceItIsReady() {
        assertEquals(NetworkPath.STANDARD, networkPath("https", "budget.example.com", cronetReady = false, handshakeRefused = false))
        assertEquals(NetworkPath.POST_QUANTUM, networkPath("https", "budget.example.com", cronetReady = true, handshakeRefused = false))
        assertEquals(NetworkPath.STANDARD, networkPath("https", "budget.example.com", cronetReady = true, handshakeRefused = true))
        assertEquals(NetworkPath.STANDARD, networkPath("http", "budget.example.com", cronetReady = true, handshakeRefused = false))
        listOf("192.168.1.10", "localhost", "nas", "budget.local", "actual.home.arpa", "fd00::1").forEach {
            assertEquals(NetworkPath.STANDARD, networkPath("https", it, cronetReady = true, handshakeRefused = false), it)
        }
        TrustedCertificates.trust(PresentedCertificate("budget.example.com", "AA:BB"))
        assertEquals(NetworkPath.STANDARD, networkPath("https", "Budget.Example.com", cronetReady = true, handshakeRefused = false))
    }

    @Test
    fun withoutCronetEveryRequestStaysOnOkHttp() {
        assertEquals("standard", fetch("https://budget.example.com/sync"))
        assertEquals(NetworkPath.STANDARD, PostQuantumTransport.pathFor("https://budget.example.com"))
        assertEquals(NetworkPath.STANDARD, PostQuantumTransport.pathFor("not a url"))
        assertEquals(NetworkPath.STANDARD, PostQuantumTransport.pathFor("budget.example.com"))
    }

    @Test
    fun cronetCarriesEligibleRequestsAndTheRestStayOnOkHttp() {
        PostQuantumTransport.use(Interceptor { answer(it, "cronet") }) { false }
        assertEquals("cronet", fetch("https://budget.example.com/sync"))
        assertEquals("standard", fetch("http://budget.example.com/sync"))
        assertEquals("standard", fetch("https://192.168.1.10/sync"))
        assertEquals(NetworkPath.POST_QUANTUM, PostQuantumTransport.pathFor(" https://budget.example.com/ "))
        assertEquals(NetworkPath.STANDARD, PostQuantumTransport.pathFor("https://budget.local"))
        assertEquals(NetworkPath.STANDARD, PostQuantumTransport.pathFor("HTTPS://[fd00::1]:5006"))
        assertEquals(NetworkPath.STANDARD, PostQuantumTransport.pathFor("not a url"))
    }

    @Test
    fun aHandshakeFailureMovesTheHostToOkHttpAndOtherFailuresSurface() {
        val failing =
            Interceptor { chain ->
                if (chain.request().url.host == "refused.example.com") throw HandshakeRefused()
                throw IOException("reset")
            }
        PostQuantumTransport.use(failing) { it is HandshakeRefused }
        assertEquals("standard", fetch("https://refused.example.com/sync"))
        assertEquals(NetworkPath.STANDARD, PostQuantumTransport.pathFor("https://Refused.example.com"))
        assertFailsWith<IOException> { fetch("https://budget.example.com/sync") }
    }
}
