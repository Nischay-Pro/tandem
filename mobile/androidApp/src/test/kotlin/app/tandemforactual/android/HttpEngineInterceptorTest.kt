package app.tandemforactual.android

import java.io.IOException
import java.io.InterruptedIOException
import java.net.SocketTimeoutException
import java.util.concurrent.TimeUnit
import kotlin.concurrent.thread
import okhttp3.Interceptor
import okhttp3.MediaType
import okhttp3.OkHttpClient
import okhttp3.Protocol
import okhttp3.Request
import okhttp3.RequestBody
import okhttp3.Response
import okhttp3.ResponseBody
import okio.BufferedSink
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertSame
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

@RunWith(RobolectricTestRunner::class)
class HttpEngineInterceptorTest {
    @Test
    fun aResponseComesBackFromTheEngineWithItsBodyDecoded() {
        val engine =
            FakeEngine(
                responseInfo(
                    200,
                    "h2",
                    "Content-Encoding" to "gzip",
                    "Content-Length" to "40",
                    CONTENT_TYPE_HEADER to "text/plain",
                ),
            )
        engine.chunks += listOf("hel", "lo")
        val response = client(engine).newCall(get().newBuilder().header("X-Test", "yes").build()).execute()

        assertEquals("hello", response.body.string())
        assertEquals(200, response.code)
        assertEquals(Protocol.HTTP_2, response.protocol)
        assertNull(response.header("Content-Encoding"))
        assertNull(response.header("Content-Length"))
        assertEquals("text/plain", response.header(CONTENT_TYPE_HEADER))
        assertEquals("GET", engine.request?.method)
        assertEquals(ENGINE_TEST_URL, engine.request?.url)
        assertTrue("X-Test" to "yes" in engine.request?.headers.orEmpty())
    }

    @Test
    fun aRequestBodyIsUploadedWithItsType() {
        val engine = FakeEngine(responseInfo(200, "http/1.1"))
        val body = with(RequestBody) { "payload".toByteArray().toRequestBody(with(MediaType) { "application/x-protobuf".toMediaType() }) }
        client(engine).newCall(post(body)).execute().close()

        assertEquals("POST", engine.request?.method)
        assertTrue(CONTENT_TYPE_HEADER to "application/x-protobuf" in engine.request?.headers.orEmpty())
        assertEquals("payload", engine.uploaded)
    }

    @Test
    fun aBodyWithoutATypeIsSentAsBytes() {
        val engine = FakeEngine(responseInfo(204, "h3"))
        val body = with(RequestBody) { "payload".toByteArray().toRequestBody() }
        val response = client(engine).newCall(post(body)).execute()

        assertTrue(CONTENT_TYPE_HEADER to BINARY_MIME_TYPE in engine.request?.headers.orEmpty())
        assertEquals(Protocol.HTTP_3, response.protocol)
        response.close()
    }

    @Test
    fun redirectsGoBackToTheClient() {
        val engine = FakeEngine(responseInfo(302, "h2", "Location" to "https://other.example.com/"), FakeStart.REDIRECT)
        val response = client(engine).newCall(get()).execute()

        assertEquals(302, response.code)
        assertEquals("https://other.example.com/", response.header("Location"))
        assertTrue(engine.canceled)
    }

    @Test
    fun aHandshakeFailureWithoutABodyCanBeSentAgain() {
        val error = engineFailure("ERR_SSL_PROTOCOL_ERROR", -107)
        val engine = FakeEngine(responseInfo(200, "h2"), FakeStart.FAIL, error)

        val thrown = assertThrows(IOException::class.java) { client(engine).newCall(get()).execute() }
        assertTrue(thrown is ResendableHandshakeFailure)
        assertSame(error, thrown.cause)
        assertTrue(isHandshakeFailure(thrown))
    }

    @Test
    fun aFailureAfterTheBodyWasReadIsNeverSentAgain() {
        val error = engineFailure("ERR_SSL_PROTOCOL_ERROR", -107)
        val engine = FakeEngine(responseInfo(200, "h2"), FakeStart.FAIL, error)
        val body = with(RequestBody) { "payload".toByteArray().toRequestBody() }

        val thrown = assertThrows(IOException::class.java) { client(engine).newCall(post(body)).execute() }
        assertSame(error, thrown)
        assertFalse(isHandshakeFailure(thrown))
    }

    @Test
    fun aFailureAfterAnEmptyBodyIsNeverSentAgain() {
        val error = engineFailure("ERR_SSL_PROTOCOL_ERROR", -107)
        val engine = FakeEngine(responseInfo(200, "h2"), FakeStart.FAIL, error)
        val body = with(RequestBody) { ByteArray(0).toRequestBody() }

        val thrown = assertThrows(IOException::class.java) { client(engine).newCall(post(body)).execute() }
        assertSame(error, thrown)
        assertFalse(isHandshakeFailure(thrown))
    }

    @Test
    fun aFailureOfARequestWithoutABodyIsNeverSentAgainUnlessItOnlyReads() {
        val error = engineFailure("ERR_SSL_PROTOCOL_ERROR", -107)
        val engine = FakeEngine(responseInfo(200, "h2"), FakeStart.FAIL, error)
        val move =
            Request
                .Builder()
                .url(ENGINE_TEST_URL)
                .method("MOVE", null)
                .header("Destination", "https://budget.example.com/renamed")
                .build()

        val thrown = assertThrows(IOException::class.java) { client(engine).newCall(move).execute() }
        assertSame(error, thrown)
        assertFalse(isHandshakeFailure(thrown))
        assertNull(engine.request?.upload)
    }

    @Test
    fun aCertificateFailureCanBeSentAgainEvenAfterTheBody() {
        val engine = FakeEngine(responseInfo(200, "h2"), FakeStart.FAIL, engineFailure("ERR_CERT_AUTHORITY_INVALID", -202))
        val body = with(RequestBody) { "payload".toByteArray().toRequestBody() }

        val thrown = assertThrows(IOException::class.java) { client(engine).newCall(post(body)).execute() }
        assertTrue(isHandshakeFailure(thrown))
    }

    @Test
    fun aBodyThatCanBeReadOnlyOnceStaysOnOkHttp() {
        val engine = FakeEngine(responseInfo(200, "h2"))
        val body =
            object : RequestBody() {
                override fun contentType() = null

                override fun isOneShot() = true

                override fun writeTo(sink: BufferedSink) {
                    sink.writeUtf8("once")
                }
            }
        val response = client(engine).newCall(post(body)).execute()

        assertEquals("okhttp", response.body.string())
        assertNull(engine.request)
    }

    @Test
    fun aServerThatStaysSilentTimesOut() {
        val engine = FakeEngine(responseInfo(200, "h2"), FakeStart.SILENT)
        val client = client(engine).newBuilder().readTimeout(SHORT_TIMEOUT_MILLIS, TimeUnit.MILLISECONDS).build()

        assertThrows(SocketTimeoutException::class.java) { client.newCall(get()).execute() }
        assertTrue(engine.canceled)
    }

    @Test
    fun cancellingTheCallCancelsTheRequest() {
        val engine = FakeEngine(responseInfo(200, "h2"), FakeStart.SILENT)
        val call = client(engine).newCall(get())
        thread {
            Thread.sleep(WAIT_MILLIS)
            call.cancel()
        }

        assertThrows(IOException::class.java) { call.execute() }
        assertTrue(engine.canceled)
    }

    @Test
    fun closingTheBodyEarlyCancelsTheRequest() {
        val engine = FakeEngine(responseInfo(200, "h2"))
        engine.chunks += "unread"
        client(engine).newCall(get()).execute().close()

        assertTrue(engine.canceled)
    }

    @Test
    fun aFailurePartwayThroughTheBodySurfacesWhileReading() {
        val error = engineFailure("ERR_CONNECTION_RESET", -101, android.net.http.NetworkException.ERROR_CONNECTION_RESET)
        val engine = FakeEngine(responseInfo(200, "h2"), error = error, failReads = true)
        val response = client(engine).newCall(get()).execute()

        val thrown = assertThrows(IOException::class.java) { response.body.string() }
        assertSame(error, thrown)
        assertFalse(isHandshakeFailure(thrown))
    }

    @Test
    fun anInterruptedWaitCancelsTheRequest() {
        val engine = FakeEngine(responseInfo(200, "h2"), FakeStart.SILENT)
        var failure: IOException? = null
        val worker =
            thread {
                try {
                    client(engine).newCall(get()).execute()
                } catch (error: IOException) {
                    failure = error
                }
            }
        Thread.sleep(WAIT_MILLIS)
        worker.interrupt()
        worker.join()

        assertTrue(failure is InterruptedIOException)
        assertTrue(engine.canceled)
    }

    private fun get() = Request.Builder().url(ENGINE_TEST_URL).build()

    private fun post(body: RequestBody) =
        Request
            .Builder()
            .url(ENGINE_TEST_URL)
            .post(body)
            .build()

    private fun client(engine: FakeEngine) =
        OkHttpClient
            .Builder()
            .addInterceptor(HttpEngineInterceptor(engine))
            .addInterceptor(Interceptor { answer(it) })
            .build()

    private fun answer(chain: Interceptor.Chain): Response =
        Response
            .Builder()
            .request(chain.request())
            .protocol(Protocol.HTTP_1_1)
            .code(200)
            .message("OK")
            .body(with(ResponseBody) { "okhttp".toResponseBody() })
            .build()

    private companion object {
        const val CONTENT_TYPE_HEADER = "Content-Type"
        const val SHORT_TIMEOUT_MILLIS = 300L
        const val WAIT_MILLIS = 150L
    }
}
