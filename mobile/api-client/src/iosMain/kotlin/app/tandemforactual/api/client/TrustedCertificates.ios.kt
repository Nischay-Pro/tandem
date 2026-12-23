package app.tandemforactual.api.client

import io.ktor.client.HttpClient
import io.ktor.client.HttpClientConfig
import io.ktor.client.engine.darwin.Darwin
import kotlinx.cinterop.ByteVar
import kotlinx.cinterop.COpaquePointer
import kotlinx.cinterop.ExperimentalForeignApi
import kotlinx.cinterop.readBytes
import kotlinx.cinterop.reinterpret
import platform.CoreFoundation.CFArrayGetCount
import platform.CoreFoundation.CFArrayGetValueAtIndex
import platform.CoreFoundation.CFDataGetBytePtr
import platform.CoreFoundation.CFDataGetLength
import platform.CoreFoundation.CFRelease
import platform.Foundation.NSURLAuthenticationChallenge
import platform.Foundation.NSURLAuthenticationMethodServerTrust
import platform.Foundation.NSURLCredential
import platform.Foundation.NSURLSessionAuthChallengeDisposition
import platform.Foundation.NSURLSessionAuthChallengePerformDefaultHandling
import platform.Foundation.NSURLSessionAuthChallengeUseCredential
import platform.Foundation.credentialForTrust
import platform.Foundation.serverTrust
import platform.Security.SecCertificateCopyData
import platform.Security.SecTrustCopyCertificateChain
import platform.Security.SecTrustEvaluateWithError
import platform.Security.SecTrustRef

/** Answers hold budgets, so none is kept in iOS's shared cache on disk. */
internal actual fun platformHttpClient(block: HttpClientConfig<*>.() -> Unit): HttpClient =
    HttpClient(Darwin) {
        engine {
            configureSession { URLCache = null }
            handleChallenge { _, _, challenge, completionHandler -> trustPinnedCertificate(challenge, completionHandler) }
        }
        block()
    }

/** iOS's own trust, plus any certificate the user trusted for the host presenting it. */
@OptIn(ExperimentalForeignApi::class)
private fun trustPinnedCertificate(
    challenge: NSURLAuthenticationChallenge,
    completionHandler: (NSURLSessionAuthChallengeDisposition, NSURLCredential?) -> Unit,
) {
    val space = challenge.protectionSpace
    val trust = space.serverTrust
    if (space.authenticationMethod != NSURLAuthenticationMethodServerTrust || trust == null || SecTrustEvaluateWithError(trust, null)) {
        completionHandler(NSURLSessionAuthChallengePerformDefaultHandling, null)
        return
    }
    val fingerprint = leafFingerprint(trust)
    if (fingerprint != null && TrustedCertificates.trusts(space.host, fingerprint)) {
        completionHandler(NSURLSessionAuthChallengeUseCredential, NSURLCredential.credentialForTrust(trust))
        return
    }
    fingerprint?.let { TrustedCertificates.refused(PresentedCertificate(space.host, it)) }
    completionHandler(NSURLSessionAuthChallengePerformDefaultHandling, null)
}

@OptIn(ExperimentalForeignApi::class)
private fun leafFingerprint(trust: SecTrustRef): String? {
    val chain = SecTrustCopyCertificateChain(trust) ?: return null
    try {
        val bytes = if (CFArrayGetCount(chain) < 1) null else certificateBytes(CFArrayGetValueAtIndex(chain, 0))
        return bytes?.let(::certificateFingerprint)
    } finally {
        CFRelease(chain)
    }
}

@OptIn(ExperimentalForeignApi::class)
private fun certificateBytes(leaf: COpaquePointer?): ByteArray? {
    val data = SecCertificateCopyData(leaf?.reinterpret()) ?: return null
    try {
        return CFDataGetBytePtr(data)?.reinterpret<ByteVar>()?.readBytes(CFDataGetLength(data).toInt())
    } finally {
        CFRelease(data)
    }
}
