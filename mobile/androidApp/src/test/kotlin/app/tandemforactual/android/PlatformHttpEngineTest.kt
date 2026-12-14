package app.tandemforactual.android

import android.net.http.NetworkException
import android.os.Build
import java.io.IOException
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.util.ReflectionHelpers

@RunWith(RobolectricTestRunner::class)
class PlatformHttpEngineTest {
    @Test
    fun theSystemEngineIsUsedFromAndroid14() {
        val sdk = Build.VERSION.SDK_INT
        try {
            ReflectionHelpers.setStaticField(Build.VERSION::class.java, "SDK_INT", Build.VERSION_CODES.TIRAMISU)
            assertFalse(hasPlatformHttpEngine())
            ReflectionHelpers.setStaticField(Build.VERSION::class.java, "SDK_INT", Build.VERSION_CODES.UPSIDE_DOWN_CAKE)
            assertTrue(hasPlatformHttpEngine())
        } finally {
            ReflectionHelpers.setStaticField(Build.VERSION::class.java, "SDK_INT", sdk)
        }
    }

    @Test
    fun onlyChromium133AndLaterOffersPostQuantumKeyExchange() {
        assertTrue(offersPostQuantum("133.0.6876.3"))
        assertTrue(offersPostQuantum("136.0.7078.0"))
        assertTrue(offersPostQuantum("Cronet/141.0.7340.3@abcdef12"))
        assertFalse(offersPostQuantum("132.0.6834.0"))
        assertFalse(offersPostQuantum("121.0.6167.71"))
        assertFalse(offersPostQuantum("110.0.5481.154"))
    }

    @Test
    fun aVersionThatCannotBeReadNeverClaimsPostQuantum() {
        listOf("", "unknown", "133", "133.0", "133.0.1", "v.133.0.1.2", "1.2.3.4.133", "99999999999.0.0.0", "-133.0.0.0")
            .forEach { assertFalse(it, offersPostQuantum(it)) }
    }

    @Test
    fun anEngineThatCannotBeBuiltLeavesRequestsOnOkHttp() {
        assertEquals("engine", loadEngine { "engine" }.getOrNull())
        assertNull(loadEngine<String> { throw UnsatisfiedLinkError("no library") }.getOrNull())
        assertNull(loadEngine<String> { throw IllegalStateException("broken") }.getOrNull())
    }

    @Test
    fun handshakeOnlyFailuresAreSentAgainForEveryMethod() {
        listOf(-113, -200, -202, -299).forEach { code ->
            val error = engineFailure("ERR_SSL", code)
            assertTrue("$code", isResendable(error, "GET", bodyPending = false))
            assertTrue("$code", isResendable(error, "POST", bodyPending = false))
        }
    }

    @Test
    fun failuresThatCanFollowTheRequestAreSentAgainOnlyBeforeAnyBodyLeft() {
        listOf(-107, -110, -117).forEach { code ->
            val error = engineFailure("ERR_SSL", code)
            assertTrue("$code", isResendable(error, "GET", bodyPending = false))
            assertTrue("$code", isResendable(error, "HEAD", bodyPending = false))
            assertTrue("$code", isResendable(error, "POST", bodyPending = true))
            assertFalse("$code", isResendable(error, "POST", bodyPending = false))
            assertFalse("$code", isResendable(error, "PUT", bodyPending = false))
            assertFalse("$code", isResendable(error, "MOVE", bodyPending = false))
        }
    }

    @Test
    fun otherFailuresAreNeverSentAgain() {
        assertFalse(isResendable(engineFailure("ERR_EMPTY_RESPONSE", -324), "GET", bodyPending = false))
        assertFalse(isResendable(engineFailure("ERR_CONNECTION_REFUSED", -102, NetworkException.ERROR_CONNECTION_REFUSED), "GET", false))
        assertFalse(isResendable(engineFailure("ERR_SSL_PROTOCOL_ERROR", -107, NetworkException.ERROR_CONNECTION_RESET), "GET", false))
        assertFalse(isResendable(FakeNetworkException(NetworkException.ERROR_OTHER, "Exception in CronetUrlRequest"), "GET", false))
        assertFalse(isHandshakeFailure(IOException("Exception in CronetUrlRequest: InternalErrorCode=-107")))
        assertFalse(isHandshakeFailure(engineFailure("ERR_SSL_PROTOCOL_ERROR", -107)))
    }
}
