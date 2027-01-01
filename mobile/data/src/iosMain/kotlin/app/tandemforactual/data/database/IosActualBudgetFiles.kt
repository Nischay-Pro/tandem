package app.tandemforactual.data.database

import androidx.sqlite.SQLiteDriver
import androidx.sqlite.SQLiteException
import androidx.sqlite.driver.bundled.BundledSQLiteDriver
import app.tandemforactual.data.actual.ActualDatabase
import kotlin.uuid.Uuid
import kotlinx.cinterop.ExperimentalForeignApi
import kotlinx.cinterop.addressOf
import kotlinx.cinterop.usePinned
import kotlinx.io.IOException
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

    override val spoiled: SpoiledCopies = IosSpoiledCopies(paths)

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

    override fun sealedKeyInfo(budgetId: String): String? =
        locked {
            val info = paths.keyInfoPath(budgetId)
            when {
                !files.fileExistsAtPath(paths.sealedPath(budgetId)) -> null

                // Empty for an encrypted copy that lost its key details, which is then set aside like damaged ones.
                !files.fileExistsAtPath(info) -> ""

                // Taken for unsealed, a copy whose key details can't be read would be replaced.
                else -> readFile(info)?.decodeToString() ?: throw IOException("Could not read the budget's key details.")
            }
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
            var kept: List<String>? = null
            var opened: ActualDatabase? = null
            try {
                checkStagedDatabase(path, driver)
                syncFile(path)
                kept = paths.setAside(budgetId)
                if (sealed == null) {
                    if (rename(path, target) != 0) throw IOException("Could not install the downloaded Actual database.")
                    opened = ActualDatabase(driver.open(target))
                } else {
                    paths.seal(budgetId, path, sealed)
                    opened = checkNotNull(openSealed(budgetId, sealed.key)) { "Could not open the encrypted budget copy." }
                }
                opened
            } finally {
                deleteWithSidecars(path)
                if (opened != null) kept.orEmpty().forEach { delete(it + PREVIOUS_SUFFIX) } else paths.putBack(budgetId, kept)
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
    ) = locked {
        val made = paths.retire(budgetId, label)
        // The copy just made goes last, whatever the clock put in its name.
        paths
            .retiredCopies(budgetId)
            .sortedWith(compareBy({ it == made }, { it }))
            .dropLast(MAX_SET_ASIDE_COPIES)
            .forEach(paths::deleteRetired)
    }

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

    override val budgetIds: Set<String> get() = locked { paths.budgetIds() }

    override fun remove(budgetId: String) =
        locked {
            paths.removeCopies(budgetId)
            paths.retiredCopies(budgetId).forEach(paths::deleteRetired)
            spoiled.forgetNotice(budgetId)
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
private class IosSpoiledCopies(
    private val paths: IosBudgetPaths,
) : SpoiledCopies {
    override fun discard(budgetId: String) = locked { paths.removeCopies(budgetId) }

    override fun setAside(
        budgetId: String,
        label: String,
    ) = locked {
        paths.retire(budgetId, label)
        writeSynced(notice(budgetId), ByteArray(0), "Could not note the unreadable budget copy.")
    }

    override val notices: Set<String> get() = locked { unreadableNoticesOf(namesIn(paths.backups)) }

    // Not locked: remove() calls it while holding the lock, which can't be taken twice.
    override fun forgetNotice(budgetId: String) = delete(notice(budgetId))

    private fun notice(budgetId: String) = "${paths.backups}/${unreadableNoticeName(budgetId)}"
}

@OptIn(ExperimentalForeignApi::class)
private class IosBudgetPaths {
    private val files = NSFileManager.defaultManager
    val root by lazy {
        val path = encryptedTandemDatabasePath("actual")
        check(files.createDirectoryAtPath(path, true, FILE_PROTECTION, null)) { "Could not create the budget storage directory." }
        check(NSURL.fileURLWithPath(path).setResourceValue(true, forKey = "NSURLIsExcludedFromBackupKey", error = null)) {
            "Could not exclude budget storage from backup."
        }
        path
    }
    val backups get() = "$root/backups"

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
    ): String {
        files.createDirectoryAtPath(backups, true, null, null)
        val backup = "$backups/$budgetId-${budgetFileName(label)}"
        val sealed = files.fileExistsAtPath(sealedPath(budgetId))
        val source = if (sealed) sealedPath(budgetId) else path(budgetId)
        if (!files.fileExistsAtPath(source)) return backup
        // Copied first, so a stop at any point leaves the key details with whichever place has the copy.
        if (sealed && files.fileExistsAtPath(keyInfoPath(budgetId))) {
            delete("$backup.key")
            val copied = files.copyItemAtPath(keyInfoPath(budgetId), toPath = "$backup.key", error = null)
            check(copied) { "Could not keep a backup of this budget." }
        }
        SIDECARS.forEach { suffix ->
            if (files.fileExistsAtPath(source + suffix)) {
                check(rename(source + suffix, backup + suffix) == 0) { "Could not keep a backup of this budget." }
            }
        }
        removeCopies(budgetId)
        return backup
    }

    fun removeCopies(budgetId: String) {
        val name = budgetFileName(budgetId)
        files
            .contentsOfDirectoryAtPath(root, null)
            .orEmpty()
            .filterIsInstance<String>()
            .filter { it.startsWith(name) && it.endsWith(PREVIOUS_SUFFIX) }
            .forEach { delete("$root/$it") }
        removeNewCopies(budgetId)
    }

    fun removeNewCopies(budgetId: String) {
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
        val plan = planSwapRecovery(files.contentsOfDirectoryAtPath(root, null).orEmpty().filterIsInstance<String>())
        plan.delete.forEach { delete("$root/$it") }
        plan.finish.forEach { rename("$root/$it", "$root/" + it.removeSuffix(".next")) }
        plan.restore.forEach { rename("$root/$it", "$root/" + it.removeSuffix(PREVIOUS_SUFFIX)) }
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

@OptIn(ExperimentalForeignApi::class)
private fun IosBudgetPaths.budgetIds(): Set<String> = budgetIdsOf(namesIn(root), namesIn(backups))

@OptIn(ExperimentalForeignApi::class)
private fun namesIn(folder: String): List<String> =
    NSFileManager.defaultManager
        .contentsOfDirectoryAtPath(folder, null)
        .orEmpty()
        .filterIsInstance<String>()

/** Copies the plaintext database at [source] into the budget's encrypted file, then records the key info beside it. */
@OptIn(ExperimentalForeignApi::class)
private fun IosBudgetPaths.seal(
    budgetId: String,
    source: String,
    sealedKey: SealedKey,
) {
    val sealed = sealedPath(budgetId)
    val next = "$sealed.new"
    val pending = path(budgetId) + PENDING_KEY_SUFFIX
    deleteWithSidecars(next)
    val plain = ActualDatabase(SqlCipherDriver("").open(source))
    try {
        SealedBudgetSql.exportSealed(plain, next, sealedKey.key)
        writeSynced(pending, sealedKey.keyInfo.encodeToByteArray(), "Could not save the encrypted budget copy.")
        deleteWithSidecars(sealed)
        if (rename(next, sealed) != 0 || rename(pending, keyInfoPath(budgetId)) != 0) {
            throw IOException("Could not save the encrypted budget copy.")
        }
    } catch (error: SQLiteException) {
        throw IOException("Could not save the encrypted budget copy.", error)
    } finally {
        plain.close()
        deleteWithSidecars(next)
        delete(pending)
    }
}

@OptIn(ExperimentalForeignApi::class)
private fun IosBudgetPaths.setAside(budgetId: String): List<String> {
    val kept =
        listOf(path(budgetId), sealedPath(budgetId), keyInfoPath(budgetId))
            .flatMap { base -> SIDECARS.map { base + it } }
            .filter { NSFileManager.defaultManager.fileExistsAtPath(it) }
    val moved = ArrayList<String>()
    try {
        kept.forEach {
            if (rename(it, it + PREVIOUS_SUFFIX) != 0) throw IOException("Could not keep the previous copy of this budget.")
            moved += it
        }
    } catch (error: IOException) {
        moved.forEach { rename(it + PREVIOUS_SUFFIX, it) }
        throw error
    }
    return kept
}

@OptIn(ExperimentalForeignApi::class)
private fun IosBudgetPaths.putBack(
    budgetId: String,
    kept: List<String>?,
) {
    if (kept == null) return
    removeNewCopies(budgetId)
    kept.sortedBy { it == path(budgetId) || it == sealedPath(budgetId) }.forEach { rename(it + PREVIOUS_SUFFIX, it) }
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
    val output = fopen(path, "wb") ?: throw IOException(failure)
    try {
        val length = bytes.size.toULong()
        val written = if (bytes.isEmpty()) 0uL else bytes.usePinned { fwrite(it.addressOf(0), 1uL, length, output) }
        if (written != length || fflush(output) != 0 || fsync(fileno(output)) != 0) throw IOException(failure)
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
