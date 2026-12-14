package app.tandemforactual.watch.link

internal fun isPublicPoint(key: ByteArray): Boolean = key.size == PUBLIC_KEY_BYTES && key[0] == UNCOMPRESSED_POINT

/** Compares in time that depends only on the lengths. */
internal fun ByteArray.sameAs(other: ByteArray): Boolean =
    size == other.size && indices.fold(0) { diff, i -> diff or (this[i].toInt() xor other[i].toInt()) } == 0

internal fun intBytes(value: Int): ByteArray =
    ByteArray(Int.SIZE_BYTES) {
        (value shr (Byte.SIZE_BITS * (Int.SIZE_BYTES - 1 - it))).toByte()
    }

internal fun longBytes(value: Long): ByteArray =
    ByteArray(Long.SIZE_BYTES) {
        (value shr (Byte.SIZE_BITS * (Long.SIZE_BYTES - 1 - it))).toByte()
    }

internal fun ByteArray.toHex(): String = joinToString("") { (it.toInt() and BYTE_MASK).toString(HEX_RADIX).padStart(2, '0') }

internal fun isLinkId(text: String): Boolean = text.length == LINK_ID_BYTES * 2 && text.all { it in '0'..'9' || it in 'a'..'f' }

internal fun isPakeNumbers(vararg numbers: ByteArray): Boolean = numbers.all { it.size <= PAKE_NUMBER_BYTES }
