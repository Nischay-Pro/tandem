package app.tandemforactual.data.planning

import kotlinx.io.EOFException
import kotlinx.io.Sink
import kotlinx.io.Source
import kotlinx.io.readByteArray

/** What became of opening a sealed backup. */
internal enum class Unsealed {
    DONE,
    WRONG_PASSPHRASE,
    DAMAGED,
}

/**
 * A sealed budget backup, version 2: `TNDMBK02`, the PBKDF2 iteration count and salt, then the zip in chunks of at most
 * 1 MiB. Each chunk is a final mark, its length, a fresh nonce and its AES-256-GCM ciphertext, which also authenticates
 * the header, the chunk's number and the final mark, so a file can't be cut off, reordered or repeated unnoticed.
 */
internal object BackupSeal {
    val PREFIX = "TNDMBK".encodeToByteArray()
    val MAGIC = "TNDMBK02".encodeToByteArray()
    const val CHUNK_BYTES = 1 shl 20
    private const val IDENTITY = "tandem-budget-backup/v2"
    private const val SALT_BYTES = 16
    private const val IV_BYTES = 12
    private const val TAG_BYTES = 16
    private const val CHUNK_OVERHEAD = 1 + Int.SIZE_BYTES + IV_BYTES + TAG_BYTES
    private const val MORE: Byte = 0
    private const val FINAL: Byte = 1

    /** The size of [plain] bytes once sealed, at most. */
    fun sealedSize(plain: Int): Int = MAGIC.size + Int.SIZE_BYTES + SALT_BYTES + plain + (plain / CHUNK_BYTES + 1) * CHUNK_OVERHEAD

    /** Seals what is written to it and hands the result to [out]; [finish] must be called once, after the last write. */
    class Writer(
        passphrase: String,
        private val out: (ByteArray) -> Unit,
    ) {
        private val chunk = ByteArray(CHUNK_BYTES)
        private var filled = 0
        private var index = 0
        private val cipher: PlanningCipher
        private val header: ByteArray

        init {
            val salt = BudgetBackupFile.newSalt(SALT_BYTES)
            cipher = PlanningCipher(BudgetBackupFile.key(passphrase, salt, BudgetBackupFile.ITERATIONS))
            header = header(BudgetBackupFile.ITERATIONS, salt)
            out(header)
        }

        fun write(bytes: ByteArray) {
            var at = 0
            while (at < bytes.size) {
                // A full chunk waits for more to come, so the last one is known to be the last.
                if (filled == CHUNK_BYTES) seal(MORE)
                val count = minOf(CHUNK_BYTES - filled, bytes.size - at)
                bytes.copyInto(chunk, filled, at, at + count)
                filled += count
                at += count
            }
        }

        fun finish() = seal(FINAL)

        private fun seal(mark: Byte) {
            val (iv, sealed) = cipher.seal(chunk.copyOf(filled), identity(header, index, mark))
            out(byteArrayOf(mark) + BudgetBackupFile.intBytes(sealed.size) + iv + sealed)
            index++
            filled = 0
        }
    }

    /** Opens the sealed file [source] reads into [sink], one chunk at a time. */
    fun open(
        source: Source,
        passphrase: String,
        sink: Sink,
    ): Unsealed =
        try {
            source.skip(MAGIC.size.toLong())
            val iterations = source.readInt()
            val salt = source.readByteArray(SALT_BYTES)
            if (iterations in BudgetBackupFile.MIN_ITERATIONS..BudgetBackupFile.MAX_ITERATIONS) {
                val keys = passphraseSpellings(passphrase).asSequence().map { BudgetBackupFile.key(it, salt, iterations) }
                openChunks(source, sink, header(iterations, salt), keys)
            } else {
                Unsealed.DAMAGED
            }
        } catch (_: EOFException) {
            Unsealed.DAMAGED
        }

    private fun openChunks(
        source: Source,
        sink: Sink,
        header: ByteArray,
        keys: Sequence<ByteArray>,
    ): Unsealed {
        var chunk = Chunk.read(source) ?: return Unsealed.DAMAGED
        val cipher =
            keys.map(::PlanningCipher).firstOrNull { chunk.open(it, header, 0) != null } ?: return Unsealed.WRONG_PASSPHRASE
        var index = 0
        while (true) {
            sink.write(chunk.open(cipher, header, index) ?: return Unsealed.DAMAGED)
            if (chunk.mark == FINAL) break
            chunk = Chunk.read(source) ?: return Unsealed.DAMAGED
            index++
        }
        sink.flush()
        return if (source.exhausted()) Unsealed.DONE else Unsealed.DAMAGED
    }

    private class Chunk(
        val mark: Byte,
        private val iv: ByteArray,
        private val sealed: ByteArray,
    ) {
        fun open(
            cipher: PlanningCipher,
            header: ByteArray,
            index: Int,
        ): ByteArray? =
            try {
                cipher.open(iv, sealed, identity(header, index, mark))
            } catch (_: Exception) {
                null
            }

        companion object {
            fun read(source: Source): Chunk? {
                val mark = source.readByte()
                val length = source.readInt()
                if (mark !in MORE..FINAL || length !in TAG_BYTES..CHUNK_BYTES + TAG_BYTES) return null
                return Chunk(mark, source.readByteArray(IV_BYTES), source.readByteArray(length))
            }
        }
    }

    private fun header(
        iterations: Int,
        salt: ByteArray,
    ) = MAGIC + BudgetBackupFile.intBytes(iterations) + salt

    private fun identity(
        header: ByteArray,
        index: Int,
        mark: Byte,
    ) = "$IDENTITY|${header.toHexString()}|$index|$mark"
}
