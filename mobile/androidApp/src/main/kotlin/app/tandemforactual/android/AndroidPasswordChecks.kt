package app.tandemforactual.android

import android.content.Context
import android.util.Base64
import androidx.core.content.edit
import app.tandemforactual.ui.core.security.DevicePasswordChecks
import java.security.MessageDigest
import java.security.SecureRandom
import javax.crypto.SecretKeyFactory
import javax.crypto.spec.PBEKeySpec

internal class AndroidPasswordChecks(
    private val context: Context,
) : DevicePasswordChecks {
    private val secrets by lazy { context.getSharedPreferences(SECRETS_FILE, Context.MODE_PRIVATE) }

    override fun rememberPasswordCheck(
        id: String,
        password: String,
    ) {
        val salt = ByteArray(SALT_BYTES).also { SecureRandom().nextBytes(it) }
        secrets.edit { putString(checkKey(id), "${encode(salt)}:${encode(derive(password, salt))}") }
    }

    override fun matchesPasswordCheck(
        id: String,
        password: String,
    ): Boolean? {
        val parts =
            secrets
                .getString(checkKey(id), null)
                ?.split(":")
                ?.takeIf { it.size == 2 }
                ?.map(::decode)
        return parts?.let { (salt, hash) -> MessageDigest.isEqual(derive(password, salt), hash) }
    }

    override fun forgetPasswordCheck(id: String) {
        secrets.edit { remove(checkKey(id)) }
    }
}

private fun derive(
    password: String,
    salt: ByteArray,
): ByteArray {
    val spec = PBEKeySpec(password.toCharArray(), salt, PBKDF2_ITERATIONS, HASH_BITS)
    return try {
        SecretKeyFactory.getInstance("PBKDF2WithHmacSHA256").generateSecret(spec).encoded
    } finally {
        spec.clearPassword()
    }
}

private fun checkKey(id: String) = "$id$CHECK_SUFFIX"

private fun encode(bytes: ByteArray) = Base64.encodeToString(bytes, Base64.NO_WRAP)

private fun decode(value: String) = Base64.decode(value, Base64.NO_WRAP)

internal const val SECRETS_FILE = "tandem_biometric_secrets"
internal const val CHECK_SUFFIX = ".check"
private const val SALT_BYTES = 16
private const val PBKDF2_ITERATIONS = 310_000
private const val HASH_BITS = 256
