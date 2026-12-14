package app.tandemforactual.android

import android.net.http.HttpException
import android.net.http.UploadDataProvider
import android.net.http.UploadDataSink
import android.net.http.UrlResponseInfo
import android.os.Build
import androidx.annotation.RequiresApi
import java.io.IOException
import java.io.InterruptedIOException
import java.net.SocketTimeoutException
import java.nio.ByteBuffer
import java.util.concurrent.LinkedBlockingQueue
import java.util.concurrent.TimeUnit
import okhttp3.Headers
import okhttp3.Interceptor
import okhttp3.MediaType
import okhttp3.Protocol
import okhttp3.Request
import okhttp3.Response
import okhttp3.ResponseBody
import okio.Buffer
import okio.BufferedSource
import okio.Source
import okio.Timeout
import okio.buffer

/** One request on the system HttpEngine. */
internal interface EngineCall {
    fun read(buffer: ByteBuffer)

    fun cancel()
}

/** What the system HttpEngine is asked to send. */
internal class EngineRequest(
    val url: String,
    val method: String,
    val headers: List<Pair<String, String>>,
    val upload: UploadDataProvider?,
)

/** What the system HttpEngine reports about one request. */
internal interface EngineEvents {
    fun onStarted(info: UrlResponseInfo)

    fun onRedirected(info: UrlResponseInfo)

    fun onRead(buffer: ByteBuffer)

    fun onSucceeded()

    fun onFailed(error: HttpException)

    fun onCanceled()
}

/** Starts requests on the system HttpEngine, reporting each one's progress to its events. */
internal fun interface EngineRequests {
    fun start(
        request: EngineRequest,
        events: EngineEvents,
    ): EngineCall
}

/**
 * Sends each request through the system HttpEngine and hands back its response without following redirects, so the
 * client above follows them. A request body that can be read only once stays on OkHttp, so a failed handshake can
 * still be sent again there.
 */
@RequiresApi(Build.VERSION_CODES.UPSIDE_DOWN_CAKE)
internal class HttpEngineInterceptor(
    private val requests: EngineRequests,
) : Interceptor {
    override fun intercept(chain: Interceptor.Chain): Response {
        val request = chain.request()
        val body = request.body
        if (body != null && (body.isOneShot() || body.isDuplex())) return chain.proceed(request)
        val headers = request.headers.toMutableList()
        val bytes =
            body?.let {
                if (request.header(CONTENT_TYPE) == null) headers += CONTENT_TYPE to (it.contentType()?.toString() ?: BINARY_MIME_TYPE)
                Buffer().also(it::writeTo).readByteArray()
            }
        val exchange = Exchange(chain, request.method, bodyPending = bytes?.isNotEmpty() == true)
        val upload = bytes?.let { BytesUpload(it, exchange::bodyRead) }
        val call = requests.start(EngineRequest(request.url.toString(), request.method, headers, upload), exchange)
        return exchange.response(request, call)
    }
}

private sealed interface Event {
    class Started(
        val info: UrlResponseInfo,
    ) : Event

    class Redirected(
        val info: UrlResponseInfo,
    ) : Event

    class Read(
        val buffer: ByteBuffer,
    ) : Event

    object Succeeded : Event

    class Failed(
        val error: HttpException,
    ) : Event

    object Canceled : Event
}

@RequiresApi(Build.VERSION_CODES.UPSIDE_DOWN_CAKE)
private class Exchange(
    private val chain: Interceptor.Chain,
    private val method: String,
    bodyPending: Boolean,
) : EngineEvents {
    private val events = LinkedBlockingQueue<Event>()

    @Volatile
    private var lastActivity = System.nanoTime()

    @Volatile
    private var bodyPending = bodyPending

    fun touch() {
        lastActivity = System.nanoTime()
    }

    fun bodyRead() {
        bodyPending = false
        touch()
    }

    fun response(
        request: Request,
        call: EngineCall,
    ): Response =
        when (val event = next(call)) {
            is Event.Started -> {
                okHttpResponse(request, event.info, EngineBody(this, call).buffer())
            }

            is Event.Redirected -> {
                call.cancel()
                okHttpResponse(request, event.info, Buffer())
            }

            is Event.Failed -> {
                throw if (isResendable(event.error, method, bodyPending)) ResendableHandshakeFailure(event.error) else event.error
            }

            else -> {
                throw failure(event)
            }
        }

    fun next(call: EngineCall): Event {
        while (true) {
            val event =
                try {
                    events.poll(POLL_MILLIS, TimeUnit.MILLISECONDS)
                } catch (interrupted: InterruptedException) {
                    Thread.currentThread().interrupt()
                    call.cancel()
                    throw InterruptedIOException(interrupted.message)
                }
            if (event != null) {
                touch()
                return event
            }
            stall()?.let {
                call.cancel()
                throw it
            }
        }
    }

    private fun stall(): IOException? {
        val timeout = chain.readTimeoutMillis()
        return when {
            chain.call().isCanceled() -> {
                IOException(CANCELED)
            }

            timeout > 0 && System.nanoTime() - lastActivity > TimeUnit.MILLISECONDS.toNanos(timeout.toLong()) -> {
                SocketTimeoutException("No answer from the server in $timeout ms")
            }

            else -> {
                null
            }
        }
    }

    override fun onRedirected(info: UrlResponseInfo) {
        events += Event.Redirected(info)
    }

    override fun onStarted(info: UrlResponseInfo) {
        events += Event.Started(info)
    }

    override fun onRead(buffer: ByteBuffer) {
        events += Event.Read(buffer)
    }

    override fun onSucceeded() {
        events += Event.Succeeded
    }

    override fun onFailed(error: HttpException) {
        events += Event.Failed(error)
    }

    override fun onCanceled() {
        events += Event.Canceled
    }
}

@RequiresApi(Build.VERSION_CODES.UPSIDE_DOWN_CAKE)
private fun failure(event: Event): IOException = (event as? Event.Failed)?.error ?: IOException(CANCELED)

@RequiresApi(Build.VERSION_CODES.UPSIDE_DOWN_CAKE)
private class EngineBody(
    private val exchange: Exchange,
    private val call: EngineCall,
) : Source {
    private val buffer = ByteBuffer.allocateDirect(READ_BUFFER_BYTES)
    private var finished = false

    override fun read(
        sink: Buffer,
        byteCount: Long,
    ): Long {
        if (finished) return -1
        buffer.clear()
        buffer.limit(minOf(byteCount, READ_BUFFER_BYTES.toLong()).toInt())
        exchange.touch()
        call.read(buffer)
        return when (val event = exchange.next(call)) {
            is Event.Read -> {
                event.buffer.flip()
                sink.write(event.buffer).toLong()
            }

            is Event.Succeeded -> {
                finished = true
                -1
            }

            else -> {
                finished = true
                throw failure(event)
            }
        }
    }

    override fun timeout(): Timeout = Timeout.NONE

    override fun close() {
        if (finished) return
        finished = true
        call.cancel()
    }
}

@RequiresApi(Build.VERSION_CODES.UPSIDE_DOWN_CAKE)
private class BytesUpload(
    private val bytes: ByteArray,
    private val onRead: () -> Unit,
) : UploadDataProvider() {
    private var position = 0

    override fun getLength(): Long = bytes.size.toLong()

    override fun read(
        sink: UploadDataSink,
        buffer: ByteBuffer,
    ) {
        val count = minOf(buffer.remaining(), bytes.size - position)
        buffer.put(bytes, position, count)
        position += count
        onRead()
        sink.onReadSucceeded(false)
    }

    override fun rewind(sink: UploadDataSink) {
        position = 0
        sink.onRewindSucceeded()
    }
}

@RequiresApi(Build.VERSION_CODES.UPSIDE_DOWN_CAKE)
private fun okHttpResponse(
    request: Request,
    info: UrlResponseInfo,
    body: BufferedSource,
): Response {
    val received = Headers.Builder().apply { info.headers.asList.forEach { addUnsafeNonAscii(it.key, it.value) } }.build()
    val decoded = decodedByEngine(received.values(CONTENT_ENCODING))
    val headers =
        if (decoded) {
            received
                .newBuilder()
                .removeAll(CONTENT_ENCODING)
                .removeAll(CONTENT_LENGTH)
                .build()
        } else {
            received
        }
    val length = headers[CONTENT_LENGTH]?.toLongOrNull() ?: -1
    return Response
        .Builder()
        .request(request)
        .code(info.httpStatusCode)
        .message(info.httpStatusText)
        .protocol(protocol(info.negotiatedProtocol))
        .headers(headers)
        .body(with(ResponseBody) { body.asResponseBody(with(MediaType) { headers[CONTENT_TYPE]?.toMediaTypeOrNull() }, length) })
        .build()
}

private fun decodedByEngine(encodings: List<String>): Boolean {
    val names = encodings.flatMap { it.split(',') }.map { it.trim().lowercase() }.filter { it.isNotEmpty() }
    return names.isNotEmpty() && decodedEncodings.containsAll(names)
}

private val decodedEncodings = setOf("br", "deflate", "gzip", "x-gzip")

private fun protocol(negotiated: String): Protocol =
    when {
        negotiated.startsWith("h3") || "quic" in negotiated -> Protocol.HTTP_3
        negotiated == "h2" -> Protocol.HTTP_2
        negotiated == "http/1.0" -> Protocol.HTTP_1_0
        else -> Protocol.HTTP_1_1
    }

private const val CONTENT_TYPE = "Content-Type"
private const val CONTENT_LENGTH = "Content-Length"
private const val CONTENT_ENCODING = "Content-Encoding"
private const val CANCELED = "Canceled"
private const val POLL_MILLIS = 100L
private const val READ_BUFFER_BYTES = 32 * 1024
