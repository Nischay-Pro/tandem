package app.tandemforactual.api.client

import io.ktor.http.URLDecodeException
import io.ktor.http.URLParserException
import io.ktor.http.Url

private const val IPV4_OCTETS = 4
private val IPV4_OCTET_VALUES = 0..255
private const val PRIVATE_CLASS_A = 10
private const val PRIVATE_CLASS_B = 172
private val PRIVATE_CLASS_B_SECOND = 16..31
private const val PRIVATE_CLASS_C = 192
private const val PRIVATE_CLASS_C_SECOND = 168
private const val LOOPBACK = 127
private const val LINK_LOCAL = 169
private const val LINK_LOCAL_SECOND = 254
private const val IPV6_GROUPS = 8
internal const val HEX_RADIX = 16
private const val MAX_HEXTET_LENGTH = 4
private val IPV6_UNIQUE_LOCAL = 0xfc00..0xfdff
private val IPV6_LINK_LOCAL = 0xfe80..0xfebf

internal fun parseServerUrl(
    value: String,
    allowInsecurePrivateNetwork: Boolean,
): Url {
    val address = value.trim().trimEnd('/')
    val hasExplicitHost =
        address
            .substringAfter("://", missingDelimiterValue = "")
            .substringBefore('/')
            .substringBefore('?')
            .substringBefore('#')
            .isNotBlank()
    val url = urlOrInvalid(address)
    val secure = url.protocol.name == "https"
    val allowedLocalHttp = allowInsecurePrivateNetwork && url.protocol.name == "http" && isLocalHttpHost(url.host)
    val hasHost = hasExplicitHost && url.host.isNotBlank()
    val hasCredentials = url.user != null || url.password != null
    val allowedScheme = secure || allowedLocalHttp
    if (!hasHost || !allowedScheme || hasCredentials) {
        throw TandemApiException("invalid-server-url")
    }
    return url
}

private fun urlOrInvalid(address: String): Url {
    val failure =
        try {
            return Url(address)
        } catch (error: URLParserException) {
            error
        } catch (error: URLDecodeException) {
            error
        }
    throw TandemApiException("invalid-server-url", cause = failure)
}

fun isLocalHttpHost(value: String): Boolean {
    val host =
        value
            .lowercase()
            .removePrefix("[")
            .removeSuffix("]")
            .removeSuffix(".")
    val octets = host.split('.')
    return when {
        host == "localhost" || host == "::1" || host.endsWith(".localhost") -> true
        octets.size == IPV4_OCTETS && octets.all { it.isNotEmpty() && it.all(Char::isDigit) } -> isPrivateIpv4(octets)
        !host.contains(':') || '%' in host -> false
        else -> ipv6FirstSegment(host)?.let { it in IPV6_UNIQUE_LOCAL || it in IPV6_LINK_LOCAL } == true
    }
}

private fun isPrivateIpv4(parts: List<String>): Boolean {
    val octets = parts.mapNotNull(::ipv4Octet)
    return octets.size == IPV4_OCTETS && isPrivateIpv4Prefix(octets[0], octets[1])
}

private fun ipv4Octet(part: String): Int? =
    part
        .takeUnless { it.length > 1 && it.startsWith('0') }
        ?.toIntOrNull()
        ?.takeIf { it in IPV4_OCTET_VALUES }

private fun isPrivateIpv4Prefix(
    first: Int,
    second: Int,
): Boolean =
    first == PRIVATE_CLASS_A ||
        (first == PRIVATE_CLASS_B && second in PRIVATE_CLASS_B_SECOND) ||
        (first == PRIVATE_CLASS_C && second == PRIVATE_CLASS_C_SECOND) ||
        first == LOOPBACK ||
        (first == LINK_LOCAL && second == LINK_LOCAL_SECOND)

private fun ipv6FirstSegment(host: String): Int? {
    val compression = host.indexOf("::")
    return when {
        compression < 0 -> fullIpv6FirstSegment(host)
        compression != host.lastIndexOf("::") -> null
        else -> compressedIpv6FirstSegment(host)
    }
}

private fun fullIpv6FirstSegment(host: String): Int? {
    val groups = host.split(':')
    return if (groups.size == IPV6_GROUPS && groups.all { it.isIpv6Hextet() }) groups.first().toIntOrNull(HEX_RADIX) else null
}

private fun compressedIpv6FirstSegment(host: String): Int? {
    val (left, right) = host.split("::", limit = 2)
    val leftGroups = left.split(':').filter(String::isNotEmpty)
    val groups = leftGroups + right.split(':').filter(String::isNotEmpty)
    val valid = groups.isNotEmpty() && groups.size < IPV6_GROUPS && groups.all { it.isIpv6Hextet() }
    return if (valid) leftGroups.firstOrNull()?.toInt(HEX_RADIX) else null
}

private fun String.isIpv6Hextet(): Boolean = length in 1..MAX_HEXTET_LENGTH && all { it.isDigit() || it.lowercaseChar() in 'a'..'f' }
