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
private val chromiumVersionPattern = Regex("""^(?:[A-Za-z]+/)?(\d+)\.\d+\.\d+\.\d+""")
private val handshakeOnlyErrors = (CERTIFICATE_ERRORS_FROM..CERTIFICATE_ERRORS_TO).toSet() + SSL_VERSION_OR_CIPHER_MISMATCH
private val possiblyAfterSendErrors = setOf(SSL_PROTOCOL_ERROR, SSL_CLIENT_AUTH_CERT_NEEDED, BAD_SSL_CLIENT_AUTH_CERT)
private val bodilessMethods = setOf("GET", "HEAD")

internal typealias EngineReady =
    (interceptor: Interceptor, isHandshakeFailure: (IOException) -> Boolean, offersPostQuantum: Boolean) -> Unit

/**
 * Builds the system's HttpEngine off the main thread on Android 14 and later and hands [onReady] an interceptor that
 * sends requests through it, a check for failures that are safe to send again, and whether the engine offers
 * post-quantum key exchange. Older versions, and an engine that can't be built, hand nothing over, so requests stay on
 * OkHttp.
 */
internal fun startPlatformHttpEngine(
    context: Context,
    onReady: EngineReady,
) {
    if (hasPlatformHttpEngine() && started.compareAndSet(false, true)) startEngine(context.applicationContext, onReady)
}

@ChecksSdkIntAtLeast(api = Build.VERSION_CODES.UPSIDE_DOWN_CAKE)
internal fun hasPlatformHttpEngine(): Boolean = Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE

@RequiresApi(Build.VERSION_CODES.UPSIDE_DOWN_CAKE)
private fun startEngine(
    context: Context,
    onReady: EngineReady,
) {
    val start =
        Runnable {
            loadEngine { systemEngine(context) to HttpEngine.getVersionString() }.getOrNull()?.let { (engine, version) ->
                onReady(HttpEngineInterceptor(SystemEngineRequests(engine)), ::isHandshakeFailure, offersPostQuantum(version))
            }
        }
    Thread(start, THREAD_NAME).start()
}

/** What [build] returns, or its failure when the system's network library is missing or broken. */
internal fun <T : Any> loadEngine(build: () -> T): Result<T> =
    try {
        Result.success(build())
    } catch (missing: UnsatisfiedLinkError) {
        Result.failure(missing)
    } catch (broken: IllegalStateException) {
        Result.failure(broken)
    }

/** Whether an engine of [version] offers hybrid post-quantum key exchange by default. */
internal fun offersPostQuantum(version: String): Boolean {
    val major =
        chromiumVersionPattern
            .find(version)
            ?.groupValues
            ?.get(1)
            ?.toIntOrNull() ?: return false
    return major >= FIRST_POST_QUANTUM_CHROMIUM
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

/** A TLS handshake the system HttpEngine couldn't complete before any of the request could have reached the server. */
internal class ResendableHandshakeFailure(
    cause: IOException,
) : IOException(cause.message, cause)

internal fun isHandshakeFailure(error: IOException): Boolean = error is ResendableHandshakeFailure

/**
 * Whether [error] is a failed TLS handshake that is safe to send again with [method]. Errors that can also come after
 * the request left count only for GET and HEAD, or while a non-empty body is still waiting to be read.
 */
@RequiresApi(Build.VERSION_CODES.UPSIDE_DOWN_CAKE)
internal fun isResendable(
    error: HttpException,
    method: String,
    bodyPending: Boolean,
): Boolean {
    val code = (error as? NetworkException)?.takeIf { it.errorCode == NetworkException.ERROR_OTHER }?.let(::internalErrorCode)
    return code in handshakeOnlyErrors || (code in possiblyAfterSendErrors && (method in bodilessMethods || bodyPending))
}

@RequiresApi(Build.VERSION_CODES.UPSIDE_DOWN_CAKE)
private fun internalErrorCode(error: NetworkException): Int? =
    internalErrorCodePattern
        .find(error.message.orEmpty())
        ?.groupValues
        ?.get(1)
        ?.toIntOrNull()

private const val THREAD_NAME = "tandem-http-engine"
private const val FIRST_POST_QUANTUM_CHROMIUM = 133
private const val CERTIFICATE_ERRORS_FROM = -299
private const val CERTIFICATE_ERRORS_TO = -200
private const val SSL_PROTOCOL_ERROR = -107
private const val SSL_CLIENT_AUTH_CERT_NEEDED = -110
private const val SSL_VERSION_OR_CIPHER_MISMATCH = -113
private const val BAD_SSL_CLIENT_AUTH_CERT = -117
