package app.tandemforactual.api.client

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlinx.coroutines.runBlocking
import kotlinx.io.IOException

class PlatformCallFailuresAndroidTest {
    @Test
    fun aPlatformTimeoutReportedAsIoFailureIsStillATimeout(): Unit =
        runBlocking {
            val error =
                assertFailsWith<TandemApiException> {
                    callActual("actual.example", { true }) { throw IOException("timed out") }
                }

            assertEquals("server_timeout", error.errorCode)
        }

    @Test
    fun aNonTimeoutIoFailureRemainsUnreachable(): Unit =
        runBlocking {
            val error =
                assertFailsWith<TandemApiException> {
                    callActual("actual.example") { throw IOException("offline") }
                }

            assertEquals("address_unreachable", error.errorCode)
        }
}
