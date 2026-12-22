package app.tandemforactual.ui.core.platform

import app.tandemforactual.data.planning.PlanningCipher
import app.tandemforactual.ui.core.session.expectedResult
import kotlinx.cinterop.ExperimentalForeignApi
import kotlinx.cinterop.convert
import kotlinx.cinterop.refTo
import platform.CoreCrypto.CCKeyDerivationPBKDF
import platform.CoreCrypto.kCCPBKDF2
import platform.CoreCrypto.kCCPRFHmacAlgSHA256
import platform.CoreCrypto.kCCSuccess
import platform.Security.SecRandomCopyBytes
import platform.Security.errSecSuccess
import platform.Security.kSecRandomDefault

/**
 * How a password opens an encrypted budget's file: its key is derived from the password and [salt], or, once the password
 * was changed, sealed with the key derived from them.
 */
internal class IosVaultEntry(
    val fileName: String,
    val salt: ByteArray = randomBytes(SALT_BYTES),
    private val sealedKey: Pair<ByteArray, ByteArray>? = null,
) {
    /** The key of the file, or null when [password] is known not to give it. */
    fun databaseKey(password: String): ByteArray? {
        val derived = derive(password, salt)
        val (iv, sealed) = sealedKey ?: return derived
        return expectedResult { PlanningCipher(derived).open(iv, sealed, fileName) }.getOrNull()
    }

    fun withPassword(
        databaseKey: ByteArray,
        password: String,
    ): IosVaultEntry {
        val salt = randomBytes(SALT_BYTES)
        return IosVaultEntry(fileName, salt, PlanningCipher(derive(password, salt)).seal(databaseKey, fileName))
    }

    fun serialize(): String =
        (
            listOf(fileName, salt.toHexString()) +
                listOfNotNull(sealedKey).flatMap { (iv, sealed) -> listOf(iv.toHexString(), sealed.toHexString()) }
        ).joinToString("|")

    companion object {
        fun parse(value: String): IosVaultEntry? {
            val parts = value.split("|")
            val bytes = parts.drop(1).map { bytesOrNull(it) ?: return null }
            return when (bytes.size) {
                DERIVED_FIELDS -> IosVaultEntry(parts[0], bytes[0])
                SEALED_FIELDS -> IosVaultEntry(parts[0], bytes[0], bytes[1] to bytes[2])
                else -> null
            }
        }
    }
}

internal fun sqlCipherKey(databaseKey: ByteArray): String = "x'${databaseKey.toHexString()}'"

private fun bytesOrNull(hex: String): ByteArray? =
    try {
        hex.hexToByteArray()
    } catch (_: IllegalArgumentException) {
        null
    }

@OptIn(ExperimentalForeignApi::class)
private fun derive(
    password: String,
    salt: ByteArray,
): ByteArray {
    val saltBytes = salt.toUByteArray()
    val key = UByteArray(DATABASE_KEY_BYTES)
    val status =
        CCKeyDerivationPBKDF(
            kCCPBKDF2.convert(),
            password,
            password.encodeToByteArray().size.convert(),
            saltBytes.refTo(0),
            saltBytes.size.convert(),
            kCCPRFHmacAlgSHA256.convert(),
            PBKDF2_ITERATIONS.convert(),
            key.refTo(0),
            key.size.convert(),
        )
    check(status == kCCSuccess) { "Couldn’t derive the budget key" }
    return key.toByteArray()
}

@OptIn(ExperimentalForeignApi::class)
private fun randomBytes(size: Int): ByteArray {
    val bytes = ByteArray(size)
    val status = SecRandomCopyBytes(kSecRandomDefault, size.convert(), bytes.refTo(0))
    check(status == errSecSuccess) { "Couldn’t create a random salt" }
    return bytes
}

private const val DATABASE_KEY_BYTES = 32
private const val SALT_BYTES = 16
private const val PBKDF2_ITERATIONS = 310_000
private const val DERIVED_FIELDS = 1
private const val SEALED_FIELDS = 3
