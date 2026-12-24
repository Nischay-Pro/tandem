package app.tandemforactual.data.database

import androidx.sqlite.SQLiteDriver
import androidx.sqlite.driver.bundled.BundledSQLiteDriver
import app.tandemforactual.data.actual.ActualDatabase
import kotlin.uuid.Uuid
import kotlinx.cinterop.ExperimentalForeignApi
import kotlinx.cinterop.addressOf
import kotlinx.cinterop.usePinned
import platform.Foundation.NSFileManager
import platform.Foundation.NSLock
import platform.Foundation.NSURL
import platform.posix.SEEK_END
import platform.posix.SEEK_SET
import platform.posix.fclose
import platform.posix.fflush
import platform.posix.fileno
import platform.posix.fopen
import platform.posix.fread
import platform.posix.fseek
import platform.posix.fsync
import platform.posix.ftell
import platform.posix.fwrite
import platform.posix.rename

private val budgetFilesLock = NSLock()

/**
 * Keeps each Actual budget in Application Support with iOS file protection and backup exclusion. Encrypted budgets
 * are kept as SQLCipher databases; their plaintext only touches disk in a staging file deleted once it's copied.
 */
@OptIn(ExperimentalForeignApi::class)
class IosActualBudgetFiles(
    private val driver: SQLiteDriver = BundledSQLiteDriver(),
) : ActualBudgetFiles {
    private val files = NSFileManager.defaultManager
    private val paths = IosBudgetPaths()

    init {
        locked { paths.removeStaleStaging() }
    }

    override val canSeal: Boolean get() = true

    override fun open(budgetId: String): ActualDatabase? =
        paths.path(budgetId).takeIf { files.fileExistsAtPath(it) }?.let { ActualDatabase(driver.open(it)) }

    override fun install(
        budgetId: String,
        bytes: ByteArray,
    ): ActualDatabase {
        require(bytes.isNotEmpty()) { "The downloaded Actual database is empty." }
        return locked {
            val target = paths.path(budgetId)
            val staging = "$target.new"
            try {
                writeSynced(staging, bytes, "Could not save the downloaded Actual database.")
                paths.removeCopies(budgetId)
                check(rename(staging, target) == 0) { "Could not install the downloaded Actual database." }
            } finally {
                delete(staging)
            }
            ActualDatabase(driver.open(target))
        }
    }

    override fun sealedKeyInfo(budgetId: String): String? {
        if (!files.fileExistsAtPath(paths.sealedPath(budgetId))) return null
        return readFile(paths.keyInfoPath(budgetId))?.decodeToString()
    }

    override fun openSealed(
        budgetId: String,
        key: ByteArray,
    ): ActualDatabase? {
        val sealed = paths.sealedPath(budgetId).takeIf { files.fileExistsAtPath(it) } ?: return null
        return ActualDatabase(SqlCipherDriver(SealedBudgetSql.rawKey(key)).open(sealed))
    }

    override fun installSealed(
        budgetId: String,
        bytes: ByteArray,
        key: ByteArray,
        keyInfo: String,
    ): ActualDatabase {
        require(bytes.isNotEmpty()) { "The downloaded Actual database is empty." }
        budgetFileName(budgetId)
        val staging = "$scratchDirectory/$budgetId-${Uuid.random()}.sqlite"
        try {
            writeSynced(staging, bytes, "Could not save the downloaded Actual database.")
            return installFile(budgetId, staging, SealedKey(key, keyInfo))
        } finally {
            deleteWithSidecars(staging)
        }
    }

    override val scratchDirectory: String get() = paths.scratchDirectory()

    override fun installFile(
        budgetId: String,
        path: String,
        sealed: SealedKey?,
    ): ActualDatabase =
        locked {
            val target = paths.path(budgetId)
            try {
                syncFile(path)
                paths.removeCopies(budgetId)
                if (sealed == null) {
                    check(rename(path, target) == 0) { "Could not install the downloaded Actual database." }
                } else {
                    paths.seal(budgetId, path, sealed)
                }
            } finally {
                deleteWithSidecars(path)
            }
            if (sealed == null) {
                ActualDatabase(driver.open(target))
            } else {
                checkNotNull(openSealed(budgetId, sealed.key)) { "Could not open the encrypted budget copy." }
            }
        }

    override fun exportPlain(
        budgetId: String,
        db: ActualDatabase,
        path: String,
    ) = if (files.fileExistsAtPath(paths.sealedPath(budgetId))) SealedBudgetSql.exportPlain(db, path) else db.execute("VACUUM INTO ?", path)

    override fun retire(
        budgetId: String,
        label: String,
    ) = locked { paths.retire(budgetId, label) }

    override fun snapshot(
        budgetId: String,
        write: (path: String) -> Unit,
    ): ByteArray =
        locked {
            val copy = paths.path(budgetId) + SNAPSHOT
            deleteWithSidecars(copy)
            try {
                write(copy)
                checkNotNull(readFile(copy)) { "Could not read the budget copy." }
            } finally {
                deleteWithSidecars(copy)
            }
        }

    override fun remove(budgetId: String) =
        locked {
            paths.removeCopies(budgetId)
            paths.retiredCopies(budgetId).forEach(paths::deleteRetired)
        }

    override fun setAsideCopies(budgetId: String): List<SetAsideCopy> =
        paths.retiredCopies(budgetId).map { copy ->
            SetAsideCopy(readFile("$copy.key")?.decodeToString()) { key ->
                val from = if (key == null) driver else SqlCipherDriver(SealedBudgetSql.rawKey(key))
                ActualDatabase(from.open(copy))
            }
        }
}

@OptIn(ExperimentalForeignApi::class)
private class IosBudgetPaths {
    private val files = NSFileManager.defaultManager
    private val root by lazy {
        val path = encryptedTandemDatabasePath("actual")
        check(files.createDirectoryAtPath(path, true, FILE_PROTECTION, null)) { "Could not create the budget storage directory." }
        check(NSURL.fileURLWithPath(path).setResourceValue(true, forKey = "NSURLIsExcludedFromBackupKey", error = null)) {
            "Could not exclude budget storage from backup."
        }
        path
    }
    private val backups get() = "$root/backups"

    fun path(budgetId: String) = "$root/${budgetFileName(budgetId)}"

    fun sealedPath(budgetId: String) = path(budgetId) + ".sealed"

    fun keyInfoPath(budgetId: String) = path(budgetId) + ".key"

    fun scratchDirectory(): String {
        val path = "$root/scratch/$PROCESS_RUN"
        check(files.createDirectoryAtPath(path, true, FILE_PROTECTION, null)) { "Could not create the budget scratch directory." }
        return path
    }

    fun retire(
        budgetId: String,
        label: String,
    ) {
        val previous = retiredCopies(budgetId)
        files.createDirectoryAtPath(backups, true, null, null)
        val backup = "$backups/$budgetId-${budgetFileName(label)}"
        val sealed = files.fileExistsAtPath(sealedPath(budgetId))
        val source = if (sealed) sealedPath(budgetId) else path(budgetId)
        if (!files.fileExistsAtPath(source)) return
        SIDECARS.forEach { suffix ->
            if (files.fileExistsAtPath(source + suffix)) {
                check(rename(source + suffix, backup + suffix) == 0) { "Could not keep a backup of this budget." }
            }
        }
        if (sealed && files.fileExistsAtPath(keyInfoPath(budgetId))) {
            check(rename(keyInfoPath(budgetId), "$backup.key") == 0) { "Could not keep a backup of this budget." }
        }
        removeCopies(budgetId)
        previous.filter { it != backup }.forEach(::deleteRetired)
    }

    fun removeCopies(budgetId: String) {
        deleteWithSidecars(path(budgetId))
        deleteWithSidecars(sealedPath(budgetId))
        delete(keyInfoPath(budgetId))
    }

    fun retiredCopies(budgetId: String): List<String> {
        budgetFileName(budgetId)
        return files
            .contentsOfDirectoryAtPath(backups, null)
            .orEmpty()
            .filterIsInstance<String>()
            .filter { it.startsWith("$budgetId-reset-") && it.endsWith(".sqlite") }
            .map { "$backups/$it" }
    }

    /** A staging file left by a crash holds a decrypted budget, so it goes before anything new is written. */
    fun removeStaleStaging() {
        files
            .contentsOfDirectoryAtPath("$root/scratch", null)
            .orEmpty()
            .filterIsInstance<String>()
            .filter { it != PROCESS_RUN }
            .forEach { delete("$root/scratch/$it") }
        files
            .contentsOfDirectoryAtPath(root, null)
            .orEmpty()
            .filterIsInstance<String>()
            .filter { it.contains(STAGING) }
            .forEach { deleteWithSidecars("$root/$it") }
    }

    fun deleteRetired(copy: String) {
        deleteWithSidecars(copy)
        delete("$copy.key")
    }
}

/** Copies the plaintext database at [source] into the budget's encrypted file, then records the key info beside it. */
@OptIn(ExperimentalForeignApi::class)
private fun IosBudgetPaths.seal(
    budgetId: String,
    source: String,
    sealedKey: SealedKey,
) {
    val sealed = sealedPath(budgetId)
    val next = "$sealed.new"
    deleteWithSidecars(next)
    val plain = ActualDatabase(SqlCipherDriver("").open(source))
    try {
        SealedBudgetSql.exportSealed(plain, next, sealedKey.key)
    } finally {
        plain.close()
    }
    deleteWithSidecars(sealed)
    check(rename(next, sealed) == 0) { "Could not save the encrypted budget copy." }
    deleteWithSidecars(next)
    val info = keyInfoPath(budgetId)
    writeSynced("$info.new", sealedKey.keyInfo.encodeToByteArray(), "Could not save the encrypted budget copy.")
    check(rename("$info.new", info) == 0) { "Could not save the encrypted budget copy." }
}

private fun deleteWithSidecars(path: String) = SIDECARS.forEach { delete(path + it) }

@OptIn(ExperimentalForeignApi::class)
private fun delete(path: String) {
    val files = NSFileManager.defaultManager
    if (files.fileExistsAtPath(path)) files.removeItemAtPath(path, error = null)
}

@OptIn(ExperimentalForeignApi::class)
private fun writeSynced(
    path: String,
    bytes: ByteArray,
    failure: String,
) {
    val output = checkNotNull(fopen(path, "wb")) { failure }
    try {
        val length = bytes.size.toULong()
        val written = if (bytes.isEmpty()) 0uL else bytes.usePinned { fwrite(it.addressOf(0), 1uL, length, output) }
        check(written == length && fflush(output) == 0 && fsync(fileno(output)) == 0) { failure }
    } finally {
        fclose(output)
    }
}

@OptIn(ExperimentalForeignApi::class)
private fun syncFile(path: String) {
    val file = checkNotNull(fopen(path, "rb+")) { "Could not save the downloaded Actual database." }
    try {
        check(fsync(fileno(file)) == 0) { "Could not save the downloaded Actual database." }
    } finally {
        fclose(file)
    }
}

@OptIn(ExperimentalForeignApi::class)
private fun readFile(path: String): ByteArray? {
    val input = fopen(path, "rb") ?: return null
    try {
        fseek(input, 0, SEEK_END)
        val size = ftell(input)
        fseek(input, 0, SEEK_SET)
        val bytes = ByteArray(size.toInt())
        if (size > 0) {
            val read = bytes.usePinned { fread(it.addressOf(0), 1uL, size.toULong(), input) }
            check(read == size.toULong()) { "Could not read the budget copy." }
        }
        return bytes
    } finally {
        fclose(input)
    }
}

private fun <T> locked(block: () -> T): T {
    budgetFilesLock.lock()
    try {
        return block()
    } finally {
        budgetFilesLock.unlock()
    }
}

/** This run's own scratch folder: a new object only deletes the folders earlier runs left behind. */
private val PROCESS_RUN = Uuid.random().toString()
private val FILE_PROTECTION = mapOf<Any?, Any?>("NSFileProtectionKey" to "NSFileProtectionCompleteUntilFirstUserAuthentication")
private const val STAGING = ".staging"
private const val SNAPSHOT = ".snapshot$STAGING"
private val SIDECARS = listOf("", "-wal", "-shm", "-journal")
