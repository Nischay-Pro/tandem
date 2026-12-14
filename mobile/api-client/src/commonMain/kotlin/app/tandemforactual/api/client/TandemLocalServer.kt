package app.tandemforactual.api.client

import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.IO
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull

/** Sets the server's address on the home network or VPN, held to the same rules as the server address; blank removes it. */
fun TandemApiClient.setLocalServerUrl(value: String?) {
    localServerUrl = value?.takeIf { it.isNotBlank() }?.let { parse(it).toString().trimEnd('/') }
    if (verifiedLocalServerUrl != localServerUrl) useServerUrl()
}

/**
 * Sends requests to the local address while, within [timeoutMillis], it answers like the server address and then
 * accepts this session's token, and to the server address otherwise. Returns whether the local address is in use.
 */
suspend fun TandemApiClient.refreshLocalServer(timeoutMillis: Long = LOCAL_SERVER_CHECK_MILLIS): Boolean {
    val candidate = localServerUrl
    val session = server?.let { client -> client.token?.let { token -> client to token } }
    val main = serverUrl?.takeIf { it != candidate }
    if (candidate == null || session == null || main == null) {
        useServerUrl()
        return false
    }
    return probeLocalServer(candidate, session.first, session.second, main, timeoutMillis)
}

private suspend fun TandemApiClient.probeLocalServer(
    candidate: String,
    client: ActualServerClient,
    token: String,
    main: String,
    timeoutMillis: Long,
): Boolean {
    val probe = ActualServerClient(serverHttp, candidate).also { it.token = token }
    val liveTimeoutMillis = (timeoutMillis / 2).coerceAtLeast(1L)
    val confirmed = withTimeoutOrNull(timeoutMillis) { acceptsSession(main, probe, liveTimeoutMillis) } == true
    if (localServerUrl != candidate || server !== client) return isUsingLocalServer
    if (confirmed) {
        verifiedLocalServerUrl = candidate
        client.base = candidate
    } else {
        useServerUrl()
    }
    return confirmed
}

fun TandemApiClient.useExternalServerAfterLocalFailure() = useServerUrl()

private fun TandemApiClient.useServerUrl() {
    verifiedLocalServerUrl = null
    val url = serverUrl ?: return
    server?.base = url
}

private suspend fun TandemApiClient.acceptsSession(
    main: String,
    probe: ActualServerClient,
    liveTimeoutMillis: Long,
): Boolean =
    try {
        withContext(Dispatchers.IO) { answersLikeServer(main, probe.base, liveTimeoutMillis) && probe.validate() }
    } catch (error: CancellationException) {
        throw error
    } catch (_: Exception) {
        false
    }

private const val LOCAL_SERVER_CHECK_MILLIS = 3_000L
