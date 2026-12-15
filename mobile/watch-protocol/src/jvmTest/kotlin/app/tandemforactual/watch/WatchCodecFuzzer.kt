package app.tandemforactual.watch

/** Decodes bytes as a summary and as the saved queue, and checks that what decodes encodes to bytes that decode. */
object WatchCodecFuzzer {
    @JvmStatic
    fun fuzzerTestOneInput(data: ByteArray) {
        WatchCodec.decodeSummary(data)?.let { summary ->
            val encoded = WatchCodec.encode(summary)
            check(encoded.size <= WatchCodec.MAX_SUMMARY_BYTES) { "Encoded a summary in ${encoded.size} bytes" }
            checkNotNull(WatchCodec.decodeSummary(encoded)) { "An encoded summary didn't decode" }
        }
        val queue = WatchCodec.decodeQueue(data.decodeToString())
        check(WatchCodec.decodeQueue(WatchCodec.encodeQueue(queue)) == queue) { "The queue changed when encoded and decoded" }
    }
}
