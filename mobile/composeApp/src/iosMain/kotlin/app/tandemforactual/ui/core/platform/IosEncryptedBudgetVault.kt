package app.tandemforactual.ui.core.platform

import app.tandemforactual.data.database.DatabaseProblem
import app.tandemforactual.data.database.EncryptedDatabaseUnavailableException
import app.tandemforactual.data.database.TandemDatabase
import app.tandemforactual.data.database.createEncryptedTandemDatabase
import app.tandemforactual.data.database.deleteEncryptedTandemDatabase
import app.tandemforactual.data.database.encryptedDatabaseProblem
import app.tandemforactual.data.database.encryptedTandemDatabasePath
import app.tandemforactual.data.database.unlockEncryptedTandemDatabase
import app.tandemforactual.data.inbox.InboxFile
import app.tandemforactual.ui.core.session.EncryptedBudgetVault
import app.tandemforactual.ui.core.session.PendingEncryptedBudget
import app.tandemforactual.ui.core.session.isVaultFile
import kotlinx.cinterop.ExperimentalForeignApi
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.IO
import kotlinx.coroutines.withContext
import platform.Foundation.NSFileManager
import platform.Foundation.NSUUID
import platform.Foundation.NSUserDefaults

/** Keeps each encrypted budget in its own SQLCipher database, keyed from the budget password. */
class IosEncryptedBudgetVault : EncryptedBudgetVault {
    private val defaults = NSUserDefaults.standardUserDefaults

    /** False when only the entry is left, as on a restored device, whose backup leaves the files out. */
    override fun hasStore(budgetId: String): Boolean = entries()[budgetId]?.fileExists() == true

    override val setAsideBudgetIds: Set<String>
        get() = entries().filterValues { it.fileExists() }.keys.mapNotNullTo(mutableSetOf(), ::asideBudgetId)

    override suspend fun open(
        budgetId: String,
        password: String,
    ): TandemDatabase? =
        try {
            open(budgetId, password, vaultKey = null)
        } catch (_: EncryptedDatabaseUnavailableException) {
            null
        }

    /**
     * Throws [EncryptedDatabaseUnavailableException] when iOS can't read the file now, so a right password isn't mistaken
     * for a wrong one and unlocking never replaces the vault.
     */
    override suspend fun open(
        budgetId: String,
        password: String,
        vaultKey: ByteArray?,
    ): TandemDatabase? =
        withContext(Dispatchers.IO) {
            val entry = entries()[budgetId]?.takeIf { it.fileExists() } ?: return@withContext null
            val key = entry.databaseKey(password)?.let(::sqlCipherKey) ?: return@withContext null
            val path = encryptedTandemDatabasePath(entry.fileName)
            if (encryptedDatabaseProblem(path, key) == DatabaseProblem.TOO_OLD) {
                // No migration leads from it: it is kept, and the budget gets a new vault.
                setAside(budgetId)
                null
            } else {
                unlockEncryptedTandemDatabase(path, key)
            }
        }

    override suspend fun changePassword(
        budgetId: String,
        oldPassword: String,
        oldKey: ByteArray?,
        newPassword: String,
    ): Boolean =
        withContext(Dispatchers.IO) {
            val entry = entries()[budgetId]?.takeIf { it.fileExists() } ?: return@withContext false
            val key = entry.databaseKey(oldPassword) ?: return@withContext false
            val path = encryptedTandemDatabasePath(entry.fileName)
            unlockEncryptedTandemDatabase(path, sqlCipherKey(key))?.close() ?: return@withContext false
            save(entries() + (budgetId to entry.withPassword(key, newPassword)))
            true
        }

    override suspend fun create(
        budgetId: String,
        password: String,
    ): PendingEncryptedBudget =
        withContext(Dispatchers.IO) {
            val entry = IosVaultEntry("budget-${NSUUID().UUIDString}.db")
            val path = encryptedTandemDatabasePath(entry.fileName)
            val database = createEncryptedTandemDatabase(path, sqlCipherKey(checkNotNull(entry.databaseKey(password))))
            object : PendingEncryptedBudget {
                override val database: TandemDatabase = database

                override suspend fun commit() {
                    val previous = entries()[budgetId]
                    save(entries() + (budgetId to entry))
                    previous?.let { deleteEncryptedTandemDatabase(encryptedTandemDatabasePath(it.fileName)) }
                }

                override suspend fun commitSettingAside() {
                    val current = entries()
                    val aside = current[budgetId]?.let { "${asidePrefix(budgetId)}${NSUUID().UUIDString}" to it }
                    save(current + listOfNotNull(aside) + (budgetId to entry))
                }

                override suspend fun discard() {
                    runCatching { database.close() }
                    deleteEncryptedTandemDatabase(path)
                }
            }
        }

    override fun inboxFile(budgetId: String): InboxFile = IosInboxFile.forBudget(budgetId)

    override fun delete(budgetId: String) {
        deleteCurrent(budgetId)
        val current = entries()
        val aside = current.filterKeys { it.startsWith(asidePrefix(budgetId)) }
        aside.values.forEach { deleteEncryptedTandemDatabase(encryptedTandemDatabasePath(it.fileName)) }
        save(current - aside.keys)
    }

    override fun deleteCurrent(budgetId: String) {
        IosInboxFile.delete(budgetId)
        val current = entries()
        current[budgetId]?.let { deleteEncryptedTandemDatabase(encryptedTandemDatabasePath(it.fileName)) }
        save(current - budgetId)
    }

    override fun deleteAll() {
        IosInboxFile.deleteAll()
        // Every vault file, whether or not an entry names it or the entries can be read.
        deleteVaultFiles()
        entries().values.forEach { deleteEncryptedTandemDatabase(encryptedTandemDatabasePath(it.fileName)) }
        defaults.removeObjectForKey(VAULT_KEY)
    }

    private fun setAside(budgetId: String) {
        val current = entries()
        val entry = current[budgetId] ?: return
        save(current - budgetId + ("${asidePrefix(budgetId)}${NSUUID().UUIDString}" to entry))
    }

    private fun entries(): Map<String, IosVaultEntry> =
        (defaults.dictionaryForKey(VAULT_KEY) ?: emptyMap<Any?, Any?>())
            .entries
            .mapNotNull { (key, value) ->
                val entry = (value as? String)?.let(IosVaultEntry::parse)
                if (key is String && entry != null) key to entry else null
            }.toMap()

    private fun save(entries: Map<String, IosVaultEntry>) {
        val stored: Map<Any?, Any?> = entries.mapValues { it.value.serialize() }
        defaults.setObject(stored, forKey = VAULT_KEY)
    }
}

@OptIn(ExperimentalForeignApi::class)
private fun deleteVaultFiles() {
    val files = NSFileManager.defaultManager
    files
        .contentsOfDirectoryAtPath(encryptedTandemDatabasePath(""), null)
        .orEmpty()
        .filterIsInstance<String>()
        .filter(::isVaultFile)
        .forEach { files.removeItemAtPath(encryptedTandemDatabasePath(it), null) }
}

private fun IosVaultEntry.fileExists() = NSFileManager.defaultManager.fileExistsAtPath(encryptedTandemDatabasePath(fileName))

private const val VAULT_KEY = "tandem_budget_vaults"

private fun asidePrefix(budgetId: String) = "aside|$budgetId|"

/** The budget a vault was set aside for, or null when [key] names a budget's own vault. */
private fun asideBudgetId(key: String): String? = key.split("|").takeIf { it.size == ASIDE_KEY_PARTS }?.get(1)

private const val ASIDE_KEY_PARTS = 3
