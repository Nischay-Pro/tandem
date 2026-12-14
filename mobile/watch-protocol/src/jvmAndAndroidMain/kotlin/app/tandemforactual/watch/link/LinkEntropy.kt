package app.tandemforactual.watch.link

import dev.whyoleg.cryptography.CryptographyProvider
import dev.whyoleg.cryptography.algorithms.EC
import dev.whyoleg.cryptography.algorithms.ECDH
import dev.whyoleg.cryptography.random.CryptographyRandom
import java.security.SecureRandom

/** Where the link gets its nonces, ids and key pairs; tests pass fixed ones to pin the derived values. */
interface LinkEntropy {
    fun nextBytes(size: Int): ByteArray

    fun newKeyPair(): LinkKeyPair
}

/** A P-256 key pair and its uncompressed public point. */
class LinkKeyPair internal constructor(
    internal val privateKey: ECDH.PrivateKey,
    val publicKey: ByteArray,
)

/** The platform's secure random source and key generator. */
object SystemLinkEntropy : LinkEntropy {
    override fun nextBytes(size: Int): ByteArray = CryptographyRandom.nextBytes(size)

    override fun newKeyPair(): LinkKeyPair {
        val pair = ecdh().keyPairGenerator(EC.Curve.P256).generateKeyBlocking()
        return LinkKeyPair(pair.privateKey, pair.publicKey.encodeToByteArrayBlocking(EC.PublicKey.Format.RAW))
    }
}

/** The key pair of private scalar [scalar] and its public point [publicKey], for fixed vectors. */
internal fun p256KeyPair(
    scalar: ByteArray,
    publicKey: ByteArray,
): LinkKeyPair =
    LinkKeyPair(ecdh().privateKeyDecoder(EC.Curve.P256).decodeFromByteArrayBlocking(EC.PrivateKey.Format.RAW, scalar), publicKey)

private fun ecdh() = CryptographyProvider.Default.get(ECDH)

/** A SecureRandom that draws every byte from [entropy], so fixed entropy pins J-PAKE and ML-KEM too. */
internal class EntropyRandom(
    private val entropy: LinkEntropy,
) : SecureRandom() {
    override fun nextBytes(bytes: ByteArray) {
        entropy.nextBytes(bytes.size).copyInto(bytes)
    }
}
