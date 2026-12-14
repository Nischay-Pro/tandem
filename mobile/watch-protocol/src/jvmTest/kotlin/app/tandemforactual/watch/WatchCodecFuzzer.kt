package app.tandemforactual.watch

/** Decodes bytes as each Data Layer message and the saved queue, and checks that what decodes encodes to bytes that decode. */
object WatchCodecFuzzer {
    @JvmStatic
    fun fuzzerTestOneInput(data: ByteArray) {
        WatchCodec.decodeSummary(data)?.let { summary ->
            val encoded = WatchCodec.encode(summary)
            check(encoded.size <= WatchCodec.MAX_SUMMARY_BYTES) { "Encoded a summary in ${encoded.size} bytes" }
            checkNotNull(WatchCodec.decodeSummary(encoded)) { "An encoded summary didn't decode" }
        }
        WatchCodec.decodeQuickAdd(data)?.let { checkStable(it, WatchCodec::encodeQuickAdd, WatchCodec::decodeQuickAdd) }
        WatchCodec.decodeResult(data)?.let { checkStable(it, WatchCodec::encodeResult, WatchCodec::decodeResult) }
        val queue = WatchCodec.decodeQueue(data.decodeToString())
        check(WatchCodec.decodeQueue(WatchCodec.encodeQueue(queue)) == queue) { "The queue changed when encoded and decoded" }
    }
}

private fun <T : Any> checkStable(
    value: T,
    encode: (T) -> ByteArray,
    decode: (ByteArray) -> T?,
) {
    val encoded = encode(value)
    val decoded = checkNotNull(decode(encoded)) { "Encoded bytes didn't decode" }
    check(encode(decoded).contentEquals(encoded)) { "The bytes changed when decoded and encoded again" }
}
