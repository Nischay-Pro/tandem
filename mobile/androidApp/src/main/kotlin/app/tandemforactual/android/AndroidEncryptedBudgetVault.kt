package app.tandemforactual.android

import android.content.Context
import android.util.Base64
import androidx.core.content.edit
import app.tandemforactual.data.database.TandemDatabase
import app.tandemforactual.data.database.openTandemDatabase
import app.tandemforactual.data.database.tandemDatabaseBuilder
import app.tandemforactual.data.inbox.InboxFile
import app.tandemforactual.ui.core.session.EncryptedBudgetVault
import app.tandemforactual.ui.core.session.PendingEncryptedBudget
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

class AndroidEncryptedBudgetVault(
    context: Context,
) : EncryptedBudgetVault {
    private val appContext = context.applicationContext
    private val entries by lazy { appContext.getSharedPreferences(VAULT_FILE, Context.MODE_PRIVATE) }
    private val opened = java.util.concurrent.ConcurrentHashMap<String, ByteArray>()

    override fun hasStore(budgetId: String): Boolean = entries.contains(budgetId)

    override suspend fun open(
        budgetId: String,
        password: String,
    ): TandemDatabase? = open(budgetId, password, null)

    override suspend fun open(
        budgetId: String,
        password: String,
        vaultKey: ByteArray?,
    ): TandemDatabase? =
        withContext(Dispatchers.Default) {
            val entry = entries.getString(budgetId, null)?.let(VaultEntry::parse) ?: return@withContext null
            if (!appContext.getDatabasePath(entry.fileName).exists()) return@withContext null
            val databaseKey =
                vaultKey?.takeIf { keyOpens(entry.fileName, it) }?.copyOf()
                    ?: unwrap(entry, password)
                    ?: return@withContext null
            val database = openDatabase(entry.fileName, databaseKey)
            opened.put(budgetId, databaseKey)?.takeIf { it !== databaseKey }?.fill(0)
            database
        }

    /** Whether [password] is confirmed wrong for this device's copy, not merely unreadable for now. */
    suspend fun rejects(
        budgetId: String,
        password: String,
    ): Boolean =
        withContext(Dispatchers.Default) {
            val entry = entries.getString(budgetId, null)?.let(VaultEntry::parse) ?: return@withContext false
            if (!appContext.getDatabasePath(entry.fileName).exists()) return@withContext false
            confirmsWrongPassword { decrypt(entry, password) }
        }

    override fun openedKey(budgetId: String): ByteArray? = opened[budgetId]?.copyOf()

    override suspend fun create(
        budgetId: String,
        password: String,
    ): PendingEncryptedBudget =
        withContext(Dispatchers.Default) {
            val databaseKey = randomBytes(KEY_BYTES)
            var opened = false
            val (entry, database) =
                try {
                    val salt = randomBytes(SALT_BYTES)
                    val cipher = Cipher.getInstance(TRANSFORMATION).apply { init(Cipher.ENCRYPT_MODE, passwordKey(password, salt)) }
                    val created =
                        VaultEntry(
                            fileName = "budget-${UUID.randomUUID()}.db",
                            salt = salt,
                            iv = cipher.iv,
                            wrappedKey = cipher.doFinal(databaseKey),
                        )
                    (created to openDatabase(created.fileName, databaseKey)).also { opened = true }
                } finally {
                    if (!opened) databaseKey.fill(0)
                }
            object : PendingEncryptedBudget {
                override val database: TandemDatabase = database

                override suspend fun commit() {
                    val previous = entries.getString(budgetId, null)?.let(VaultEntry::parse)
                    entries.edit(commit = true) { putString(budgetId, entry.serialize()) }
                    opened.put(budgetId, databaseKey)?.takeIf { it !== databaseKey }?.fill(0)
                    previous?.let { deleteDatabaseFiles(appContext, it.fileName) }
                }

                override suspend fun discard() {
                    runCatching { database.close() }
                    databaseKey.fill(0)
                    deleteDatabaseFiles(appContext, entry.fileName)
                }
            }
        }

    override fun inboxFile(budgetId: String): InboxFile = AndroidInboxFile.forBudget(appContext, budgetId)

    override fun delete(budgetId: String) {
        opened.remove(budgetId)?.fill(0)
        AndroidInboxFile.delete(appContext, budgetId)
        entries.getString(budgetId, null)?.let(VaultEntry::parse)?.let { deleteDatabaseFiles(appContext, it.fileName) }
        entries.edit(commit = true) { remove(budgetId) }
    }

    override fun deleteAll() {
        opened.keys.toList().forEach { budgetId -> opened.remove(budgetId)?.fill(0) }
        AndroidInboxFile.deleteAll(appContext)
        entries.all.values
            .mapNotNull { (it as? String)?.let(VaultEntry::parse) }
            .forEach { deleteDatabaseFiles(appContext, it.fileName) }
        entries.edit(commit = true) { clear() }
    }

    private fun openDatabase(
        fileName: String,
        databaseKey: ByteArray,
    ): TandemDatabase = openTandemDatabase(tandemDatabaseBuilder(appContext, fileName), sqlCipherDriver(rawKey(databaseKey)))

    /** Whether [databaseKey] still opens the vault's database, checked by reading its schema before anything is built on it. */
    private fun keyOpens(
        fileName: String,
        databaseKey: ByteArray,
    ): Boolean =
        runCatching {
            val connection = sqlCipherDriver(rawKey(databaseKey)).open(appContext.getDatabasePath(fileName).path)
            try {
                val statement = connection.prepare("SELECT count(*) FROM sqlite_master")
                try {
                    statement.step()
                } finally {
                    statement.close()
                }
            } finally {
                connection.close()
            }
        }.getOrDefault(false)
}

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

private class VaultEntry(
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

private fun rawKey(databaseKey: ByteArray) = "x'${databaseKey.joinToString("") { "%02x".format(it) }}'".encodeToByteArray()

private fun unwrap(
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
        SecretKeySpec(SecretKeyFactory.getInstance("PBKDF2WithHmacSHA256").generateSecret(spec).encoded, "AES")
    } finally {
        spec.clearPassword()
    }
}

private fun deleteDatabaseFiles(
    context: Context,
    fileName: String,
) {
    val file = context.getDatabasePath(fileName)
    listOf("", "-wal", "-shm", "-journal").forEach { suffix -> java.io.File(file.path + suffix).delete() }
}

private fun randomBytes(size: Int) = ByteArray(size).also { SecureRandom().nextBytes(it) }

private fun encode(bytes: ByteArray): String = Base64.encodeToString(bytes, Base64.NO_WRAP)

private fun decode(value: String): ByteArray = Base64.decode(value, Base64.NO_WRAP)

private const val VAULT_FILE = "tandem_budget_vaults"
private const val TRANSFORMATION = "AES/GCM/NoPadding"
private const val GCM_TAG_BITS = 128
private const val KEY_BYTES = 32
private const val SALT_BYTES = 16
private const val PBKDF2_ITERATIONS = 310_000
private const val VAULT_ENTRY_FIELDS = 4
