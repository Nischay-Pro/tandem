package app.tandemforactual.ui.core.format

private val HEADER_NAME = Regex("""[A-Za-z0-9!#$%&'*+.^_`|~-]+""")
private val RESERVED_HEADERS = setOf("host", "content-length", "transfer-encoding", "x-actual-token")

/** Headers written one per line as `Name: value`, or the first line that can't be read. Blank lines are skipped. */
internal fun parseServerHeaders(text: String): Result<Map<String, String>> {
    val headers = linkedMapOf<String, String>()
    val seenNames = hashSetOf<String>()
    val lines = text.lines().map { it.trim { ch -> ch == ' ' } }.filter(String::isNotEmpty)
    for (line in lines) {
        val name = line.substringBefore(':', "").trim { it == ' ' }
        if (!HEADER_NAME.matches(name)) {
            return Result.failure(IllegalArgumentException("Write each header as Name: value. “$line” isn’t."))
        }
        val normalizedName = name.lowercase()
        if (normalizedName in RESERVED_HEADERS) {
            return Result.failure(IllegalArgumentException("“$name” is managed by Tandem and can’t be set here."))
        }
        if (!seenNames.add(normalizedName)) {
            return Result.failure(IllegalArgumentException("Header “$name” appears more than once."))
        }
        val value = line.substringAfter(':').trim { it == ' ' }
        if (value.isEmpty()) {
            return Result.failure(IllegalArgumentException("Header “$name” needs a value."))
        }
        if (value.any { it < '\u0020' || it > '\u007E' }) {
            return Result.failure(IllegalArgumentException("Header “$name” can’t contain control or non-ASCII characters."))
        }
        headers[name] = value
    }
    return Result.success(headers)
}

/** The host of a server address, with any port; custom headers typed for one host never go to another. */
internal fun serverAddressHost(address: String): String =
    address
        .trim()
        .substringAfter("://")
        .substringBefore('/')
        .substringBefore('?')
        .substringBefore('#')
        .lowercase()

/** [headers] written back one per line as `Name: value`, the way [parseServerHeaders] reads them. */
internal fun formatServerHeaders(headers: Map<String, String>): String =
    headers.entries.joinToString("\n") { (name, value) -> "$name: $value" }
