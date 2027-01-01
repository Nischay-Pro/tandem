package app.tandemforactual.data.database

import android.content.Context
import android.util.AtomicFile
import androidx.sqlite.SQLiteDriver
import androidx.sqlite.SQLiteException
import androidx.sqlite.driver.bundled.BundledSQLiteDriver
import app.tandemforactual.data.actual.ActualDatabase
import java.io.File
import java.io.IOException
import java.io.RandomAccessFile
import kotlin.uuid.Uuid

private val lock = Any()

/**
 * Keeps each Actual budget in `noBackupFilesDir`, written atomically so an interrupted download leaves no partial file.
 * With a [sealedDriver], which opens SQLCipher databases under a raw key (an empty key opens plaintext), encrypted
 * budgets are kept encrypted; their plaintext only touches disk in a staging file deleted as soon as it's copied.
 */
class AndroidActualBudgetFiles(
    context: Context,
    private val driver: SQLiteDriver = BundledSQLiteDriver(),
    private val sealedDriver: ((rawKey: String) -> SQLiteDriver)? = null,
) : ActualBudgetFiles {
    private val paths = AndroidBudgetPaths(context.applicationContext.noBackupFilesDir.resolve("actual"))
    private val requiredSealedDriver: (String) -> SQLiteDriver
        get() = checkNotNull(sealedDriver) { "Encrypted budget copies aren't supported here." }

    init {
        synchronized(lock) { paths.prepareRoot() }
    }

    override val canSeal: Boolean get() = sealedDriver != null

    override val spoiled: SpoiledCopies = AndroidSpoiledCopies(paths)

    override fun open(budgetId: String): ActualDatabase? =
        paths
            .file(budgetId)
            .takeIf {
                it.isFile
            }?.let { ActualDatabase(driver.open(it.absolutePath)) }

    override val scratchDirectory: String get() = paths.scratchDirectory().absolutePath

    override fun install(
        budgetId: String,
        bytes: ByteArray,
    ): ActualDatabase = paths.staged(budgetId, bytes) { installFile(budgetId, it) }

    override fun installFile(
        budgetId: String,
        path: String,
        sealed: SealedKey?,
    ): ActualDatabase =
        synchronized(lock) {
            paths.ensureRoot()
            val staged = File(path)
            var kept: List<File>? = null
            var opened: ActualDatabase? = null
            try {
                checkStagedDatabase(path, driver)
                RandomAccessFile(staged, "r").use { it.fd.sync() }
                kept = paths.setAside(budgetId)
                if (sealed == null) {
                    if (!staged.renameTo(paths.file(budgetId))) throw IOException("Could not install the downloaded Actual database.")
                    opened = ActualDatabase(driver.open(paths.file(budgetId).absolutePath))
                } else {
                    paths.seal(budgetId, staged, sealed.key, sealed.keyInfo, requiredSealedDriver)
                    opened = checkNotNull(openSealed(budgetId, sealed.key)) { "Could not open the encrypted budget copy." }
                }
                opened
            } finally {
                deleteWithSidecars(staged)
                if (opened != null) paths.discard(kept) else paths.putBack(budgetId, kept)
            }
        }

    // Empty for an encrypted copy that lost its key details, which is then set aside like damaged ones.
    override fun sealedKeyInfo(budgetId: String): String? =
        synchronized(lock) {
            paths.sealedFile(budgetId).takeIf { it.isFile }?.let {
                paths
                    .keyInfoFile(budgetId)
                    .takeIf(File::isFile)
                    ?.readText()
                    .orEmpty()
            }
        }

    override fun openSealed(
        budgetId: String,
        key: ByteArray,
    ): ActualDatabase? {
        val sealed = paths.sealedFile(budgetId).takeIf { it.isFile } ?: return null
        return ActualDatabase(requiredSealedDriver(SealedBudgetSql.rawKey(key)).open(sealed.absolutePath))
    }

    override fun installSealed(
        budgetId: String,
        bytes: ByteArray,
        key: ByteArray,
        keyInfo: String,
    ): ActualDatabase = paths.staged(budgetId, bytes) { installFile(budgetId, it, SealedKey(key, keyInfo)) }

    override fun exportPlain(
        budgetId: String,
        db: ActualDatabase,
        path: String,
    ) = if (paths.sealedFile(budgetId).isFile) SealedBudgetSql.exportPlain(db, path) else db.execute("VACUUM INTO ?", path)

    override fun snapshot(
        budgetId: String,
        write: (path: String) -> Unit,
    ): ByteArray =
        synchronized(lock) {
            paths.ensureRoot()
            val copy = paths.snapshotFile(budgetId).apply { delete() }
            try {
                write(copy.absolutePath)
                copy.readBytes()
            } finally {
                deleteWithSidecars(copy)
            }
        }

    override val budgetIds: Set<String> get() = synchronized(lock) { paths.budgetIds() }

    override fun remove(budgetId: String) =
        synchronized(lock) {
            paths.removeCopies(budgetId)
            paths.retiredCopies(budgetId).forEach(paths::deleteRetired)
            spoiled.forgetNotice(budgetId)
        }

    override fun retire(
        budgetId: String,
        label: String,
    ) = synchronized(lock) {
        val made = paths.retire(budgetId, label)
        // The copy just made goes last, whatever the clock put in its name.
        paths
            .retiredCopies(budgetId)
            .sortedWith(compareBy({ it == made }, { it.name }))
            .dropLast(MAX_SET_ASIDE_COPIES)
            .forEach(paths::deleteRetired)
    }

    override fun setAsideCopies(budgetId: String): List<SetAsideCopy> =
        paths.retiredCopies(budgetId).map { copy ->
            SetAsideCopy(File(copy.path + ".key").takeIf { it.isFile }?.readText()) { key ->
                val from = if (key == null) driver else requiredSealedDriver(SealedBudgetSql.rawKey(key))
                ActualDatabase(from.open(copy.absolutePath))
            }
        }
}

private class AndroidSpoiledCopies(
    private val paths: AndroidBudgetPaths,
) : SpoiledCopies {
    override fun discard(budgetId: String) = synchronized(lock) { paths.removeCopies(budgetId) }

    override fun setAside(
        budgetId: String,
        label: String,
    ) = synchronized(lock) {
        paths.retire(budgetId, label)
        notice(budgetId).writeText("")
    }

    override val notices: Set<String> get() = synchronized(lock) { unreadableNoticesOf(paths.backups.names()) }

    override fun forgetNotice(budgetId: String) {
        synchronized(lock) { notice(budgetId).delete() }
    }

    private fun notice(budgetId: String): File = paths.backups.resolve(unreadableNoticeName(budgetId))
}

private class AndroidBudgetPaths(
    val root: File,
) {
    val backups = root.resolve("backups")

    fun file(budgetId: String): File = root.resolve(budgetFileName(budgetId))

    fun sealedFile(budgetId: String): File = File(file(budgetId).path + ".sealed")

    fun keyInfoFile(budgetId: String): File = File(file(budgetId).path + ".key")

    fun scratchDirectory(): File =
        root
            .resolve("scratch")
            .resolve(PROCESS_RUN)
            .also { check(it.isDirectory || it.mkdirs() || it.isDirectory) { "Could not create the budget scratch directory." } }

    fun snapshotFile(budgetId: String): File = File(file(budgetId).path + SNAPSHOT)

    fun retire(
        budgetId: String,
        label: String,
    ): File {
        val backup = backups.apply { mkdirs() }.resolve("$budgetId-${budgetFileName(label)}")
        val sealed = sealedFile(budgetId).isFile
        val source = if (sealed) sealedFile(budgetId) else file(budgetId)
        if (!source.isFile) return backup
        val info = keyInfoFile(budgetId)
        // Copied first, so a stop at any point leaves the key details with whichever place has the copy.
        if (sealed && info.isFile) info.copyTo(File(backup.path + ".key"), overwrite = true)
        sidecarSuffixes.forEach { suffix ->
            val from = File(source.path + suffix)
            if (from.exists()) check(from.renameTo(File(backup.path + suffix))) { "Could not keep a backup of this budget." }
        }
        removeCopies(budgetId)
        return backup
    }

    fun removeCopies(budgetId: String) {
        root.list { _, name -> name.startsWith(file(budgetId).name) && name.endsWith(PREVIOUS_SUFFIX) }?.forEach { File(root, it).delete() }
        removeNewCopies(budgetId)
    }

    fun retiredCopies(budgetId: String): List<File> {
        budgetFileName(budgetId)
        return backups
            .listFiles { candidate -> candidate.name.startsWith("$budgetId-reset-") && candidate.name.endsWith(".sqlite") }
            .orEmpty()
            .toList()
    }

    fun deleteRetired(copy: File) {
        deleteWithSidecars(copy)
        File(copy.path + ".key").delete()
    }

    fun ensureRoot() = check(root.isDirectory || root.mkdirs() || root.isDirectory) { "Could not create the budget storage directory." }

    /** A staging file left by a crash holds a decrypted budget, so it goes before anything new is written. */
    fun prepareRoot() {
        ensureRoot()
        root.resolve("scratch").listFiles { candidate -> candidate.name != PROCESS_RUN }?.forEach(File::deleteRecursively)
        recoverPrevious(root)
        root.listFiles { candidate -> candidate.name.contains(STAGING) }?.forEach(::deleteWithSidecars)
    }
}

private fun File.names(): List<String> = list().orEmpty().toList()

private fun AndroidBudgetPaths.budgetIds(): Set<String> = budgetIdsOf(root.names(), backups.names())

private fun AndroidBudgetPaths.removeNewCopies(budgetId: String) {
    deleteWithSidecars(file(budgetId))
    deleteWithSidecars(sealedFile(budgetId))
    keyInfoFile(budgetId).delete()
}

/** Moves the budget's current copy aside, so it comes back if the new one can't be moved in. */
private fun AndroidBudgetPaths.setAside(budgetId: String): List<File> {
    val kept =
        listOf(file(budgetId), sealedFile(budgetId), keyInfoFile(budgetId))
            .flatMap { base -> sidecarSuffixes.map { File(base.path + it) } }
            .filter { it.exists() }
    val moved = ArrayList<File>()
    try {
        kept.forEach {
            if (!it.renameTo(File(it.path + PREVIOUS_SUFFIX))) throw IOException("Could not keep the previous copy of this budget.")
            moved += it
        }
    } catch (error: IOException) {
        moved.forEach { File(it.path + PREVIOUS_SUFFIX).renameTo(it) }
        throw error
    }
    return kept
}

private fun AndroidBudgetPaths.putBack(
    budgetId: String,
    kept: List<File>?,
) {
    if (kept == null) return
    removeNewCopies(budgetId)
    kept
        .sortedBy {
            it.path == file(budgetId).path || it.path == sealedFile(budgetId).path
        }.forEach { File(it.path + PREVIOUS_SUFFIX).renameTo(it) }
}

private fun AndroidBudgetPaths.discard(kept: List<File>?) = kept.orEmpty().forEach { File(it.path + PREVIOUS_SUFFIX).delete() }

/** After a crash during a swap, the previous copy of each budget comes back unless the new one made it. */
private fun recoverPrevious(root: File) {
    val plan = planSwapRecovery(root.list().orEmpty().toList())
    plan.delete.forEach { File(root, it).delete() }
    plan.finish.forEach { File(root, it).renameTo(File(root, it.removeSuffix(".next"))) }
    plan.restore.forEach { File(root, it).renameTo(File(root, it.removeSuffix(PREVIOUS_SUFFIX))) }
}

/** Writes [bytes] to a scratch file for [install], which moves it away; whatever is left of it is deleted. */
private fun AndroidBudgetPaths.staged(
    budgetId: String,
    bytes: ByteArray,
    install: (String) -> ActualDatabase,
): ActualDatabase {
    budgetFileName(budgetId)
    val staging = File(scratchDirectory(), "$budgetId-${Uuid.random()}.sqlite")
    try {
        staging.writeBytes(bytes)
        return install(staging.absolutePath)
    } finally {
        deleteWithSidecars(staging)
    }
}

/** Copies the plaintext database at [source] into the budget's encrypted file, then records [keyInfo] beside it. */
private fun AndroidBudgetPaths.seal(
    budgetId: String,
    source: File,
    key: ByteArray,
    keyInfo: String,
    sealedDriver: (rawKey: String) -> SQLiteDriver,
) {
    val sealed = sealedFile(budgetId)
    val next = File(sealed.path + ".new")
    val pending = File(sealedFile(budgetId).path.removeSuffix(".sealed") + PENDING_KEY_SUFFIX)
    deleteWithSidecars(next)
    val plain = ActualDatabase(sealedDriver("").open(source.absolutePath))
    try {
        SealedBudgetSql.exportSealed(plain, next.absolutePath, key)
        writeAtomically(pending) { it.write(keyInfo.encodeToByteArray()) }
        deleteWithSidecars(sealed)
        if (!next.renameTo(sealed) ||
            !pending.renameTo(keyInfoFile(budgetId))
        ) {
            throw IOException("Could not save the encrypted budget copy.")
        }
    } catch (error: SQLiteException) {
        throw IOException("Could not save the encrypted budget copy.", error)
    } finally {
        plain.close()
        deleteWithSidecars(next)
        pending.delete()
    }
}

private fun deleteWithSidecars(file: File) {
    sidecarSuffixes.forEach { File(file.path + it).delete() }
}

private fun writeAtomically(
    target: File,
    write: (java.io.OutputStream) -> Unit,
) {
    val destination = AtomicFile(target)
    val output = destination.startWrite()
    var finished = false
    try {
        write(output)
        destination.finishWrite(output)
        finished = true
    } finally {
        if (!finished) destination.failWrite(output)
    }
}

private val sidecarSuffixes = listOf("", "-wal", "-shm", "-journal")

/** This run's own scratch folder: a new object only deletes the folders earlier runs left behind. */
private val PROCESS_RUN = Uuid.random().toString()
private const val STAGING = ".staging"
private const val SNAPSHOT = ".snapshot$STAGING"
