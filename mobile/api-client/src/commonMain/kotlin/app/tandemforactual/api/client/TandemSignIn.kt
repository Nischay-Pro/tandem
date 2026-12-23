package app.tandemforactual.api.client

import app.tandemforactual.data.store.budgetErasures
import app.tandemforactual.data.store.sharedPrincipal
import io.ktor.http.HttpStatusCode
import kotlinx.coroutines.sync.withLock
import kotlinx.serialization.json.JsonObject

suspend fun TandemApiClient.readActualLoginMethods(serverUrl: String): ActualLoginMethods {
    val client = ActualServerClient(serverHttp, parse(serverUrl).toString())
    val status = this.call(serverUrl) { client.status() }
    return ActualLoginMethods(
        apiKeys = client.actualRelease().apiKeys,
        bootstrapped = status.bootstrapped,
        loginMethod = status.loginMethods.firstOrNull { it.active }?.method,
        availableLoginMethods = status.loginMethods.map { ActualLoginMethodOption(it.method, it.displayName ?: it.method, it.active) },
    )
}

@Suppress("UNUSED_PARAMETER")
suspend fun TandemApiClient.signInWithPassword(
    serverUrl: String,
    password: String,
    deviceName: String,
): AuthenticatedDevice =
    sessionMutex.withLock {
        closeBudgets()
        val client = connect(serverUrl)
        call { client.signIn(password) }
        signedIn(serverUrl, client)
    }

/**
 * Asks Actual for the provider's sign-in page. Actual sends the browser back to [returnUrl] with `/openid-cb?token=`
 * appended. It takes only an address on its own host name or, over plain HTTP, on `localhost`.
 */
@Suppress("UNUSED_PARAMETER")
suspend fun TandemApiClient.startActualOpenIdSignIn(
    serverUrl: String,
    deviceName: String,
    codeChallenge: String,
    returnUrl: String,
): String =
    sessionMutex.withLock {
        val client = ActualServerClient(serverHttp, parse(serverUrl).toString())
        this.call(serverUrl) { client.startOpenId(returnUrl) }
    }

/**
 * Signs in with a [token] Actual accepts in place of a password: the session token OpenID sign-in returns, as
 * Actual's own web app uses it, or an API key made in Actual's security settings, which opens only its budgets.
 */
suspend fun TandemApiClient.signInWithToken(
    serverUrl: String,
    token: String,
): AuthenticatedDevice =
    sessionMutex.withLock {
        closeBudgets()
        val client = connect(serverUrl)
        client.token = token.trim()
        val account =
            call { client.signedInAccount() } ?: throw TandemApiException("invalid_credentials", HttpStatusCode.Unauthorized.value)
        signedIn(serverUrl, client, account)
    }

private suspend fun TandemApiClient.signedIn(
    serverUrl: String,
    client: ActualServerClient,
    account: JsonObject? = null,
): AuthenticatedDevice {
    val principalId = call { client.principal(sharedPrincipal(parse(serverUrl).host), account) }
    val budgetIds = call { client.listFiles() }.filter { !it.deleted }.mapNotNull { it.groupId }
    return AuthenticatedDevice(deviceId = newId(), principalId = principalId, budgetIds = budgetIds)
        .also { device = it }
}

internal fun TandemApiClient.parse(serverUrl: String) = parseServerUrl(serverUrl, allowInsecurePrivateNetwork)

internal suspend fun TandemApiClient.connect(serverUrl: String): ActualServerClient {
    val url = parse(serverUrl).toString().trimEnd('/')
    if (url != this.serverUrl) {
        server = null
        closeBudgets()
        forgetExtension()
        savedServerAnswers = null
        if (url != signedOutServerUrl) localServerUrl = null
    }
    signedOutServerUrl = null
    signedInErasures = budgetErasures.value
    return ActualServerClient(serverHttp, url).also {
        server = it
        this.serverUrl = url
        verifiedLocalServerUrl = null
    }
}
