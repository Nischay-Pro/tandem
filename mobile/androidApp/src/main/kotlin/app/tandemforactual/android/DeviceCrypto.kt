package app.tandemforactual.android

import android.util.Base64

internal const val ANDROID_KEYSTORE = "AndroidKeyStore"
internal const val TRANSFORMATION = "AES/GCM/NoPadding"
internal const val AES_KEY_BITS = 256
internal const val GCM_TAG_BITS = 128
internal const val SALT_BYTES = 16
internal const val PBKDF2_ALGORITHM = "PBKDF2WithHmacSHA256"
internal const val PBKDF2_ITERATIONS = 310_000

internal fun encode(bytes: ByteArray): String = Base64.encodeToString(bytes, Base64.NO_WRAP)

internal fun decode(value: String): ByteArray = Base64.decode(value, Base64.NO_WRAP)
