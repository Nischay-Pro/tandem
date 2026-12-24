package app.tandemforactual.data.database

import android.content.Context
import android.util.AtomicFile
import androidx.sqlite.SQLiteDriver
import androidx.sqlite.driver.bundled.BundledSQLiteDriver
import app.tandemforactual.data.actual.ActualDatabase
import java.io.File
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
            try {
                RandomAccessFile(staged, "r").use { it.fd.sync() }
                paths.removeCopies(budgetId)
                if (sealed == null) {
                    check(staged.renameTo(paths.file(budgetId))) { "Could not install the downloaded Actual database." }
                } else {
                    paths.seal(budgetId, staged, sealed.key, sealed.keyInfo, requiredSealedDriver)
                }
            } finally {
                deleteWithSidecars(staged)
            }
            if (sealed == null) {
                ActualDatabase(driver.open(paths.file(budgetId).absolutePath))
            } else {
                checkNotNull(openSealed(budgetId, sealed.key)) { "Could not open the encrypted budget copy." }
            }
        }

    override fun sealedKeyInfo(budgetId: String): String? =
        paths.keyInfoFile(budgetId).takeIf { it.isFile && paths.sealedFile(budgetId).isFile }?.readText()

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

    override fun remove(budgetId: String) =
        synchronized(lock) {
            paths.removeCopies(budgetId)
            paths.retiredCopies(budgetId).forEach(paths::deleteRetired)
        }

    override fun retire(
        budgetId: String,
        label: String,
    ) = synchronized(lock) { paths.retire(budgetId, label) }

    override fun setAsideCopies(budgetId: String): List<SetAsideCopy> =
        paths.retiredCopies(budgetId).map { copy ->
            SetAsideCopy(File(copy.path + ".key").takeIf { it.isFile }?.readText()) { key ->
                val from = if (key == null) driver else requiredSealedDriver(SealedBudgetSql.rawKey(key))
                ActualDatabase(from.open(copy.absolutePath))
            }
        }
}

private class AndroidBudgetPaths(
    private val root: File,
) {
    private val backups = root.resolve("backups")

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
    ) {
        val previous = retiredCopies(budgetId)
        val backup = backups.apply { mkdirs() }.resolve("$budgetId-${budgetFileName(label)}")
        val sealed = sealedFile(budgetId).isFile
        val source = if (sealed) sealedFile(budgetId) else file(budgetId)
        if (!source.isFile) return
        sidecarSuffixes.forEach { suffix ->
            val from = File(source.path + suffix)
            if (from.exists()) check(from.renameTo(File(backup.path + suffix))) { "Could not keep a backup of this budget." }
        }
        val info = keyInfoFile(budgetId)
        if (sealed && info.isFile) {
            check(info.renameTo(File(backup.path + ".key"))) { "Could not keep a backup of this budget." }
        }
        removeCopies(budgetId)
        previous.filter { it.path != backup.path }.forEach(::deleteRetired)
    }

    fun removeCopies(budgetId: String) {
        deleteWithSidecars(file(budgetId))
        deleteWithSidecars(sealedFile(budgetId))
        keyInfoFile(budgetId).delete()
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
        root.listFiles { candidate -> candidate.name.contains(STAGING) }?.forEach(::deleteWithSidecars)
    }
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
    deleteWithSidecars(next)
    val plain = ActualDatabase(sealedDriver("").open(source.absolutePath))
    try {
        SealedBudgetSql.exportSealed(plain, next.absolutePath, key)
    } finally {
        plain.close()
    }
    deleteWithSidecars(sealed)
    check(next.renameTo(sealed)) { "Could not save the encrypted budget copy." }
    deleteWithSidecars(next)
    writeAtomically(keyInfoFile(budgetId)) { it.write(keyInfo.encodeToByteArray()) }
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
