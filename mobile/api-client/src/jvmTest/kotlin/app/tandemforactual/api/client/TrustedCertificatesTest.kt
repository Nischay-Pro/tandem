package app.tandemforactual.api.client

import kotlin.test.AfterTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertFalse
import kotlin.test.assertTrue
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.async
import kotlinx.coroutines.runBlocking
import kotlinx.io.IOException

class TrustedCertificatesTest {
    private val home = PresentedCertificate("Budget.Home", "AA:BB")

    @AfterTest
    fun forgetTrust() = TrustedCertificates.restore(null)

    @Test
    fun trustIsPerHostAndKeptAsLines() {
        TrustedCertificates.trust(home)
        TrustedCertificates.trust(PresentedCertificate("budget.home", "CC:DD"))
        assertTrue(TrustedCertificates.trusts("BUDGET.home", "AA:BB"))
        assertFalse(TrustedCertificates.trusts("other.home", "AA:BB"))
        assertTrue(TrustedCertificates.hasTrusted("budget.HOME"))
        assertFalse(TrustedCertificates.hasTrusted("other.home"))
        val saved = TrustedCertificates.encode()
        assertEquals("budget.home=AA:BB\nbudget.home=CC:DD", saved)
        TrustedCertificates.forget("budget.home")
        assertFalse(TrustedCertificates.trusts("budget.home", "AA:BB"))
        TrustedCertificates.restore(listOf(saved, "not a line", "=EE", "host=", "").joinToString("\n"))
        assertEquals(saved, TrustedCertificates.encode())
        TrustedCertificates.restoreFrom(emptyMap())
        assertEquals("", TrustedCertificates.encode())
        TrustedCertificates.restoreFrom(mapOf(TrustedCertificates.PREFERENCE_KEY to saved))
        assertEquals(saved, TrustedCertificates.encode())
        assertEquals("BA:78:16:BF", certificateFingerprint("abc".encodeToByteArray()).take(11))
    }

    @Test
    fun concurrentTrustsAndRefusalsAreAllKept() {
        val threads =
            (0 until 8).map { thread ->
                Thread {
                    repeat(200) {
                        TrustedCertificates.trust(PresentedCertificate("race.home", "$thread:$it"))
                        TrustedCertificates.refused(PresentedCertificate("race.home", "$thread:$it"))
                    }
                }.apply { start() }
            }
        threads.forEach(Thread::join)
        assertEquals(1600, TrustedCertificates.encode().lines().size)
        assertTrue(TrustedCertificates.refusalsFor("race.home") >= 1600)
    }

    @Test
    fun aRefusedCertificateDuringACallIsReportedAsUntrusted(): Unit =
        runBlocking {
            fun failing(error: Exception): suspend () -> Unit =
                {
                    TrustedCertificates.refused(home)
                    throw error
                }
            assertEquals(
                "certificate_untrusted",
                assertFailsWith<TandemApiException> { callActual(home.host, failing(IOException("tls"))) }.errorCode,
            )
            assertEquals(home, TrustedCertificates.lastRefused)
            assertEquals(
                "certificate_untrusted",
                assertFailsWith<TandemApiException> { callActual(home.host, failing(IllegalStateException())) }.errorCode,
            )
            assertEquals(
                "address_unreachable",
                assertFailsWith<TandemApiException> { callActual(home.host) { throw IOException("down") } }.errorCode,
            )
            assertEquals(
                "unexpected_error",
                assertFailsWith<TandemApiException> { callActual(home.host) { throw IllegalStateException() } }.errorCode,
            )
            assertEquals(
                "address_unreachable",
                assertFailsWith<TandemApiException> { callActual { throw IOException("down") } }.errorCode,
            )
            assertEquals(
                "unexpected_error",
                assertFailsWith<TandemApiException> { callActual { throw IllegalStateException() } }.errorCode,
            )
        }

    @Test
    fun aConcurrentCertificateRefusalForAnotherHostDoesNotChangeTheCallError(): Unit =
        runBlocking {
            val started = CompletableDeferred<Unit>()
            val continueCall = CompletableDeferred<Unit>()
            val call =
                async {
                    assertFailsWith<TandemApiException> {
                        callActual(home.host) {
                            started.complete(Unit)
                            continueCall.await()
                            throw IOException("unrelated network failure")
                        }
                    }
                }

            started.await()
            TrustedCertificates.refused(PresentedCertificate("another.home", "CC:DD"))
            continueCall.complete(Unit)

            assertEquals("address_unreachable", call.await().errorCode)
        }

    @Test
    fun aClientWithoutAServerUrlKeepsAnUnrelatedFailureAsUnreachable(): Unit =
        runBlocking {
            val client = TandemApiClient()
            try {
                val error =
                    assertFailsWith<TandemApiException> {
                        client.call { throw IOException("down") }
                    }
                assertEquals("address_unreachable", error.errorCode)

                val invalidUrlError =
                    assertFailsWith<TandemApiException> {
                        client.call("http://budget.example") { throw IOException("down") }
                    }
                assertEquals("address_unreachable", invalidUrlError.errorCode)
            } finally {
                client.close()
            }
        }
}
