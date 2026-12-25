package app.tandemforactual.data.actual

import kotlin.test.Test
import kotlin.test.assertFailsWith
import kotlin.test.assertTrue

class InflaterCodesTest {
    private fun packed(vararg fields: Pair<Int, Int>): ByteArray {
        val bits = ArrayList<Int>()
        fields.forEach { (value, width) -> repeat(width) { bits += (value shr it) and 1 } }
        return ByteArray((bits.size + 7) / 8) { byte ->
            (0 until 8).sumOf { bit -> (bits.getOrElse(byte * 8 + bit) { 0 }) shl bit }.toByte()
        }
    }

    @Test
    fun anOverSubscribedCodeIsRefused() {
        val block = packed(1 to 1, 2 to 2, 0 to 5, 0 to 5, 0 to 4, 1 to 3, 1 to 3, 1 to 3, 1 to 3)
        val failure = assertFailsWith<ZipFormatException> { inflateBytes(block, 10L) }
        assertTrue(failure.message.orEmpty().contains("over-subscribed"))
    }
}
