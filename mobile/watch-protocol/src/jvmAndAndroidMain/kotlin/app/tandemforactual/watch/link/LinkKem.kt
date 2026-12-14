package app.tandemforactual.watch.link

import org.bouncycastle.crypto.generators.MLKEMKeyPairGenerator
import org.bouncycastle.crypto.kems.MLKEMExtractor
import org.bouncycastle.crypto.kems.MLKEMGenerator
import org.bouncycastle.crypto.params.MLKEMKeyGenerationParameters
import org.bouncycastle.crypto.params.MLKEMParameters
import org.bouncycastle.crypto.params.MLKEMPrivateKeyParameters
import org.bouncycastle.crypto.params.MLKEMPublicKeyParameters

private val kemParameters = MLKEMParameters.ml_kem_768

/** An ML-KEM-768 key pair from Bouncy Castle's lightweight API; only [publicKey] leaves this side. */
internal class KemKeyPair(
    val publicKey: ByteArray,
    private val privateKey: MLKEMPrivateKeyParameters,
) {
    /** The secret in [ciphertext]. A tampered ciphertext yields an unrelated secret, so the MAC that follows fails. */
    fun decapsulate(ciphertext: ByteArray): ByteArray = MLKEMExtractor(privateKey).extractSecret(ciphertext)
}

/** A secret encapsulated to the peer's key, and the [ciphertext] that carries it. */
internal class KemSecret(
    val ciphertext: ByteArray,
    val secret: ByteArray,
)

internal fun newKemKeyPair(entropy: LinkEntropy): KemKeyPair {
    val generator = MLKEMKeyPairGenerator()
    generator.init(MLKEMKeyGenerationParameters(EntropyRandom(entropy), kemParameters))
    val pair = generator.generateKeyPair()
    return KemKeyPair((pair.public as MLKEMPublicKeyParameters).encoded, pair.private as MLKEMPrivateKeyParameters)
}

/** Encapsulates a fresh secret to [publicKey]; a key that fails ML-KEM's modulus check is malformed. */
internal fun encapsulate(
    publicKey: ByteArray,
    entropy: LinkEntropy,
): KemSecret =
    try {
        val encapsulated = MLKEMGenerator(EntropyRandom(entropy)).generateEncapsulated(MLKEMPublicKeyParameters(kemParameters, publicKey))
        KemSecret(encapsulated.encapsulation, encapsulated.secret)
    } catch (e: IllegalArgumentException) {
        linkFailure(LinkFailure.MALFORMED, e)
    }
