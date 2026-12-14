package app.tandemforactual.wear.link

import android.content.Context
import android.content.SharedPreferences
import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import androidx.core.content.edit
import app.tandemforactual.watch.link.LinkCredentials
import app.tandemforactual.wear.LINK_FILE
import app.tandemforactual.wear.LINK_ID
import app.tandemforactual.wear.LINK_KEY
import app.tandemforactual.wear.LINK_KEY_ALIAS
import app.tandemforactual.wear.LINK_KEY_BITS
import app.tandemforactual.wear.LINK_KEY_IV_BYTES
import app.tandemforactual.wear.LINK_KEY_STORE
import app.tandemforactual.wear.LINK_KEY_TAG_BITS
import app.tandemforactual.wear.LINK_PHONE_ADDRESS
import app.tandemforactual.wear.LINK_PHONE_TURN
import app.tandemforactual.wear.LINK_TRANSFORMATION
import java.io.IOException
import java.security.GeneralSecurityException
import java.security.KeyStore
import java.security.ProviderException
import java.util.Base64
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec

/** Seals the link key before it reaches storage. Fails only with an IOException. */
internal interface KeyWrapper {
    fun wrap(key: ByteArray): ByteArray

    fun unwrap(sealed: ByteArray): ByteArray
}

/** AES-GCM under a key that never leaves the Android Keystore. */
internal class KeystoreKeyWrapper(
    private val alias: String = LINK_KEY_ALIAS,
) : KeyWrapper {
    override fun wrap(key: ByteArray): ByteArray =
        guarded {
            val cipher = Cipher.getInstance(LINK_TRANSFORMATION)
            cipher.init(Cipher.ENCRYPT_MODE, secret(create = true))
            cipher.iv + cipher.doFinal(key)
        }

    override fun unwrap(sealed: ByteArray): ByteArray =
        guarded {
            if (sealed.size <= LINK_KEY_IV_BYTES) throw IOException("The stored link key is damaged.")
            val cipher = Cipher.getInstance(LINK_TRANSFORMATION)
            cipher.init(Cipher.DECRYPT_MODE, secret(create = false), GCMParameterSpec(LINK_KEY_TAG_BITS, sealed, 0, LINK_KEY_IV_BYTES))
            cipher.doFinal(sealed, LINK_KEY_IV_BYTES, sealed.size - LINK_KEY_IV_BYTES)
        }

    private fun secret(create: Boolean): SecretKey {
        val store = KeyStore.getInstance(LINK_KEY_STORE).apply { load(null) }
        val existing = store.getKey(alias, null) as? SecretKey
        if (existing != null) return existing
        if (!create) throw IOException("The watch lost its link key.")
        val generator = KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES, LINK_KEY_STORE)
        generator.init(
            KeyGenParameterSpec
                .Builder(alias, KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT)
                .setBlockModes(KeyProperties.BLOCK_MODE_GCM)
                .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
                .setKeySize(LINK_KEY_BITS)
                .build(),
        )
        return generator.generateKey()
    }

    private fun <T> guarded(block: () -> T): T =
        try {
            block()
        } catch (error: GeneralSecurityException) {
            throw IOException(error)
        } catch (error: ProviderException) {
            throw IOException(error)
        } catch (error: IllegalArgumentException) {
            throw IOException(error)
        }
}

/**
 * The watch's half of the link: its id, its key sealed by [wrapper], and the phone it last reached. Fails only with an
 * IOException or IllegalStateException.
 */
internal class WatchLinkStore(
    private val preferences: SharedPreferences,
    private val wrapper: KeyWrapper,
) {
    /** The link's credentials, or null when the watch has none. */
    fun credentials(): LinkCredentials? {
        val id = preferences.getString(LINK_ID, null)
        val sealed = preferences.getString(LINK_KEY, null)
        if (id == null || sealed == null) return null
        val bytes =
            try {
                Base64.getDecoder().decode(sealed)
            } catch (error: IllegalArgumentException) {
                throw IOException(error)
            }
        return LinkCredentials(id, wrapper.unwrap(bytes))
    }

    fun save(
        credentials: LinkCredentials,
        phone: String?,
    ) {
        val sealed = Base64.getEncoder().encodeToString(wrapper.wrap(credentials.key))
        commit {
            putString(LINK_ID, credentials.linkId)
            putString(LINK_KEY, sealed)
            if (phone == null) remove(LINK_PHONE_ADDRESS) else putString(LINK_PHONE_ADDRESS, phone)
        }
    }

    /** The phone the watch last reached over the link. */
    val phone: String? get() = preferences.getString(LINK_PHONE_ADDRESS, null)

    fun rememberPhone(address: String) {
        if (address != phone) commit { putString(LINK_PHONE_ADDRESS, address) }
    }

    /** Which of the other bonded phones goes first this time; it moves on with every call and survives restarts. */
    fun takeTurn(): Int {
        val turn = preferences.getInt(LINK_PHONE_TURN, 0)
        preferences.edit { putInt(LINK_PHONE_TURN, turn + 1) }
        return turn
    }

    fun forget() {
        commit { clear() }
    }

    private fun commit(change: SharedPreferences.Editor.() -> Unit) {
        if (!preferences.edit().apply(change).commit()) throw IOException("The watch could not save its link.")
    }

    companion object {
        fun of(context: Context): WatchLinkStore =
            WatchLinkStore(context.applicationContext.getSharedPreferences(LINK_FILE, Context.MODE_PRIVATE), KeystoreKeyWrapper())
    }
}
