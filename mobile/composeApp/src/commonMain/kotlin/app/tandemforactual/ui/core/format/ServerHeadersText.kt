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
        val value = line.substringAfter(':').trim { it == ' ' }
        val problem = headerLineProblem(line, name, value, seenNames)
        if (problem != null) return Result.failure(ServerHeadersProblem(problem))
        headers[name] = value
    }
    return Result.success(headers)
}

private fun headerLineProblem(
    line: String,
    name: String,
    value: String,
    seenNames: MutableSet<String>,
): UiText? {
    val normalizedName = name.lowercase()
    return when {
        !HEADER_NAME.matches(name) -> uiText(Res.string.headers_invalid_line, line)
        normalizedName in RESERVED_HEADERS -> uiText(Res.string.headers_reserved, name)
        !seenNames.add(normalizedName) -> uiText(Res.string.headers_duplicate, name)
        value.isEmpty() -> uiText(Res.string.headers_missing_value, name)
        value.any { it < '\u0020' || it > '\u007E' } -> uiText(Res.string.headers_invalid_characters, name)
        else -> null
    }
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
