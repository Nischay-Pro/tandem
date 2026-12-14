package app.tandemforactual.android

import android.net.http.HeaderBlock
import android.net.http.NetworkException
import android.net.http.UploadDataSink
import android.net.http.UrlResponseInfo
import android.os.Build
import java.io.IOException
import java.nio.ByteBuffer
import java.util.AbstractMap.SimpleEntry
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
    fun onlyTlsHandshakeFailuresAreSentAgainOnOkHttp() {
        assertTrue(isHandshakeFailure(failure("ERR_SSL_PROTOCOL_ERROR", -107)))
        assertTrue(isHandshakeFailure(failure("ERR_SSL_VERSION_OR_CIPHER_MISMATCH", -113)))
        assertTrue(isHandshakeFailure(failure("ERR_CERT_AUTHORITY_INVALID", -202)))
        assertTrue(isHandshakeFailure(IOException("wrapped", failure("ERR_SSL_PROTOCOL_ERROR", -107))))
        assertFalse(isHandshakeFailure(failure("ERR_EMPTY_RESPONSE", -324)))
        assertFalse(isHandshakeFailure(failure("ERR_CONNECTION_REFUSED", -102, NetworkException.ERROR_CONNECTION_REFUSED)))
        assertFalse(isHandshakeFailure(FakeNetworkException(NetworkException.ERROR_OTHER, "Exception in CronetUrlRequest")))
        assertFalse(isHandshakeFailure(IOException("Exception in CronetUrlRequest: InternalErrorCode=-107")))
    }

    @Test
    fun aResponseComesBackFromTheEngineWithItsBodyDecoded() {
        val engine = FakeEngine(info(200, "h2", "Content-Encoding" to "gzip", "Content-Length" to "40", "Content-Type" to "text/plain"))
        engine.chunks += listOf("hel", "lo")
        val response =
            client(engine)
                .newCall(
                    Request
                        .Builder()
                        .url(URL)
                        .header("X-Test", "yes")
                        .build(),
                ).execute()

        assertEquals("hello", response.body.string())
        assertEquals(200, response.code)
        assertEquals(Protocol.HTTP_2, response.protocol)
        assertNull(response.header("Content-Encoding"))
        assertNull(response.header("Content-Length"))
        assertEquals("text/plain", response.header("Content-Type"))
        assertEquals("GET", engine.request?.method)
        assertEquals(URL, engine.request?.url)
        assertTrue("X-Test" to "yes" in engine.request?.headers.orEmpty())
    }

    @Test
    fun aRequestBodyIsUploadedWithItsType() {
        val engine = FakeEngine(info(200, "http/1.1"))
        val body = with(RequestBody) { "payload".toByteArray().toRequestBody(with(MediaType) { "application/x-protobuf".toMediaType() }) }
        client(engine)
            .newCall(
                Request
                    .Builder()
                    .url(URL)
                    .post(body)
                    .build(),
            ).execute()
            .close()

        val sent = engine.request
        assertEquals("POST", sent?.method)
        assertTrue(CONTENT_TYPE_HEADER to "application/x-protobuf" in sent?.headers.orEmpty())
        assertEquals("payload", engine.uploaded)
    }

    @Test
    fun aBodyWithoutATypeIsSentAsBytes() {
        val engine = FakeEngine(info(204, "h3"))
        val body = with(RequestBody) { "payload".toByteArray().toRequestBody() }
        val response =
            client(engine)
                .newCall(
                    Request
                        .Builder()
                        .url(URL)
                        .put(body)
                        .build(),
                ).execute()

        assertTrue(CONTENT_TYPE_HEADER to "application/octet-stream" in engine.request?.headers.orEmpty())
        assertEquals(Protocol.HTTP_3, response.protocol)
    }

    @Test
    fun redirectsGoBackToTheClient() {
        val engine = FakeEngine(info(302, "h2", "Location" to "https://other.example.com/"), redirect = true)
        val response = client(engine).newCall(Request.Builder().url(URL).build()).execute()

        assertEquals(302, response.code)
        assertEquals("https://other.example.com/", response.header("Location"))
        assertTrue(engine.canceled)
    }

    @Test
    fun aFailureBeforeTheResponseIsThrownAsIs() {
        val error = failure("ERR_SSL_PROTOCOL_ERROR", -107)
        val engine = FakeEngine(info(200, "h2"), error = error)

        val thrown = assertThrows(IOException::class.java) { client(engine).newCall(Request.Builder().url(URL).build()).execute() }
        assertSame(error, thrown)
        assertTrue(isHandshakeFailure(thrown))
    }

    @Test
    fun aBodyThatCanBeReadOnlyOnceStaysOnOkHttp() {
        val engine = FakeEngine(info(200, "h2"))
        val body =
            object : RequestBody() {
                override fun contentType() = null

                override fun isOneShot() = true

                override fun writeTo(sink: BufferedSink) {
                    sink.writeUtf8("once")
                }
            }
        val response =
            client(engine)
                .newCall(
                    Request
                        .Builder()
                        .url(URL)
                        .post(body)
                        .build(),
                ).execute()

        assertEquals("okhttp", response.body.string())
        assertNull(engine.request)
    }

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

    private fun failure(
        name: String,
        internalCode: Int,
        code: Int = NetworkException.ERROR_OTHER,
    ) = FakeNetworkException(
        code,
        "Exception in CronetUrlRequest: net::$name, ErrorCode=$code, InternalErrorCode=$internalCode, Retryable=false",
    )

    private fun info(
        status: Int,
        protocol: String,
        vararg headers: Pair<String, String>,
    ): UrlResponseInfo =
        object : UrlResponseInfo() {
            override fun getHeaders(): HeaderBlock = FakeHeaders(headers.toList())

            override fun getHttpStatusCode() = status

            override fun getHttpStatusText() = "Status"

            override fun getNegotiatedProtocol() = protocol

            override fun getReceivedByteCount() = 0L

            override fun getUrl() = URL

            override fun getUrlChain() = listOf(URL)

            override fun wasCached() = false
        }

    private class FakeHeaders(
        private val headers: List<Pair<String, String>>,
    ) : HeaderBlock() {
        override fun getAsList(): List<Map.Entry<String, String>> = headers.map { SimpleEntry(it.first, it.second) }

        override fun getAsMap(): Map<String, List<String>> = headers.groupBy({ it.first }, { it.second })
    }

    private class FakeNetworkException(
        private val code: Int,
        message: String,
    ) : NetworkException(message, null) {
        override fun getErrorCode() = code

        override fun isImmediatelyRetryable() = false
    }

    private class FakeEngine(
        private val info: UrlResponseInfo,
        private val redirect: Boolean = false,
        private val error: NetworkException? = null,
    ) : EngineRequests {
        val chunks = ArrayDeque<String>()
        var request: EngineRequest? = null
        var uploaded: String? = null
        var canceled = false

        override fun start(
            request: EngineRequest,
            events: EngineEvents,
        ): EngineCall {
            this.request = request
            uploaded = request.upload?.let(::readUpload)
            when {
                error != null -> events.onFailed(error)
                redirect -> events.onRedirected(info)
                else -> events.onStarted(info)
            }
            return object : EngineCall {
                override fun read(buffer: ByteBuffer) {
                    val chunk = chunks.removeFirstOrNull()
                    if (chunk == null) {
                        events.onSucceeded()
                    } else {
                        buffer.put(chunk.toByteArray())
                        events.onRead(buffer)
                    }
                }

                override fun cancel() {
                    canceled = true
                }
            }
        }

        private fun readUpload(upload: android.net.http.UploadDataProvider): String {
            val buffer = ByteBuffer.allocate(upload.length.toInt())
            upload.read(FakeSink, buffer)
            return String(buffer.array())
        }
    }

    private object FakeSink : UploadDataSink() {
        override fun onReadSucceeded(finalChunk: Boolean) = Unit

        override fun onReadError(exception: Exception) = Unit

        override fun onRewindSucceeded() = Unit

        override fun onRewindError(exception: Exception) = Unit
    }

    private companion object {
        const val URL = "https://budget.example.com/sync"
        const val CONTENT_TYPE_HEADER = "Content-Type"
    }
}
