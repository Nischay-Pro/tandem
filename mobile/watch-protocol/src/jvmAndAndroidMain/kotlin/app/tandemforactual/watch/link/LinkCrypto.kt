package app.tandemforactual.watch.link

import dev.whyoleg.cryptography.BinarySize
import dev.whyoleg.cryptography.CryptographyProvider
import dev.whyoleg.cryptography.DelicateCryptographyApi
import dev.whyoleg.cryptography.algorithms.AES
import dev.whyoleg.cryptography.algorithms.EC
import dev.whyoleg.cryptography.algorithms.ECDH
import dev.whyoleg.cryptography.algorithms.HKDF
import dev.whyoleg.cryptography.algorithms.HMAC
import dev.whyoleg.cryptography.algorithms.SHA256
import java.security.GeneralSecurityException

private val provider = CryptographyProvider.Default

internal fun sha256(data: ByteArray): ByteArray = provider.get(SHA256).hasher().hashBlocking(data)

internal fun hmac(
    key: ByteArray,
    data: ByteArray,
): ByteArray =
    provider
        .get(HMAC)
        .keyDecoder(SHA256)
        .decodeFromByteArrayBlocking(HMAC.Key.Format.RAW, key)
        .signatureGenerator()
        .generateSignatureBlocking(data)

internal fun hkdf(
    secret: ByteArray,
    salt: ByteArray,
    label: String,
    context: ByteArray,
): ByteArray =
    provider
        .get(HKDF)
        .secretDerivation(SHA256, with(BinarySize) { KEY_BYTES.bytes }, salt, label.encodeToByteArray() + context)
        .deriveSecretToByteArrayBlocking(secret)

/** The ECDH secret between [own] and the peer's raw P-256 point; a point that isn't on the curve is malformed. */
internal fun sharedSecret(
    own: LinkKeyPair,
    peer: ByteArray,
): ByteArray {
    if (!isPublicPoint(peer)) linkFailure(LinkFailure.MALFORMED)
    return try {
        val peerKey = provider.get(ECDH).publicKeyDecoder(EC.Curve.P256).decodeFromByteArrayBlocking(EC.PublicKey.Format.RAW, peer)
        own.privateKey.sharedSecretGenerator().generateSharedSecretToByteArrayBlocking(peerKey)
    } catch (e: GeneralSecurityException) {
        linkFailure(LinkFailure.MALFORMED, e)
    }
}

@OptIn(DelicateCryptographyApi::class)
internal fun seal(
    key: ByteArray,
    nonce: ByteArray,
    plaintext: ByteArray,
): ByteArray = gcm(key).encryptWithIvBlocking(nonce, plaintext)

@OptIn(DelicateCryptographyApi::class)
internal fun open(
    key: ByteArray,
    nonce: ByteArray,
    ciphertext: ByteArray,
): ByteArray =
    try {
        gcm(key).decryptWithIvBlocking(nonce, ciphertext)
    } catch (e: GeneralSecurityException) {
        linkFailure(LinkFailure.AUTHENTICATION, e)
    }

private fun gcm(key: ByteArray) =
    provider
        .get(AES.GCM)
        .keyDecoder()
        .decodeFromByteArrayBlocking(AES.Key.Format.RAW, key)
        .cipher()
