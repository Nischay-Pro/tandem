package app.tandemforactual.api.client

/** Reads text as a server address, with private-network HTTP allowed when the first byte is odd. */
object ServerUrlFuzzer {
    @JvmStatic
    fun fuzzerTestOneInput(data: ByteArray) {
        if (data.isEmpty()) return
        val allowLocal = data[0].toInt() and 1 == 1
        val text = data.copyOfRange(1, data.size).decodeToString()
        isLocalHttpHost(text)
        val url =
            try {
                parseServerUrl(text, allowLocal)
            } catch (e: TandemApiException) {
                check(e.httpStatus == null) { "A refused address carried HTTP status ${e.httpStatus}" }
                return
            }
        check(url.host.isNotBlank()) { "Accepted $text without a host" }
        check(url.user == null && url.password == null) { "Accepted $text with credentials" }
        val localHttp = allowLocal && url.protocol.name == "http" && isLocalHttpHost(url.host)
        check(url.protocol.name == "https" || localHttp) { "Accepted $text over ${url.protocol.name}" }
    }
}
