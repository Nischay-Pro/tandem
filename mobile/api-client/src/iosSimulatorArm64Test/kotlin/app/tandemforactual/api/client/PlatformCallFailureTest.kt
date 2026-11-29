package app.tandemforactual.api.client

import io.ktor.client.engine.darwin.DarwinHttpRequestException
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlinx.coroutines.test.runTest
import platform.Foundation.NSError
import platform.Foundation.NSURLErrorDomain
import platform.Foundation.NSURLErrorTimedOut

class PlatformCallFailureTest {
    @Test
    fun mapsDarwinUrlSessionTimeoutToTheSharedTimeoutError() =
        runTest {
            val timeout = DarwinHttpRequestException(NSError(NSURLErrorDomain, NSURLErrorTimedOut, null))
            val error = assertFailsWith<TandemApiException> { callActual("actual.example") { throw timeout } }
            assertEquals("server_timeout", error.errorCode)
        }

    @Test
    fun keepsOtherDarwinNetworkFailuresAsUnreachable() =
        runTest {
            val failure = DarwinHttpRequestException(NSError(NSURLErrorDomain, 0, null))
            val error = assertFailsWith<TandemApiException> { callActual("actual.example") { throw failure } }
            assertEquals("address_unreachable", error.errorCode)
        }
}
