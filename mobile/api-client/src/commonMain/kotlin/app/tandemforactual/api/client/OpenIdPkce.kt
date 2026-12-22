package app.tandemforactual.api.client

import kotlin.io.encoding.Base64

private const val PKCE_VERIFIER_BYTE_COUNT = 32

/** A short-lived PKCE pair. Its string representation intentionally never reveals the verifier. */
class OpenIdPkceProof internal constructor(
    val codeVerifier: String,
    val codeChallenge: String,
) {
    override fun toString(): String = "OpenIdPkceProof(codeVerifier=<redacted>)"
}

/** Generates an RFC 7636 S256 proof using a platform cryptographic random source. */
fun createOpenIdPkceProof(): OpenIdPkceProof {
    val verifier = encodeBase64Url(secureRandomBytes(PKCE_VERIFIER_BYTE_COUNT))
    return OpenIdPkceProof(verifier, openIdPkceS256Challenge(verifier))
}

/** Generates an independent state value to match the browser response to this app's pending login. */
fun createOpenIdCallbackState(): String = encodeBase64Url(secureRandomBytes(PKCE_VERIFIER_BYTE_COUNT))

internal fun openIdPkceS256Challenge(verifier: String): String = encodeBase64Url(sha256(verifier.encodeToByteArray()))

internal expect fun secureRandomBytes(size: Int): ByteArray

internal expect fun sha256(input: ByteArray): ByteArray

internal fun encodeBase64Url(input: ByteArray): String = Base64.UrlSafe.encode(input).trimEnd('=')

/** Where Actual sends the browser after sign-in. It accepts only its own host name or `localhost`, whatever the scheme. */
const val OPEN_ID_RETURN = "app.tandemforactual://localhost/signin/complete"
