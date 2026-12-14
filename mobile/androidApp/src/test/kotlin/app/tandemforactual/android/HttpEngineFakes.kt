package app.tandemforactual.android

import android.net.http.HeaderBlock
import android.net.http.NetworkException
import android.net.http.UploadDataProvider
import android.net.http.UploadDataSink
import android.net.http.UrlResponseInfo
import java.nio.ByteBuffer
import java.util.AbstractMap.SimpleEntry
import kotlin.concurrent.thread

internal const val ENGINE_TEST_URL = "https://budget.example.com/sync"

internal fun engineFailure(
    name: String,
    internalCode: Int,
    code: Int = NetworkException.ERROR_OTHER,
): NetworkException =
    FakeNetworkException(
        code,
        "Exception in CronetUrlRequest: net::$name, ErrorCode=$code, InternalErrorCode=$internalCode, Retryable=false",
    )

internal fun responseInfo(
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

        override fun getUrl() = ENGINE_TEST_URL

        override fun getUrlChain() = listOf(ENGINE_TEST_URL)

        override fun wasCached() = false
    }

internal class FakeNetworkException(
    private val code: Int,
    message: String,
) : NetworkException(message, null) {
    override fun getErrorCode() = code

    override fun isImmediatelyRetryable() = false
}

private class FakeHeaders(
    private val headers: List<Pair<String, String>>,
) : HeaderBlock() {
    override fun getAsList(): List<Map.Entry<String, String>> = headers.map { SimpleEntry(it.first, it.second) }

    override fun getAsMap(): Map<String, List<String>> = headers.groupBy({ it.first }, { it.second })
}

/** How the fake engine answers once a request starts. */
internal enum class FakeStart { RESPONSE, REDIRECT, FAIL, SILENT }

/**
 * An engine that answers from [info]; failures and reads that fail arrive later, from another thread. Like the real
 * engine, it never reads an empty body.
 */
internal class FakeEngine(
    private val info: UrlResponseInfo,
    private val start: FakeStart = FakeStart.RESPONSE,
    private val error: NetworkException = engineFailure("ERR_FAILED", -2),
    private val failReads: Boolean = false,
) : EngineRequests {
    val chunks = ArrayDeque<String>()

    @Volatile
    var request: EngineRequest? = null

    @Volatile
    var uploaded: String? = null

    @Volatile
    var canceled = false

    override fun start(
        request: EngineRequest,
        events: EngineEvents,
    ): EngineCall {
        this.request = request
        uploaded = request.upload?.let(::readUpload)
        when (start) {
            FakeStart.RESPONSE -> events.onStarted(info)
            FakeStart.REDIRECT -> events.onRedirected(info)
            FakeStart.FAIL -> later { events.onFailed(error) }
            FakeStart.SILENT -> Unit
        }
        return object : EngineCall {
            override fun read(buffer: ByteBuffer) {
                val chunk = chunks.removeFirstOrNull()
                when {
                    failReads -> later { events.onFailed(error) }
                    chunk == null -> events.onSucceeded()
                    else -> events.onRead(buffer.put(chunk.toByteArray()))
                }
            }

            override fun cancel() {
                canceled = true
            }
        }
    }

    private fun later(block: () -> Unit) {
        thread {
            Thread.sleep(DELAY_MILLIS)
            block()
        }
    }

    private fun readUpload(upload: UploadDataProvider): String {
        if (upload.length == 0L) return ""
        val buffer = ByteBuffer.allocate(upload.length.toInt())
        upload.read(FakeSink, buffer)
        return String(buffer.array())
    }

    private object FakeSink : UploadDataSink() {
        override fun onReadSucceeded(finalChunk: Boolean) = Unit

        override fun onReadError(exception: Exception) = Unit

        override fun onRewindSucceeded() = Unit

        override fun onRewindError(exception: Exception) = Unit
    }

    private companion object {
        const val DELAY_MILLIS = 20L
    }
}
