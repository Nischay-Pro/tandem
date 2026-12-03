package app.tandemforactual.ui.core.format

import app.tandemforactual.ui.generated.resources.Res
import app.tandemforactual.ui.generated.resources.headers_duplicate
import app.tandemforactual.ui.generated.resources.headers_invalid_characters
import app.tandemforactual.ui.generated.resources.headers_invalid_line
import app.tandemforactual.ui.generated.resources.headers_missing_value
import app.tandemforactual.ui.generated.resources.headers_reserved

private val HEADER_NAME = Regex("""[A-Za-z0-9!#$%&'*+.^_`|~-]+""")
private val RESERVED_HEADERS = setOf("host", "content-length", "transfer-encoding", "x-actual-token")

/** Why header text can't be read, in words the person can act on. */
internal class ServerHeadersProblem(
    val problem: UiText,
) : IllegalArgumentException()

/** The reason [parseServerHeaders] gave for rejecting the text, or null when it was read. */
internal fun Result<Map<String, String>>.headersProblem(): UiText? = (exceptionOrNull() as? ServerHeadersProblem)?.problem

/** Headers written one per line as `Name: value`, or the first line that can't be read. Blank lines are skipped. */
internal fun parseServerHeaders(text: String): Result<Map<String, String>> {
    val headers = linkedMapOf<String, String>()
    val seenNames = hashSetOf<String>()
    val lines = text.lines().map { it.trim { ch -> ch == ' ' } }.filter(String::isNotEmpty)
    for (line in lines) {
        val name = line.substringBefore(':', "").trim { it == ' ' }
        if (!HEADER_NAME.matches(name)) {
            return Result.failure(ServerHeadersProblem(uiText(Res.string.headers_invalid_line, line)))
        }
        val normalizedName = name.lowercase()
        if (normalizedName in RESERVED_HEADERS) {
            return Result.failure(ServerHeadersProblem(uiText(Res.string.headers_reserved, name)))
        }
        if (!seenNames.add(normalizedName)) {
            return Result.failure(ServerHeadersProblem(uiText(Res.string.headers_duplicate, name)))
        }
        val value = line.substringAfter(':').trim { it == ' ' }
        if (value.isEmpty()) {
            return Result.failure(ServerHeadersProblem(uiText(Res.string.headers_missing_value, name)))
        }
        if (value.any { it < '\u0020' || it > '\u007E' }) {
            return Result.failure(ServerHeadersProblem(uiText(Res.string.headers_invalid_characters, name)))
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
