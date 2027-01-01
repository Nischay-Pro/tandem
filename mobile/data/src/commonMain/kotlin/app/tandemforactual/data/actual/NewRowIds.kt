package app.tandemforactual.data.actual

import kotlin.uuid.Uuid

/** What a row that comes with an entry or an edit is to it. */
internal enum class RowRole { OTHER_SIDE, LINE, PAYEE, CREATED, IMPORTED }

/** The entry the device added as [rowId], however often it is sent. */
internal fun entrySource(rowId: String) = "entry\u0000$rowId"

/** One edit of an entry, however often it is sent. */
internal fun editSource(operationId: String) = "edit\u0000$operationId"

/** Applies [block] so that what it creates has the same ids however often the edit [operationId] is sent. */
fun <T> ActualWriter.sentAs(
    operationId: String?,
    block: () -> T,
): T = rowIds.from(operationId?.let(::editSource), block)

/**
 * Names the rows that come with an entry or an edit after it, so that sending it again writes the same rows and a server
 * that takes an earlier send late merges the two instead of adding to them.
 */
internal class NewRowIds(
    private val writer: ActualWriter,
) {
    private var source: String? = null

    fun <T> from(
        source: String?,
        block: () -> T,
    ): T {
        val outer = this.source
        this.source = source
        try {
            return block()
        } finally {
            this.source = outer
        }
    }

    /** A random id without a source, or when a row already has the derived one: a new row never takes an old id. */
    fun next(
        role: RowRole,
        part: String,
        table: String = "transactions",
    ): String = derived(role, part)?.takeUnless { has(table, it) } ?: writer.uuid()

    /** The transaction an earlier send of this import added for the file's row at [place], deleted since or not. */
    fun imported(place: Int): String? = derived(RowRole.IMPORTED, "$place")?.takeIf { has("transactions", it) }

    /** The id of a payee made for the entry, the same whatever the case of its name. */
    fun payee(name: String): String = next(RowRole.PAYEE, name.lowercase(), "payees")

    /** The id of a record an edit creates in [table], told apart by [part] from others it creates there. */
    fun created(
        part: String,
        table: String,
    ): String = next(RowRole.CREATED, "$table:$part", table)

    private fun derived(
        role: RowRole,
        part: String,
    ): String? = source?.let { uuidOf("$it\u0000${role.name}\u0000$part") }

    private fun has(
        table: String,
        id: String,
    ) = writer.db.first("SELECT id FROM $table WHERE id = ?", id) != null

    /** The first 128 bits of a SHA-256, marked as a version 8 UUID. */
    private fun uuidOf(name: String): String {
        val bytes = Sha256.digest(name.encodeToByteArray()).copyOf(Uuid.SIZE_BYTES)
        bytes.mark(VERSION_BYTE, VERSION_KEPT, VERSION_EIGHT)
        bytes.mark(VARIANT_BYTE, VARIANT_KEPT, VARIANT_RFC)
        return Uuid.fromByteArray(bytes).toString()
    }

    private fun ByteArray.mark(
        index: Int,
        kept: Int,
        marked: Int,
    ) {
        this[index] = (this[index].toInt() and kept or marked).toByte()
    }
}

private const val VERSION_BYTE = 6
private const val VERSION_KEPT = 0x0f
private const val VERSION_EIGHT = 0x80
private const val VARIANT_BYTE = 8
private const val VARIANT_KEPT = 0x3f
private const val VARIANT_RFC = 0x80
