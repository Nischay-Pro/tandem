package app.tandemforactual.data.actual

import app.tandemforactual.data.actual.ZipArchive.BITS_PER_BYTE
import app.tandemforactual.data.actual.ZipArchive.BYTE_MASK
import kotlinx.io.Source

/** Raw DEFLATE (RFC 1951) decoder that streams: it holds a 32 KB window, never the whole entry. */
internal object Inflater {
    private const val U16_MASK = 0xffff
    private const val MAX_CODE_LENGTH = 15
    private const val WINDOW_BYTES = 1 shl 15
    private const val WINDOW_MASK = WINDOW_BYTES - 1L
    private const val STORED_CHUNK_BYTES = 1 shl 16

    private const val STORED_BLOCK = 0
    private const val FIXED_BLOCK = 1
    private const val DYNAMIC_BLOCK = 2
    private const val BLOCK_TYPE_BITS = 2

    private const val END_OF_BLOCK = 256
    private const val FIRST_LENGTH_SYMBOL = 257
    private const val LITERAL_COUNT_BITS = 5
    private const val DISTANCE_COUNT_BITS = 5
    private const val CODE_LENGTH_COUNT_BITS = 4
    private const val MIN_CODE_LENGTH_CODES = 4
    private const val CODE_LENGTH_BITS = 3
    private const val CODE_LENGTH_ALPHABET = 19

    private const val REPEAT_PREVIOUS = 16
    private const val REPEAT_ZERO_SHORT = 17
    private const val REPEAT_PREVIOUS_BITS = 2
    private const val REPEAT_ZERO_SHORT_BITS = 3
    private const val REPEAT_ZERO_LONG_BITS = 7
    private const val MIN_SHORT_REPEAT = 3
    private const val MIN_LONG_REPEAT = 11

    private val lengthBase =
        intArrayOf(3, 4, 5, 6, 7, 8, 9, 10, 11, 13, 15, 17, 19, 23, 27, 31, 35, 43, 51, 59, 67, 83, 99, 115, 131, 163, 195, 227, 258)
    private val lengthExtra = intArrayOf(0, 0, 0, 0, 0, 0, 0, 0, 1, 1, 1, 1, 2, 2, 2, 2, 3, 3, 3, 3, 4, 4, 4, 4, 5, 5, 5, 5, 0)
    private val distBase =
        intArrayOf(
            1,
            2,
            3,
            4,
            5,
            7,
            9,
            13,
            17,
            25,
            33,
            49,
            65,
            97,
            129,
            193,
            257,
            385,
            513,
            769,
            1025,
            1537,
            2049,
            3073,
            4097,
            6145,
            8193,
            12289,
            16385,
            24577,
        )
    private val distExtra = intArrayOf(0, 0, 0, 0, 1, 1, 2, 2, 3, 3, 4, 4, 5, 5, 6, 6, 7, 7, 8, 8, 9, 9, 10, 10, 11, 11, 12, 12, 13, 13)
    private val codeLengthOrder = intArrayOf(16, 17, 18, 0, 8, 7, 9, 6, 10, 5, 11, 4, 12, 3, 13, 2, 14, 1, 15)

    private class Huffman(
        lengths: IntArray,
    ) {
        val counts = IntArray(MAX_CODE_LENGTH + 1)
        val symbols = IntArray(lengths.size)

        init {
            lengths.forEach { counts[it]++ }
            counts[0] = 0
            var left = 1
            for (length in 1..MAX_CODE_LENGTH) {
                left = left * 2 - counts[length]
                zipCheck(left >= 0, "over-subscribed huffman code")
            }
            val offsets = IntArray(MAX_CODE_LENGTH + 1)
            for (i in 1..MAX_CODE_LENGTH) offsets[i] = offsets[i - 1] + counts[i - 1]
            lengths.forEachIndexed { symbol, length -> if (length != 0) symbols[offsets[length]++] = symbol }
        }
    }

    private class Bits(
        private val source: Source,
        var remaining: Long,
    ) {
        private var buffer = 0
        private var count = 0

        fun nextByte(): Int {
            zipCheck(remaining > 0 && source.request(1), "truncated deflate data")
            remaining--
            return source.readByte().toInt() and BYTE_MASK
        }

        fun bits(n: Int): Int {
            while (count < n) {
                buffer = buffer or (nextByte() shl count)
                count += BITS_PER_BYTE
            }
            val value = buffer and ((1 shl n) - 1)
            buffer = buffer ushr n
            count -= n
            return value
        }

        fun copyTo(
            length: Int,
            out: Window,
        ) {
            zipCheck(length <= remaining, "truncated stored block")
            val chunk = ByteArray(minOf(length, STORED_CHUNK_BYTES))
            var left = length
            while (left > 0) {
                val read = source.readAtMostTo(chunk, 0, minOf(left, chunk.size))
                zipCheck(read > 0, "truncated stored block")
                out.append(chunk, read)
                left -= read
            }
            remaining -= length
        }

        fun alignToByte() {
            buffer = 0
            count = 0
        }

        fun decode(h: Huffman): Int {
            var code = 0
            var first = 0
            var index = 0
            for (len in 1..MAX_CODE_LENGTH) {
                code = code or bits(1)
                val c = h.counts[len]
                if (code - c < first) return h.symbols[index + (code - first)]
                index += c
                first += c
                first = first shl 1
                code = code shl 1
            }
            throw ZipFormatException("bad huffman code")
        }
    }

    /**
     * Inflates the [compressedSize] bytes at [input] into [emit], chunk by chunk, never past [expectedSize] bytes.
     * Returns how many of the compressed bytes the deflate stream left unread.
     */
    fun inflate(
        input: Source,
        compressedSize: Long,
        expectedSize: Long,
        emit: (ByteArray, Int, Int) -> Unit,
    ): Long {
        val out = Window(expectedSize, emit)
        val bits = Bits(input, compressedSize)
        do {
            val last = bits.bits(1)
            when (bits.bits(BLOCK_TYPE_BITS)) {
                STORED_BLOCK -> {
                    storedBlock(bits, out)
                }

                FIXED_BLOCK -> {
                    block(bits, out, FIXED_LITERALS, FIXED_DISTANCES)
                }

                DYNAMIC_BLOCK -> {
                    val (literals, distances) = dynamicTables(bits)
                    block(bits, out, literals, distances)
                }

                else -> {
                    throw ZipFormatException("bad block type")
                }
            }
        } while (last == 0)
        out.finish()
        return bits.remaining
    }

    private fun storedBlock(
        input: Bits,
        out: Window,
    ) {
        input.alignToByte()
        val len = input.nextByte() or (input.nextByte() shl BITS_PER_BYTE)
        val nlen = input.nextByte() or (input.nextByte() shl BITS_PER_BYTE)
        zipCheck(len == nlen.inv() and U16_MASK, "bad stored block")
        input.copyTo(len, out)
    }

    private val FIXED_LITERALS =
        Huffman(
            IntArray(288) {
                if (it < 144) {
                    8
                } else if (it < 256) {
                    9
                } else if (it < 280) {
                    7
                } else {
                    8
                }
            },
        )
    private val FIXED_DISTANCES = Huffman(IntArray(30) { 5 })

    private fun dynamicTables(input: Bits): Pair<Huffman, Huffman> {
        val hlit = input.bits(LITERAL_COUNT_BITS) + FIRST_LENGTH_SYMBOL
        val hdist = input.bits(DISTANCE_COUNT_BITS) + 1
        val hclen = input.bits(CODE_LENGTH_COUNT_BITS) + MIN_CODE_LENGTH_CODES
        val codeLengths = IntArray(CODE_LENGTH_ALPHABET)
        for (i in 0 until hclen) codeLengths[codeLengthOrder[i]] = input.bits(CODE_LENGTH_BITS)
        val codeTable = Huffman(codeLengths)
        val lengths = IntArray(hlit + hdist)
        var i = 0
        while (i < lengths.size) {
            val symbol = input.decode(codeTable)
            if (symbol < REPEAT_PREVIOUS) {
                lengths[i++] = symbol
            } else {
                val (value, repeat) = repeatedLength(input, symbol, lengths, i)
                zipCheck(i + repeat <= lengths.size, "too many lengths")
                repeat(repeat) { lengths[i++] = value }
            }
        }
        return Huffman(lengths.copyOfRange(0, hlit)) to Huffman(lengths.copyOfRange(hlit, lengths.size))
    }

    private fun repeatedLength(
        input: Bits,
        symbol: Int,
        lengths: IntArray,
        index: Int,
    ): Pair<Int, Int> =
        when (symbol) {
            REPEAT_PREVIOUS -> {
                zipCheck(index != 0, "repeat without length")
                lengths[index - 1] to MIN_SHORT_REPEAT + input.bits(REPEAT_PREVIOUS_BITS)
            }

            REPEAT_ZERO_SHORT -> {
                0 to MIN_SHORT_REPEAT + input.bits(REPEAT_ZERO_SHORT_BITS)
            }

            else -> {
                0 to MIN_LONG_REPEAT + input.bits(REPEAT_ZERO_LONG_BITS)
            }
        }

    private fun block(
        input: Bits,
        out: Window,
        literals: Huffman,
        distances: Huffman,
    ) {
        var symbol = input.decode(literals)
        while (symbol != END_OF_BLOCK) {
            if (symbol < END_OF_BLOCK) {
                out.append(symbol.toByte())
            } else {
                val index = symbol - FIRST_LENGTH_SYMBOL
                zipCheck(index < lengthBase.size, "bad length symbol")
                val length = lengthBase[index] + input.bits(lengthExtra[index])
                val distSymbol = input.decode(distances)
                zipCheck(distSymbol < distBase.size, "bad distance symbol")
                val distance = distBase[distSymbol] + input.bits(distExtra[distSymbol])
                out.copyBack(distance, length)
            }
            symbol = input.decode(literals)
        }
    }

    private class Window(
        private val limit: Long,
        private val emit: (ByteArray, Int, Int) -> Unit,
    ) {
        private val buffer = ByteArray(WINDOW_BYTES)
        private var total = 0L

        private fun slot(position: Long) = (position and WINDOW_MASK).toInt()

        fun append(b: Byte) {
            zipCheck(total < limit, "entry larger than declared")
            buffer[slot(total)] = b
            total++
            if (slot(total) == 0) emit(buffer, 0, WINDOW_BYTES)
        }

        fun append(
            src: ByteArray,
            length: Int,
        ) {
            for (i in 0 until length) append(src[i])
        }

        fun copyBack(
            distance: Int,
            length: Int,
        ) {
            zipCheck(distance <= total, "distance too far back")
            for (i in 0 until length) append(buffer[slot(total - distance)])
        }

        fun finish() {
            if (slot(total) != 0) emit(buffer, 0, slot(total))
        }
    }
}
