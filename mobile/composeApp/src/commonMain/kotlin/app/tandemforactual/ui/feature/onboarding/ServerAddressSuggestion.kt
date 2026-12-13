package app.tandemforactual.ui.feature.onboarding

import app.tandemforactual.api.client.isLocalHttpHost
import app.tandemforactual.ui.core.SCHEME_SEPARATOR
import app.tandemforactual.ui.core.format.UiText
import app.tandemforactual.ui.core.format.uiText
import app.tandemforactual.ui.core.state.AppRoute
import app.tandemforactual.ui.generated.resources.Res
import app.tandemforactual.ui.generated.resources.setup_address_home_network
import app.tandemforactual.ui.generated.resources.setup_address_used_before
import app.tandemforactual.ui.generated.resources.setup_public_http_warning
import app.tandemforactual.ui.generated.resources.setup_secure_connection
import org.jetbrains.compose.resources.StringResource

internal data class ServerAddressSuggestion(
    val address: String,
    val detail: StringResource,
    val recent: Boolean,
)

internal fun completeServerAddress(value: String): String {
    val address = value.trim().trimEnd('/')
    if (address.isEmpty() || SCHEME_SEPARATOR in address) return address
    val host =
        address
            .substringBefore('/')
            .let { if (it.startsWith("[")) it.substringBefore(']') + "]" else it.substringBeforeLast(':') }
    return (if (isLocalHttpHost(host)) "http://" else "https://") + address
}

internal fun recentServerAddresses(saved: String): List<String> = saved.lines().map(String::trim).filter(String::isNotEmpty)

internal fun rememberRecentServerAddress(
    saved: String,
    address: String,
): String {
    val cleaned = address.trim().trimEnd('/')
    if (cleaned.isEmpty()) return saved
    return (listOf(cleaned) + recentServerAddresses(saved).filterNot { it.equals(cleaned, ignoreCase = true) })
        .take(MAX_RECENT_SERVER_ADDRESSES)
        .joinToString("\n")
}

internal fun serverAddressSuggestions(
    input: String,
    recent: List<String>,
): List<ServerAddressSuggestion> {
    val typed = input.trim().trimEnd('/')
    val needle = typed.substringAfter(SCHEME_SEPARATOR).lowercase()
    val recentMatches =
        recent
            .filter { !it.equals(typed, ignoreCase = true) && it.substringAfter(SCHEME_SEPARATOR).lowercase().contains(needle) }
            .map { ServerAddressSuggestion(it, Res.string.setup_address_used_before, recent = true) }
    val completed = completeServerAddress(typed)
    val completion =
        if (typed.isNotEmpty() && SCHEME_SEPARATOR !in typed && serverAddressIsValid(completed)) {
            ServerAddressSuggestion(
                completed,
                if (completed.startsWith("http://")) Res.string.setup_address_home_network else Res.string.setup_secure_connection,
                recent = false,
            )
        } else {
            null
        }
    return (recentMatches + listOfNotNull(completion)).distinctBy { it.address.lowercase() }.take(MAX_SERVER_ADDRESS_SUGGESTIONS)
}

private const val MAX_RECENT_SERVER_ADDRESSES = 5

private const val MAX_SERVER_ADDRESS_SUGGESTIONS = 3

/** The signed-in server's address to put back once the person leaves a server change without signing in there. */
internal fun abandonedServerAddressFix(
    route: AppRoute,
    typed: String,
    connected: String?,
): String? {
    if (route == AppRoute.SERVER_ADDRESS || route == AppRoute.SIGN_IN) return null
    val address = connected?.let(::cleanServerAddress)?.takeIf(String::isNotEmpty) ?: return null
    return address.takeUnless { it.trimEnd('/').equals(typed.trim().trimEnd('/'), ignoreCase = true) }
}

internal fun cleanServerAddress(value: String): String =
    value.trim().takeUnless { it.equals("https://budget.example.com", ignoreCase = true) }.orEmpty()

internal fun shouldCheckActualLoginMethods(
    serverUrl: String,
    serverUrlFocused: Boolean,
): Boolean = serverAddressIsValid(serverUrl) && !serverUrlFocused

internal fun serverAddressMayBeInsecure(value: String): Boolean {
    val address = value.trim().lowercase()
    if (!address.startsWith("http://")) return false
    val authority =
        address
            .removePrefix("http://")
            .substringBefore('/')
            .substringBefore('?')
            .substringBefore('#')
    val host =
        (if (authority.startsWith("[")) authority.substringAfter('[').substringBefore(']') else authority.substringBefore(':'))
            .removePrefix("www.")
            .trim()
    if (host.isBlank()) return false
    if (isLocalHttpHost(host)) return false
    if (host == "localhost" || host.endsWith(".localhost")) return false
    return true
}

internal fun signInHttpTransportWarning(serverUrl: String): UiText? =
    if (serverAddressMayBeInsecure(serverUrl)) {
        uiText(Res.string.setup_public_http_warning)
    } else {
        null
    }
