package app.tandemforactual.data.actual

import java.io.ByteArrayOutputStream
import kotlinx.io.Buffer

internal fun inflateBytes(
    data: ByteArray,
    expectedSize: Long,
): ByteArray {
    val out = ByteArrayOutputStream()
    Inflater.inflate(
        Buffer().apply { write(data) },
        data.size.toLong(),
        expectedSize,
    ) { chunk, from, length -> out.write(chunk, from, length) }
    return out.toByteArray()
}
