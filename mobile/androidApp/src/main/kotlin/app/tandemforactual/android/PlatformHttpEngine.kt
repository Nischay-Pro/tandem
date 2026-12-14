package app.tandemforactual.android

import android.content.Context
import android.net.http.HttpEngine
import android.net.http.HttpException
import android.net.http.NetworkException
import android.net.http.UrlRequest
import android.net.http.UrlResponseInfo
import android.os.Build
import androidx.annotation.ChecksSdkIntAtLeast
import androidx.annotation.RequiresApi
import java.io.IOException
import java.nio.ByteBuffer
import java.util.concurrent.Executor
import java.util.concurrent.atomic.AtomicBoolean
import okhttp3.Interceptor
import okhttp3.OkHttp

private val started = AtomicBoolean(false)
private val inline = Executor(Runnable::run)
private val internalErrorCodePattern = Regex("""InternalErrorCode=(-?\d+)""")
private val handshakeErrors =
    (CERTIFICATE_ERRORS_FROM..CERTIFICATE_ERRORS_TO).toSet() +
        setOf(SSL_PROTOCOL_ERROR, SSL_CLIENT_AUTH_CERT_NEEDED, SSL_VERSION_OR_CIPHER_MISMATCH, BAD_SSL_CLIENT_AUTH_CERT)

/**
 * Builds the system's HttpEngine off the main thread on Android 14 and later and hands [onReady] an interceptor that
 * sends requests through it, with a check for failures that happened before any request byte left. Older versions hand
 * nothing over, so requests stay on OkHttp.
 */
fun startPlatformHttpEngine(
    context: Context,
    onReady: (interceptor: Interceptor, isHandshakeFailure: (IOException) -> Boolean) -> Unit,
) {
    if (hasPlatformHttpEngine() && started.compareAndSet(false, true)) startEngine(context.applicationContext, onReady)
}

@ChecksSdkIntAtLeast(api = Build.VERSION_CODES.UPSIDE_DOWN_CAKE)
internal fun hasPlatformHttpEngine(): Boolean = Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE

@RequiresApi(Build.VERSION_CODES.UPSIDE_DOWN_CAKE)
private fun startEngine(
    context: Context,
    onReady: (interceptor: Interceptor, isHandshakeFailure: (IOException) -> Boolean) -> Unit,
) {
    Thread({ onReady(HttpEngineInterceptor(SystemEngineRequests(systemEngine(context))), ::isHandshakeFailure) }, THREAD_NAME).start()
}

@RequiresApi(Build.VERSION_CODES.UPSIDE_DOWN_CAKE)
private fun systemEngine(context: Context): HttpEngine =
    HttpEngine
        .Builder(context)
        .setEnableHttp2(true)
        .setEnableQuic(true)
        .setEnableBrotli(true)
        .setUserAgent("okhttp/${OkHttp.VERSION}")
        .build()

@RequiresApi(Build.VERSION_CODES.UPSIDE_DOWN_CAKE)
private class SystemEngineRequests(
    private val engine: HttpEngine,
) : EngineRequests {
    override fun start(
        request: EngineRequest,
        events: EngineEvents,
    ): EngineCall {
        val builder =
            engine
                .newUrlRequestBuilder(request.url, inline, EngineCallback(events))
                .setDirectExecutorAllowed(true)
                .setHttpMethod(request.method)
        request.headers.forEach { (name, value) -> builder.addHeader(name, value) }
        request.upload?.let { builder.setUploadDataProvider(it, inline) }
        val urlRequest = builder.build()
        urlRequest.start()
        return object : EngineCall {
            override fun read(buffer: ByteBuffer) = urlRequest.read(buffer)

            override fun cancel() = urlRequest.cancel()
        }
    }
}

@RequiresApi(Build.VERSION_CODES.UPSIDE_DOWN_CAKE)
private class EngineCallback(
    private val events: EngineEvents,
) : UrlRequest.Callback {
    override fun onRedirectReceived(
        request: UrlRequest,
        info: UrlResponseInfo,
        newLocationUrl: String,
    ) = events.onRedirected(info)

    override fun onResponseStarted(
        request: UrlRequest,
        info: UrlResponseInfo,
    ) = events.onStarted(info)

    override fun onReadCompleted(
        request: UrlRequest,
        info: UrlResponseInfo,
        byteBuffer: ByteBuffer,
    ) = events.onRead(byteBuffer)

    override fun onSucceeded(
        request: UrlRequest,
        info: UrlResponseInfo,
    ) = events.onSucceeded()

    override fun onFailed(
        request: UrlRequest,
        info: UrlResponseInfo?,
        error: HttpException,
    ) = events.onFailed(error)

    override fun onCanceled(
        request: UrlRequest,
        info: UrlResponseInfo?,
    ) = events.onCanceled()
}

/** Whether [error] is a TLS handshake the system HttpEngine couldn't complete, so nothing of the request was sent. */
@RequiresApi(Build.VERSION_CODES.UPSIDE_DOWN_CAKE)
internal fun isHandshakeFailure(error: IOException): Boolean =
    generateSequence<Throwable>(error) { it.cause }
        .take(MAX_CAUSE_DEPTH)
        .filterIsInstance<NetworkException>()
        .any { it.errorCode == NetworkException.ERROR_OTHER && internalErrorCode(it) in handshakeErrors }

private fun internalErrorCode(error: NetworkException): Int? =
    internalErrorCodePattern
        .find(error.message.orEmpty())
        ?.groupValues
        ?.get(1)
        ?.toIntOrNull()

private const val THREAD_NAME = "tandem-http-engine"
private const val MAX_CAUSE_DEPTH = 8
private const val CERTIFICATE_ERRORS_FROM = -299
private const val CERTIFICATE_ERRORS_TO = -200
private const val SSL_PROTOCOL_ERROR = -107
private const val SSL_CLIENT_AUTH_CERT_NEEDED = -110
private const val SSL_VERSION_OR_CIPHER_MISMATCH = -113
private const val BAD_SSL_CLIENT_AUTH_CERT = -117
