package app.tandemforactual.android

import android.annotation.SuppressLint
import android.content.Context
import android.content.pm.PackageManager
import android.os.Build
import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import android.util.Base64
import app.tandemforactual.ui.core.session.DeviceCredentialStore
import app.tandemforactual.ui.core.session.LostDeviceCredentialException
import java.nio.charset.StandardCharsets
import java.security.GeneralSecurityException
import java.security.KeyStore
import java.security.ProviderException
import java.util.concurrent.ConcurrentHashMap
import javax.crypto.AEADBadTagException
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec

/**
 * Keystore-sealed storage for one secret value; [name] keeps separate secrets apart. Keys need no user authentication
 * because background sync and backups read them while the phone is locked; they stay in StrongBox where the phone has
 * one. With [freshKeyOnWrite], each saved value gets a new key, so a replaced secret's key is gone with it. A value is
 * decrypted once per process; later reads come from memory.
 */
internal class AndroidDeviceCredentialStore(
    context: Context,
    name: String = "device_session",
    private val freshKeyOnWrite: Boolean = false,
) : DeviceCredentialStore {
    private val appContext = context.applicationContext
    private val preferences by lazy { appContext.getSharedPreferences(PREFERENCES_NAME, Context.MODE_PRIVATE) }
    private val credentialKey = name
    private val keyAlias = if (name == "device_session") "app.tandemforactual.device-session.v1" else "app.tandemforactual.$name.v1"
    private val lock = credentialLocks.getOrPut(name) { Any() }

    override fun read(): String? {
        decryptedCredentials[credentialKey]?.let { return it.value }
        return synchronized(lock) { decryptedCredentials.getOrPut(credentialKey) { Decrypted(decrypt()) }.value }
    }

    private fun decrypt(): String? {
        val encoded = preferences.getString(credentialKey, null) ?: return null
        val encrypted = Base64.decode(encoded, Base64.URL_SAFE or Base64.NO_WRAP or Base64.NO_PADDING)
        require(encrypted.size > IV_SIZE) { "Stored device credential is invalid" }
        val iv = encrypted.copyOfRange(0, IV_SIZE)
        val ciphertext = encrypted.copyOfRange(IV_SIZE, encrypted.size)
        val cipher = Cipher.getInstance(TRANSFORMATION)
        val key = storedKey() ?: throw LostDeviceCredentialException()
        cipher.init(Cipher.DECRYPT_MODE, key, GCMParameterSpec(GCM_TAG_BITS, iv))
        return try {
            String(cipher.doFinal(ciphertext), StandardCharsets.UTF_8)
        } catch (error: AEADBadTagException) {
            throw LostDeviceCredentialException(error)
        }
    }

    override fun write(value: String) {
        synchronized(lock) {
            decryptedCredentials.remove(credentialKey)
            encrypt(value)
            decryptedCredentials[credentialKey] = Decrypted(value)
        }
    }

    @SuppressLint("UseKtx")
    private fun encrypt(value: String) {
        if (freshKeyOnWrite) deleteKey()
        val cipher = Cipher.getInstance(TRANSFORMATION)
        try {
            cipher.init(Cipher.ENCRYPT_MODE, encryptionKey())
        } catch (_: Exception) {
            deleteKey()
            cipher.init(Cipher.ENCRYPT_MODE, generateKey(strongBox = false))
        }
        val encrypted = cipher.iv + cipher.doFinal(value.toByteArray(StandardCharsets.UTF_8))
        val encoded = Base64.encodeToString(encrypted, Base64.URL_SAFE or Base64.NO_WRAP or Base64.NO_PADDING)
        check(preferences.edit().putString(credentialKey, encoded).commit()) {
            "Could not save device credential"
        }
    }

    @SuppressLint("UseKtx")
    override fun clear() {
        synchronized(lock) {
            decryptedCredentials.remove(credentialKey)
            check(preferences.edit().remove(credentialKey).commit()) {
                "Could not clear device credential"
            }
            deleteKey()
        }
    }

    private fun deleteKey() {
        val keyStore = KeyStore.getInstance(ANDROID_KEYSTORE).apply { load(null) }
        if (keyStore.containsAlias(keyAlias)) keyStore.deleteEntry(keyAlias)
    }

    private fun storedKey(): SecretKey? = KeyStore.getInstance(ANDROID_KEYSTORE).apply { load(null) }.getKey(keyAlias, null) as? SecretKey

    private fun encryptionKey(): SecretKey = storedKey() ?: newKey()

    private fun newKey(): SecretKey {
        val hasStrongBox =
            Build.VERSION.SDK_INT >= Build.VERSION_CODES.P &&
                appContext.packageManager.hasSystemFeature(PackageManager.FEATURE_STRONGBOX_KEYSTORE)
        val strongBox = prefersStrongBox(Build.VERSION.SDK_INT, hasStrongBox)
        val strongBoxFailure =
            try {
                return generateKey(strongBox)
            } catch (error: GeneralSecurityException) {
                error
            } catch (error: ProviderException) {
                error
            }
        if (!strongBox) throw strongBoxFailure
        return generateKey(strongBox = false)
    }

    private fun generateKey(strongBox: Boolean): SecretKey {
        val spec =
            KeyGenParameterSpec
                .Builder(
                    keyAlias,
                    KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT,
                ).setBlockModes(KeyProperties.BLOCK_MODE_GCM)
                .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
                .setRandomizedEncryptionRequired(true)
                .setUserAuthenticationRequired(false)
                .setKeySize(AES_KEY_BITS)
        if (strongBox && Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) spec.setIsStrongBoxBacked(true)
        val generator = KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES, ANDROID_KEYSTORE)
        generator.init(spec.build())
        return generator.generateKey()
    }

    private companion object {
        const val PREFERENCES_NAME = "tandem_secure_session"
        const val IV_SIZE = 12
    }
}

private class Decrypted(
    val value: String?,
)

private val decryptedCredentials = ConcurrentHashMap<String, Decrypted>()
private val credentialLocks = ConcurrentHashMap<String, Any>()

internal fun prefersStrongBox(
    sdkInt: Int,
    hasStrongBox: Boolean,
): Boolean = hasStrongBox && sdkInt >= Build.VERSION_CODES.P
