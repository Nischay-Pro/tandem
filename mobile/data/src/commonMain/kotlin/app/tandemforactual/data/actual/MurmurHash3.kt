package app.tandemforactual.data.actual

private const val C1 = -0x3361d2af
private const val C2 = 0x1b873593
private const val ROUND_ADD = -0x19ab949c
private const val ROUND_MULTIPLIER = 5
private const val BLOCK_ROTATION = 15
private const val HASH_ROTATION = 13
private const val FINAL_MULTIPLIER_1 = -0x7a143595
private const val FINAL_MULTIPLIER_2 = -0x3d4d51cb
private const val FINAL_SHIFT_HALF = 16
private const val FINAL_SHIFT_MIDDLE = 13
private const val BLOCK_CHARS = 4
private const val BYTE_MASK = 0xff
private const val BITS_PER_BYTE = 8
private const val UNSIGNED_32_MASK = 0xffffffffL

/** MurmurHash3 (x86, 32-bit, seed 0) over a string's low byte per character, as the `murmurhash` package Actual uses. */
internal fun murmurHash3(key: String): Long {
    var h = 0
    val remainder = key.length % BLOCK_CHARS
    val blocks = key.length - remainder
    for (i in 0 until blocks step BLOCK_CHARS) {
        h = h xor scrambled(littleEndian(key, i, BLOCK_CHARS))
        h = h.rotateLeft(HASH_ROTATION)
        h = h * ROUND_MULTIPLIER + ROUND_ADD
    }
    if (remainder > 0) h = h xor scrambled(littleEndian(key, blocks, remainder))
    h = h xor key.length
    h = h xor (h ushr FINAL_SHIFT_HALF)
    h *= FINAL_MULTIPLIER_1
    h = h xor (h ushr FINAL_SHIFT_MIDDLE)
    h *= FINAL_MULTIPLIER_2
    h = h xor (h ushr FINAL_SHIFT_HALF)
    return h.toLong() and UNSIGNED_32_MASK
}

private fun littleEndian(
    key: String,
    start: Int,
    count: Int,
): Int = (0 until count).fold(0) { word, i -> word or ((key[start + i].code and BYTE_MASK) shl (BITS_PER_BYTE * i)) }

private fun scrambled(block: Int): Int = (block * C1).rotateLeft(BLOCK_ROTATION) * C2
