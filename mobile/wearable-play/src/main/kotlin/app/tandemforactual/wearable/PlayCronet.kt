package app.tandemforactual.wearable

import android.content.Context
import com.google.android.gms.net.CronetProviderInstaller
import com.google.net.cronet.okhttptransport.CronetInterceptor
import com.google.net.cronet.okhttptransport.RedirectStrategy
import java.io.IOException
import java.util.concurrent.Executor
import java.util.concurrent.atomic.AtomicBoolean
import okhttp3.Interceptor
import okhttp3.OkHttp
import org.chromium.net.CronetEngine
import org.chromium.net.CronetProvider
import org.chromium.net.NetworkException

private val handshakeErrors = (-299..-200).toSet() + setOf(-107, -110, -113, -117)
private val started = AtomicBoolean(false)

/**
 * Loads Cronet from Google Play services off the main thread and hands [onReady] an interceptor that sends requests
 * through it, with a check for failures that happened before any request byte left. Nothing is handed over when Play
 * services or its Cronet is missing, so requests stay on OkHttp.
 */
fun startPlayCronet(
    context: Context,
    onReady: (interceptor: Interceptor, isHandshakeFailure: (IOException) -> Boolean) -> Unit,
) {
    if (!started.compareAndSet(false, true)) return
    val appContext = context.applicationContext
    val background = Executor { Thread(it, "tandem-cronet").start() }
    runCatching {
        CronetProviderInstaller.installProvider(appContext).addOnSuccessListener(background) {
            runCatching { playServicesEngine(appContext) }.getOrNull()?.let { engine ->
                val interceptor =
                    CronetInterceptor
                        .newBuilder(engine)
                        .setRedirectStrategy(RedirectStrategy.withoutRedirects())
                        .build()
                onReady(interceptor, ::isHandshakeFailure)
            }
        }
    }
}

private fun playServicesEngine(context: Context): CronetEngine? =
    CronetProvider
        .getAllProviders(context)
        .firstOrNull { it.name == CronetProviderInstaller.PROVIDER_NAME && it.isEnabled }
        ?.createBuilder()
        ?.enableHttp2(true)
        ?.enableQuic(true)
        ?.enableBrotli(true)
        ?.setUserAgent("okhttp/${OkHttp.VERSION}")
        ?.build()

private fun isHandshakeFailure(error: IOException): Boolean =
    generateSequence<Throwable>(error) { it.cause }
        .take(MAX_CAUSE_DEPTH)
        .filterIsInstance<NetworkException>()
        .any { it.cronetInternalErrorCode in handshakeErrors }

private const val MAX_CAUSE_DEPTH = 8
