package app.tandemforactual.api.client

/**
 * Planning sync for a budget when this server runs Tandem's extension service, otherwise null. Throws
 * [ExtensionSyncException] while the server can't say whether it does; it asks again after a growing pause.
 */
suspend fun TandemApiClient.planningTransport(budgetId: String): ExtensionSyncClient? {
    val url = serverUrl ?: return null
    val known = extension != null || discoverExtension(url)
    return if (known && extension?.planningMessages == true) {
        ExtensionSyncClient({ serverHttp }, url, budgetId) { server?.token }
    } else {
        null
    }
}

private suspend fun TandemApiClient.discoverExtension(url: String): Boolean {
    if (now() < extensionRetryAt) throw ExtensionSyncException(null)
    val answer = ExtensionSyncClient.capabilities(serverHttp, url)
    if (url != serverUrl) return false
    if (answer == null) {
        extensionBackoff = (extensionBackoff * 2).coerceIn(EXTENSION_RETRY_MIN_MILLIS, EXTENSION_RETRY_MAX_MILLIS)
        extensionRetryAt = now() + extensionBackoff
        throw ExtensionSyncException(null)
    }
    extension = answer
    extensionBackoff = 0
    return true
}

internal fun TandemApiClient.forgetExtension() {
    extension = null
    extensionRetryAt = 0
    extensionBackoff = 0
}

private const val EXTENSION_RETRY_MIN_MILLIS = 30_000L
private const val EXTENSION_RETRY_MAX_MILLIS = 15 * 60_000L
