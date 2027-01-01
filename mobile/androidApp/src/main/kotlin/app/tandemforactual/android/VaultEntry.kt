package app.tandemforactual.android

import android.content.Context
import android.content.SharedPreferences
import androidx.core.content.edit
import java.security.SecureRandom
import java.util.UUID
import javax.crypto.AEADBadTagException
import javax.crypto.Cipher
import javax.crypto.SecretKeyFactory
import javax.crypto.spec.GCMParameterSpec
import javax.crypto.spec.PBEKeySpec
import javax.crypto.spec.SecretKeySpec
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/** True only when the stored key's authentication tag rejects the password; any other failure may pass. */
internal fun confirmsWrongPassword(unwrap: () -> ByteArray): Boolean =
    try {
        unwrap().fill(0)
        false
    } catch (_: AEADBadTagException) {
        true
    } catch (_: Exception) {
        false
    }

/** Whether [password] is confirmed wrong for this device's copy, not merely unreadable for now. */
internal suspend fun vaultRejects(
    context: Context,
    budgetId: String,
    password: String,
): Boolean =
    withContext(Dispatchers.Default) {
        val entries = context.getSharedPreferences(VAULT_FILE, Context.MODE_PRIVATE)
        val entry = entries.getString(budgetId, null)?.let(VaultEntry::parse) ?: return@withContext false
        if (!context.getDatabasePath(entry.fileName).exists()) return@withContext false
        confirmsWrongPassword { decrypt(entry, password) }
    }

internal fun asidePrefix(budgetId: String) = "aside|$budgetId|"

/** The budget a vault was set aside for, or null when [key] names a budget's own vault. */
internal fun asideBudgetId(key: String): String? = key.split("|").takeIf { it.size == ASIDE_KEY_PARTS }?.get(1)

/** Makes [entry] the budget's vault, keeping the one it replaces under a name of its own. */
internal fun SharedPreferences.setAside(
    budgetId: String,
    entry: VaultEntry,
) {
    val previous = getString(budgetId, null)
    val aside = previous?.let { "${asidePrefix(budgetId)}${UUID.randomUUID()}" to it }
    saveOrRestore(listOfNotNull(aside).toMap() + (budgetId to entry.serialize()))
}

/** Keeps the budget's vault under a name of its own, leaving the budget without one. */
internal fun SharedPreferences.setAside(budgetId: String) {
    val current = getString(budgetId, null) ?: return
    saveOrRestore(mapOf("${asidePrefix(budgetId)}${UUID.randomUUID()}" to current, budgetId to null))
}

/** Saves [changes] in one write, removing what is null. When the device can't, puts back what was there, as memory already changed, and throws. */
internal fun SharedPreferences.saveOrRestore(changes: Map<String, String?>) {
    val before = changes.keys.associateWith { getString(it, null) }
    val editor = edit()
    changes.forEach { (key, value) -> editor.putString(key, value) }
    if (editor.commit()) return
    edit { before.forEach { (key, value) -> putString(key, value) } }
    error("Couldn’t save the budget’s vault")
}

internal fun wrap(
    fileName: String,
    databaseKey: ByteArray,
    password: String,
): VaultEntry {
    val salt = randomBytes(SALT_BYTES)
    val cipher = Cipher.getInstance(TRANSFORMATION).apply { init(Cipher.ENCRYPT_MODE, passwordKey(password, salt)) }
    return VaultEntry(fileName, salt, cipher.iv, cipher.doFinal(databaseKey))
}

internal class VaultEntry(
    val fileName: String,
    val salt: ByteArray,
    val iv: ByteArray,
    val wrappedKey: ByteArray,
) {
    fun serialize(): String = listOf(fileName, encode(salt), encode(iv), encode(wrappedKey)).joinToString("|")

    companion object {
        fun parse(value: String): VaultEntry? {
            val parts = value.split("|").takeIf { it.size == VAULT_ENTRY_FIELDS } ?: return null
            val (fileName, salt, iv, wrappedKey) = parts
            return runCatching { VaultEntry(fileName, decode(salt), decode(iv), decode(wrappedKey)) }.getOrNull()
        }
    }
}

internal fun unwrap(
    entry: VaultEntry,
    password: String,
): ByteArray? = runCatching { decrypt(entry, password) }.getOrNull()

private fun decrypt(
    entry: VaultEntry,
    password: String,
): ByteArray =
    Cipher
        .getInstance(TRANSFORMATION)
        .apply { init(Cipher.DECRYPT_MODE, passwordKey(password, entry.salt), GCMParameterSpec(GCM_TAG_BITS, entry.iv)) }
        .doFinal(entry.wrappedKey)

private fun passwordKey(
    password: String,
    salt: ByteArray,
): SecretKeySpec {
    val spec = PBEKeySpec(password.toCharArray(), salt, PBKDF2_ITERATIONS, KEY_BYTES * Byte.SIZE_BITS)
    return try {
        SecretKeySpec(SecretKeyFactory.getInstance(PBKDF2_ALGORITHM).generateSecret(spec).encoded, "AES")
    } finally {
        spec.clearPassword()
    }
}

internal fun randomBytes(size: Int) = ByteArray(size).also { SecureRandom().nextBytes(it) }

internal const val VAULT_FILE = "tandem_budget_vaults"
internal const val KEY_BYTES = 32
private const val VAULT_ENTRY_FIELDS = 4
private const val ASIDE_KEY_PARTS = 3
