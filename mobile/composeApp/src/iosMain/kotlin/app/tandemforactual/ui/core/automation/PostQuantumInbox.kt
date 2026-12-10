@file:OptIn(kotlinx.cinterop.ExperimentalForeignApi::class, kotlinx.cinterop.BetaInteropApi::class)

package app.tandemforactual.ui.core.automation

import app.tandemforactual.data.inbox.IosMlKem
import app.tandemforactual.data.inbox.MlKem
import app.tandemforactual.data.inbox.MlKemKeyPair
import app.tandemforactual.data.inbox.MlKemSecret
import kotlinx.cinterop.addressOf
import kotlinx.cinterop.usePinned
import platform.Foundation.NSData
import platform.Foundation.create
import platform.posix.memcpy

/** CryptoKit's ML-KEM-768, which only Swift can call. Each call answers null when CryptoKit refuses. */
interface MlKemBridge {
    /** A new private key in CryptoKit's 64-byte seed form. */
    fun generatePrivateKey(): NSData?

    fun publicKey(privateKey: NSData): NSData?

    /** The 1088-byte ciphertext followed by the 32-byte shared secret. */
    fun encapsulate(publicKey: NSData): NSData?

    fun decapsulate(
        privateKey: NSData,
        ciphertext: NSData,
    ): NSData?
}

/** Takes CryptoKit's ML-KEM-768 from the app at launch on iOS 26 and later; before that the inbox seals with P-384. */
object PostQuantumInbox {
    fun install(kem: MlKemBridge) {
        IosMlKem.kem = BridgedMlKem(kem)
    }
}

private class BridgedMlKem(
    private val bridge: MlKemBridge,
) : MlKem {
    override fun newKeyPair(): MlKemKeyPair {
        val privateKey = checkNotNull(bridge.generatePrivateKey())
        return MlKemKeyPair(checkNotNull(bridge.publicKey(privateKey)).toByteArray(), privateKey.toByteArray())
    }

    override fun encapsulate(publicKey: ByteArray): MlKemSecret {
        val result = checkNotNull(bridge.encapsulate(publicKey.toNSData())).toByteArray()
        return MlKemSecret(result.copyOf(CIPHERTEXT_BYTES), result.copyOfRange(CIPHERTEXT_BYTES, result.size))
    }

    override fun decapsulate(
        privateKey: ByteArray,
        ciphertext: ByteArray,
    ): ByteArray = checkNotNull(bridge.decapsulate(privateKey.toNSData(), ciphertext.toNSData())).toByteArray()
}

private const val CIPHERTEXT_BYTES = 1088

private fun ByteArray.toNSData(): NSData =
    if (isEmpty()) NSData() else usePinned { NSData.create(bytes = it.addressOf(0), length = size.toULong()) }

private fun NSData.toByteArray(): ByteArray {
    val size = length.toInt()
    val out = ByteArray(size)
    if (size > 0) out.usePinned { memcpy(it.addressOf(0), bytes, length) }
    return out
}
