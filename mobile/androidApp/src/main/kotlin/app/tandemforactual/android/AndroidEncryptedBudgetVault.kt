package app.tandemforactual.android

import android.content.Context
import android.content.SharedPreferences
import androidx.core.content.edit
import app.tandemforactual.data.database.DatabaseProblem
import app.tandemforactual.data.database.TandemDatabase
import app.tandemforactual.data.database.databaseProblem
import app.tandemforactual.data.database.openTandemDatabase
import app.tandemforactual.data.database.tandemDatabaseBuilder
import app.tandemforactual.data.inbox.InboxFile
import app.tandemforactual.ui.core.session.EncryptedBudgetVault
import app.tandemforactual.ui.core.session.PendingEncryptedBudget
import app.tandemforactual.ui.core.session.isVaultFile
import java.util.UUID
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

class AndroidEncryptedBudgetVault(
    context: Context,
) : EncryptedBudgetVault {
    private val appContext = context.applicationContext
    private val entries by lazy { appContext.getSharedPreferences(VAULT_FILE, Context.MODE_PRIVATE) }
    private val opened = java.util.concurrent.ConcurrentHashMap<String, ByteArray>()

    override fun hasStore(budgetId: String): Boolean =
        entries.getString(budgetId, null)?.let(VaultEntry::parse)?.let { appContext.getDatabasePath(it.fileName).exists() } == true

    override val setAsideBudgetIds: Set<String>
        get() =
            entries.all.entries.mapNotNullTo(mutableSetOf()) { (key, value) ->
                val entry = (value as? String)?.let(VaultEntry::parse)
                asideBudgetId(key).takeIf { entry != null && appContext.getDatabasePath(entry.fileName).exists() }
            }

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
                vaultKey?.takeIf { keyOpens(appContext, entry.fileName, it) }?.copyOf()
                    ?: unwrap(entry, password)
                    ?: return@withContext null
            val path = appContext.getDatabasePath(entry.fileName).path
            if (databaseProblem(path, sqlCipherDriver(rawKey(databaseKey))) == DatabaseProblem.TOO_OLD) {
                // No migration leads from it: it is kept, and the budget gets a new vault.
                databaseKey.fill(0)
                entries.setAside(budgetId)
                return@withContext null
            }
            val database = openDatabase(appContext, entry.fileName, databaseKey)
            opened.put(budgetId, databaseKey)?.takeIf { it !== databaseKey }?.fill(0)
            database
        }

    override fun openedKey(budgetId: String): ByteArray? = opened[budgetId]?.copyOf()

    override fun forgetKey(budgetId: String) {
        opened.remove(budgetId)?.fill(0)
    }

    override suspend fun changePassword(
        budgetId: String,
        oldPassword: String,
        oldKey: ByteArray?,
        newPassword: String,
    ): Boolean =
        withContext(Dispatchers.Default) {
            val entry = entries.getString(budgetId, null)?.let(VaultEntry::parse) ?: return@withContext false
            val databaseKey =
                oldKey?.takeIf { keyOpens(appContext, entry.fileName, it) }?.copyOf() ?: unwrap(entry, oldPassword)
                    ?: return@withContext false
            try {
                entries.saveOrRestore(mapOf(budgetId to wrap(entry.fileName, databaseKey, newPassword).serialize()))
            } finally {
                databaseKey.fill(0)
            }
            true
        }

    override suspend fun create(
        budgetId: String,
        password: String,
    ): PendingEncryptedBudget =
        withContext(Dispatchers.Default) {
            val databaseKey = randomBytes(KEY_BYTES)
            var databaseOpened = false
            val (entry, database) =
                try {
                    val created = wrap("budget-${UUID.randomUUID()}.db", databaseKey, password)
                    (created to openDatabase(appContext, created.fileName, databaseKey)).also { databaseOpened = true }
                } finally {
                    if (!databaseOpened) databaseKey.fill(0)
                }
            object : PendingEncryptedBudget {
                override val database: TandemDatabase = database

                override suspend fun commit() {
                    val previous = entries.getString(budgetId, null)?.let(VaultEntry::parse)
                    entries.saveOrRestore(mapOf(budgetId to entry.serialize()))
                    opened.put(budgetId, databaseKey)?.takeIf { it !== databaseKey }?.fill(0)
                    previous?.let { deleteDatabaseFiles(appContext, it.fileName) }
                }

                override suspend fun commitSettingAside() {
                    entries.setAside(budgetId, entry)
                    opened.put(budgetId, databaseKey)?.takeIf { it !== databaseKey }?.fill(0)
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
        deleteCurrent(budgetId)
        val aside = entries.all.filterKeys { it.startsWith(asidePrefix(budgetId)) }
        aside.values.mapNotNull { (it as? String)?.let(VaultEntry::parse) }.forEach { deleteDatabaseFiles(appContext, it.fileName) }
        entries.edit(commit = true) { aside.keys.forEach(::remove) }
    }

    override fun deleteCurrent(budgetId: String) {
        opened.remove(budgetId)?.fill(0)
        AndroidInboxFile.delete(appContext, budgetId)
        entries.getString(budgetId, null)?.let(VaultEntry::parse)?.let { deleteDatabaseFiles(appContext, it.fileName) }
        entries.edit(commit = true) { remove(budgetId) }
    }

    override fun deleteAll() {
        opened.keys.toList().forEach { budgetId -> opened.remove(budgetId)?.fill(0) }
        AndroidInboxFile.deleteAll(appContext)
        // Every vault file, whether or not an entry names it or the entries can be read.
        appContext.databaseList().filter(::isVaultFile).forEach { appContext.getDatabasePath(it).delete() }
        runCatching {
            entries.all.values
                .mapNotNull { (it as? String)?.let(VaultEntry::parse) }
                .forEach { deleteDatabaseFiles(appContext, it.fileName) }
        }
        entries.edit(commit = true) { clear() }
    }
}

/** Keeps the budget's vault under a name of its own, leaving the budget without one. */
internal fun SharedPreferences.setAside(budgetId: String) {
    val current = getString(budgetId, null) ?: return
    saveOrRestore(mapOf("${asidePrefix(budgetId)}${UUID.randomUUID()}" to current, budgetId to null))
}

private fun openDatabase(
    context: Context,
    fileName: String,
    databaseKey: ByteArray,
): TandemDatabase = openTandemDatabase(tandemDatabaseBuilder(context, fileName), sqlCipherDriver(rawKey(databaseKey)))

/** Whether [databaseKey] still opens the vault's database, checked by reading its schema before anything is built on it. */
private fun keyOpens(
    context: Context,
    fileName: String,
    databaseKey: ByteArray,
): Boolean =
    runCatching {
        val connection = sqlCipherDriver(rawKey(databaseKey)).open(context.getDatabasePath(fileName).path)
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

private fun rawKey(databaseKey: ByteArray) = "x'${databaseKey.joinToString("") { "%02x".format(it) }}'".encodeToByteArray()

private fun deleteDatabaseFiles(
    context: Context,
    fileName: String,
) {
    val file = context.getDatabasePath(fileName)
    listOf("", "-wal", "-shm", "-journal").forEach { suffix -> java.io.File(file.path + suffix).delete() }
}
