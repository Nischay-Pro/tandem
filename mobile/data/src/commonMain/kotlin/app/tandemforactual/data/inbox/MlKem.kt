package app.tandemforactual.data.inbox

/**
 * ML-KEM-768 as this platform provides it. Private keys are in the platform's own encoding; sealed entries never leave
 * the device that made them, so the platforms don't have to agree on it.
 */
interface MlKem {
    fun newKeyPair(): MlKemKeyPair

    fun encapsulate(publicKey: ByteArray): MlKemSecret

    fun decapsulate(
        privateKey: ByteArray,
        ciphertext: ByteArray,
    ): ByteArray
}

class MlKemKeyPair(
    val publicKey: ByteArray,
    val privateKey: ByteArray,
)

class MlKemSecret(
    val ciphertext: ByteArray,
    val sharedSecret: ByteArray,
)

/** This device's ML-KEM-768, or null where it has none, such as iOS before 26. */
expect fun platformMlKem(): MlKem?
