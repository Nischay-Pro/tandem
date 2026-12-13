package app.tandemforactual.data.actual

internal object Sha256 {
    private val k =
        intArrayOf(
            0x428a2f98,
            0x71374491,
            -0x4a3f0431,
            -0x164a245b,
            0x3956c25b,
            0x59f111f1,
            -0x6dc07d5c,
            -0x54e3a12b,
            -0x27f85568,
            0x12835b01,
            0x243185be,
            0x550c7dc3,
            0x72be5d74,
            -0x7f214e02,
            -0x6423f959,
            -0x3e640e8c,
            -0x1b64963f,
            -0x1041b87a,
            0x0fc19dc6,
            0x240ca1cc,
            0x2de92c6f,
            0x4a7484aa,
            0x5cb0a9dc,
            0x76f988da,
            -0x67c1aeae,
            -0x57ce3993,
            -0x4ffcd838,
            -0x40a68039,
            -0x391ff40d,
            -0x2a586eb9,
            0x06ca6351,
            0x14292967,
            0x27b70a85,
            0x2e1b2138,
            0x4d2c6dfc,
            0x53380d13,
            0x650a7354,
            0x766a0abb,
            -0x7e3d36d2,
            -0x6d8dd37b,
            -0x5d40175f,
            -0x57e599b5,
            -0x3db47490,
            -0x3893ae5d,
            -0x2e6d17e7,
            -0x2966f9dc,
            -0xbf1ca7b,
            0x106aa070,
            0x19a4c116,
            0x1e376c08,
            0x2748774c,
            0x34b0bcb5,
            0x391c0cb3,
            0x4ed8aa4a,
            0x5b9cca4f,
            0x682e6ff3,
            0x748f82ee,
            0x78a5636f,
            -0x7b3787ec,
            -0x7338fdf8,
            -0x6f410006,
            -0x5baf9315,
            -0x41065c09,
            -0x398e870e,
        )

    private const val BYTE_MASK = 0xff
    private const val HEX_RADIX = 16
    private const val BITS_PER_BYTE = 8
    private const val WORD_BYTES = 4
    private const val WORD_BITS = 32
    private const val BLOCK_BYTES = 64
    private const val BLOCK_WORDS = 16
    private const val ROUNDS = 64
    private const val LENGTH_BYTES = 8
    private const val DIGEST_BYTES = 32
    private const val PADDING_MARK = 0x80

    fun hex(input: String): String =
        digest(input.encodeToByteArray()).joinToString("") { (it.toInt() and BYTE_MASK).toString(HEX_RADIX).padStart(2, '0') }

    fun digest(input: ByteArray): ByteArray {
        val h = intArrayOf(0x6a09e667, -0x4498517b, 0x3c6ef372, -0x5ab00ac6, 0x510e527f, -0x64fa9774, 0x1f83d9ab, 0x5be0cd19)
        val padded = padded(input)
        val w = IntArray(ROUNDS)
        for (block in padded.indices step BLOCK_BYTES) {
            for (t in 0 until BLOCK_WORDS) w[t] = bigEndianWord(padded, block + t * WORD_BYTES)
            for (t in BLOCK_WORDS until ROUNDS) w[t] = scheduleWord(w, t)
            compress(h, w)
        }
        return ByteArray(DIGEST_BYTES) { (h[it / WORD_BYTES] ushr (WORD_BITS - BITS_PER_BYTE * (it % WORD_BYTES + 1))).toByte() }
    }

    /** [input], a one bit, zeros, and its length in bits, filling whole blocks. */
    private fun padded(input: ByteArray): ByteArray {
        val bitLength = input.size.toLong() * BITS_PER_BYTE
        val padded = ByteArray((input.size + 1 + LENGTH_BYTES + BLOCK_BYTES - 1) / BLOCK_BYTES * BLOCK_BYTES)
        input.copyInto(padded)
        padded[input.size] = PADDING_MARK.toByte()
        for (i in 0 until LENGTH_BYTES) padded[padded.size - 1 - i] = (bitLength ushr (BITS_PER_BYTE * i)).toByte()
        return padded
    }

    private fun bigEndianWord(
        bytes: ByteArray,
        offset: Int,
    ): Int = (0 until WORD_BYTES).fold(0) { word, i -> (word shl BITS_PER_BYTE) or (bytes[offset + i].toInt() and BYTE_MASK) }

    private fun scheduleWord(
        w: IntArray,
        t: Int,
    ): Int {
        val back15 = w[t - 15]
        val back2 = w[t - 2]
        val s0 = back15.rotateRight(7) xor back15.rotateRight(18) xor (back15 ushr 3)
        val s1 = back2.rotateRight(17) xor back2.rotateRight(19) xor (back2 ushr 10)
        val word = w[t - 16] + s0 + w[t - 7] + s1
        return word
    }

    private fun compress(
        h: IntArray,
        w: IntArray,
    ) {
        var (a, b, c, d) = h
        var e = h[4]
        var f = h[5]
        var g = h[6]
        var hh = h[7]
        for (t in 0 until ROUNDS) {
            val t1 = hh + (e.rotateRight(6) xor e.rotateRight(11) xor e.rotateRight(25)) + ((e and f) xor (e.inv() and g)) + k[t] + w[t]
            val t2 = (a.rotateRight(2) xor a.rotateRight(13) xor a.rotateRight(22)) + ((a and b) xor (a and c) xor (b and c))
            hh = g
            g = f
            f = e
            e = d + t1
            d = c
            c = b
            b = a
            a = t1 + t2
        }
        intArrayOf(a, b, c, d, e, f, g, hh).forEachIndexed { i, word -> h[i] += word }
    }
}
