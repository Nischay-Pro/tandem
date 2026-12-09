package app.tandemforactual.data.inbox

import java.security.SecureRandom
import org.bouncycastle.crypto.generators.MLKEMKeyPairGenerator
import org.bouncycastle.crypto.kems.MLKEMExtractor
import org.bouncycastle.crypto.kems.MLKEMGenerator
import org.bouncycastle.crypto.params.MLKEMKeyGenerationParameters
import org.bouncycastle.crypto.params.MLKEMParameters
import org.bouncycastle.crypto.params.MLKEMPrivateKeyParameters
import org.bouncycastle.crypto.params.MLKEMPublicKeyParameters

/** Bouncy Castle's lightweight ML-KEM-768, called directly so Android's own "BC" provider never gets in the way. */
internal object BouncyCastleMlKem : MlKem {
    private val random = SecureRandom()
    private val parameters = MLKEMParameters.ml_kem_768

    override fun newKeyPair(): MlKemKeyPair {
        val generator = MLKEMKeyPairGenerator()
        generator.init(MLKEMKeyGenerationParameters(random, parameters))
        val pair = generator.generateKeyPair()
        return MlKemKeyPair((pair.public as MLKEMPublicKeyParameters).encoded, (pair.private as MLKEMPrivateKeyParameters).seed)
    }

    override fun encapsulate(publicKey: ByteArray): MlKemSecret {
        val secret = MLKEMGenerator(random).generateEncapsulated(MLKEMPublicKeyParameters(parameters, publicKey))
        return MlKemSecret(secret.encapsulation, secret.secret)
    }

    override fun decapsulate(
        privateKey: ByteArray,
        ciphertext: ByteArray,
    ): ByteArray = MLKEMExtractor(MLKEMPrivateKeyParameters(parameters, privateKey)).extractSecret(ciphertext)
}

actual fun platformMlKem(): MlKem? = BouncyCastleMlKem
