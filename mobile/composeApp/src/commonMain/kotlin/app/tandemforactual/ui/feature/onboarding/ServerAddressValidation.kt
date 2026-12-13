package app.tandemforactual.ui.feature.onboarding

import app.tandemforactual.ui.core.SCHEME_SEPARATOR

private const val MAX_PORT = 65_535

internal fun serverAddressIsValid(value: String): Boolean {
    val address = value.trim()
    if (address.isBlank() || address.any(Char::isWhitespace)) return false
    val scheme =
        when {
            address.startsWith("https://", ignoreCase = true) -> "https"
            address.startsWith("http://", ignoreCase = true) -> "http"
            else -> return false
        }
    val authority =
        address
            .substring(scheme.length + SCHEME_SEPARATOR.length)
            .substringBefore('/')
            .substringBefore('?')
            .substringBefore('#')
    if (authority.isBlank() || '@' in authority) return false
    val (host, portText) = (if (authority.startsWith("[")) bracketedHostAndPort(authority) else plainHostAndPort(authority)) ?: return false
    return (portText == null || portText.toIntOrNull()?.let { it in 1..MAX_PORT } == true) && host.isNotBlank()
}

private fun bracketedHostAndPort(authority: String): Pair<String, String?>? {
    val closingBracket = authority.indexOf(']')
    if (closingBracket <= 1) return null
    val host = authority.substring(1, closingBracket)
    val suffix = authority.substring(closingBracket + 1)
    val valid = (suffix.isEmpty() || suffix.startsWith(':')) && host.all(::isIpv6Character)
    return if (valid) host to suffix.takeIf { it.isNotEmpty() }?.drop(1) else null
}

private fun isIpv6Character(character: Char): Boolean = character.isDigit() || character.lowercaseChar() in 'a'..'f' || character in ":."

private fun plainHostAndPort(authority: String): Pair<String, String?>? {
    if (authority.count { it == ':' } > 1) return null
    val separator = authority.lastIndexOf(':')
    val host = if (separator >= 0) authority.substring(0, separator) else authority
    val portText = if (separator >= 0) authority.substring(separator + 1) else null
    val strayDots = host.startsWith('.') || host.endsWith('.') || ".." in host
    val badCharacter = host.any { !(it.isLetterOrDigit() || it in ".-") }
    return if (host.isBlank() || strayDots || badCharacter) null else host to portText
}
