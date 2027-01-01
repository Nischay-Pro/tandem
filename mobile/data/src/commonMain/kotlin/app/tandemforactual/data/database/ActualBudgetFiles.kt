package app.tandemforactual.data.database

import app.tandemforactual.data.actual.ActualDatabase
import app.tandemforactual.data.inbox.toHex
import kotlinx.io.buffered
import kotlinx.io.files.Path
import kotlinx.io.files.SystemFileSystem
import kotlinx.io.files.SystemTemporaryDirectory
import kotlinx.io.readByteArray

/** How many set aside copies of a budget are kept. */
const val MAX_SET_ASIDE_COPIES = 3

/**
 * The device's copy of each Actual budget, one private, backup-excluded SQLite file per budget. Where [canSeal], an
 * encrypted budget's copy is a SQLCipher database instead, so it's never readable without the budget's key.
 */
interface ActualBudgetFiles {
    fun open(budgetId: String): ActualDatabase?

    fun install(
        budgetId: String,
        bytes: ByteArray,
    ): ActualDatabase

    /**
     * A private folder where a budget file can be written without ever being in memory. Whoever makes a file there
     * deletes it; one a crash left behind is deleted when the app next starts.
     */
    val scratchDirectory: String get() = SystemTemporaryDirectory.toString()

    /**
     * Installs the database in the file at [path] as the budget's copy, moving it so it's gone afterwards; with
     * [sealed], as an encrypted copy like [installSealed] makes.
     */
    fun installFile(
        budgetId: String,
        path: String,
        sealed: SealedKey? = null,
    ): ActualDatabase =
        if (sealed == null) {
            install(budgetId, takeWhole(path))
        } else {
            installSealed(budgetId, takeWhole(path), sealed.key, sealed.keyInfo)
        }

    /** Every budget with a copy here, set aside ones included. */
    val budgetIds: Set<String> get() = emptySet()

    /** Deletes the budget's copy, its encrypted form and every retired copy of it. */
    fun remove(budgetId: String)

    /** A copy of the budget's database that [write] makes at the path it's given, read back and then deleted. */
    fun snapshot(
        budgetId: String,
        write: (path: String) -> Unit,
    ): ByteArray

    /**
     * Moves a closed budget aside instead of deleting it, so a sync reset never discards local changes. Only the newest
     * [MAX_SET_ASIDE_COPIES] retired copies of each budget are kept.
     */
    fun retire(
        budgetId: String,
        label: String,
    )

    val spoiled: SpoiledCopies
        get() =
            object : SpoiledCopies {
                override fun discard(budgetId: String) = Unit

                override fun setAside(
                    budgetId: String,
                    label: String,
                ) = retire(budgetId, label)

                override val notices: Set<String> get() = emptySet()

                override fun forgetNotice(budgetId: String) = Unit
            }

    /** The copies [retire] moved aside, which [remove] deletes too. */
    fun setAsideCopies(budgetId: String): List<SetAsideCopy> = emptyList()

    /** Writes [db], this budget's open copy, to [path] as a plaintext database, as a backup needs it. */
    fun exportPlain(
        budgetId: String,
        db: ActualDatabase,
        path: String,
    ) = db.execute("VACUUM INTO ?", path)

    val canSeal: Boolean get() = false

    /** What [installSealed] saved beside an encrypted copy, or null when the copy isn't encrypted or doesn't exist. */
    fun sealedKeyInfo(budgetId: String): String? = null

    fun openSealed(
        budgetId: String,
        key: ByteArray,
    ): ActualDatabase? = null

    /** Saves downloaded [bytes] as an encrypted copy under [key], replacing any copy, with [keyInfo] beside it. */
    fun installSealed(
        budgetId: String,
        bytes: ByteArray,
        key: ByteArray,
        keyInfo: String,
    ): ActualDatabase = throw UnsupportedOperationException("Encrypted budget copies aren't supported here.")
}

/** The [key] an encrypted copy is sealed under, and the [keyInfo] saved beside it. */
class SealedKey(
    val key: ByteArray,
    val keyInfo: String,
)

private fun takeWhole(path: String): ByteArray {
    val file = Path(path)
    try {
        return SystemFileSystem.source(file).buffered().use { it.readByteArray() }
    } finally {
        SystemFileSystem.delete(file, mustExist = false)
    }
}

/** A copy moved aside; [keyInfo] is what was saved beside an encrypted one, which [open] needs the key for. */
class SetAsideCopy(
    val keyInfo: String?,
    val open: (key: ByteArray?) -> ActualDatabase,
)

/** The budgets that have a file among [copies] in the budget folder or among [retired] in its backup folder. */
internal fun budgetIdsOf(
    copies: List<String>,
    retired: List<String>,
): Set<String> =
    copies.filter { it.endsWith(".sqlite") || it.endsWith(".sqlite.sealed") }.mapTo(mutableSetOf()) { it.substringBefore(".sqlite") } +
        retired.filter { it.endsWith(".sqlite") }.map { it.substringBefore("-reset-") }

/** The file in the backup folder that keeps [budgetId] in [SpoiledCopies.notices]. */
internal fun unreadableNoticeName(budgetId: String): String = budgetFileName(budgetId).removeSuffix(".sqlite") + UNREADABLE_SUFFIX

/** The budgets with such a file among [retired] in the backup folder. */
internal fun unreadableNoticesOf(retired: List<String>): Set<String> =
    retired.filter { it.endsWith(UNREADABLE_SUFFIX) }.mapTo(mutableSetOf()) { it.removeSuffix(UNREADABLE_SUFFIX) }

private const val UNREADABLE_SUFFIX = ".unreadable"

/** Budget ids become file names, so only Actual's id characters are accepted. */
internal fun budgetFileName(budgetId: String): String {
    require(Regex("^[A-Za-z0-9-]{1,100}$").matches(budgetId)) { "Invalid budget id." }
    return "$budgetId.sqlite"
}

/** SQLCipher statements for moving an Actual budget between its plaintext and encrypted forms. */
object SealedBudgetSql {
    /** SQLCipher's raw key form, which skips its own key derivation. */
    fun rawKey(key: ByteArray): String = "x'${key.toHex()}'"

    /** Writes the plaintext database open on [plain] into a new encrypted database at [path]. */
    fun exportSealed(
        plain: ActualDatabase,
        path: String,
        key: ByteArray,
    ) = export(plain, path, rawKey(key))

    /** Writes the encrypted database open on [sealed] into a new plaintext database at [path]. */
    fun exportPlain(
        sealed: ActualDatabase,
        path: String,
    ) = export(sealed, path, "")

    private fun export(
        source: ActualDatabase,
        path: String,
        targetKey: String,
    ) {
        source.execute("ATTACH DATABASE ? AS tandem_export KEY ?", path, targetKey)
        try {
            source.query("SELECT sqlcipher_export('tandem_export')")
            val version = source.first("PRAGMA main.user_version")?.values?.firstOrNull() as? Long ?: 0L
            source.execute("PRAGMA tandem_export.user_version = $version")
        } finally {
            source.execute("DETACH DATABASE tandem_export")
        }
    }
}
