package app.tandemforactual.api.client

import io.ktor.client.engine.darwin.DarwinHttpRequestException
import platform.Foundation.NSURLErrorDomain
import platform.Foundation.NSURLErrorTimedOut

internal actual fun isPlatformTimeoutFailure(error: Throwable): Boolean {
    val requestError = error as? DarwinHttpRequestException ?: return false
    val origin = requestError.origin
    return origin.domain == NSURLErrorDomain && origin.code == NSURLErrorTimedOut
}
