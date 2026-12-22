package app.tandemforactual.api.client

import app.tandemforactual.data.actual.ActualEditException
import app.tandemforactual.data.actual.ActualSyncException
import app.tandemforactual.data.actual.InvalidTransactionRequestException
import app.tandemforactual.data.actual.UnsupportedRuleException
import app.tandemforactual.data.store.BudgetReadOnlyException
import app.tandemforactual.data.store.INVALID_REQUEST
import io.ktor.client.HttpClient
import io.ktor.client.HttpClientConfig
import io.ktor.client.network.sockets.ConnectTimeoutException
import io.ktor.client.network.sockets.SocketTimeoutException
import io.ktor.client.plugins.HttpRequestTimeoutException
import io.ktor.client.plugins.HttpTimeout
import io.ktor.client.plugins.defaultRequest
import io.ktor.client.request.header
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.IO
import kotlinx.coroutines.withContext
import kotlinx.io.IOException

private const val CONNECT_TIMEOUT_MILLIS = 15_000L
private const val SOCKET_TIMEOUT_MILLIS = 60_000L
private const val REQUEST_TIMEOUT_MILLIS = 10 * 60_000L
internal const val HTTP_FORBIDDEN = 403
internal const val HTTP_UNPROCESSABLE = 422

/** The platform's HTTP engine with limits, so a stalled server fails the call instead of holding it forever. */
fun actualHttpClient(): HttpClient = platformHttpClient { actualLimits() }

/** Redirects stay unfollowed, so a sign-in token or password is only ever sent to the address the user entered. */
internal fun HttpClientConfig<*>.actualLimits() {
    followRedirects = false
    install(HttpTimeout) {
        connectTimeoutMillis = CONNECT_TIMEOUT_MILLIS
        socketTimeoutMillis = SOCKET_TIMEOUT_MILLIS
        requestTimeoutMillis = REQUEST_TIMEOUT_MILLIS
    }
}

/** A client that adds [headers] to every request, sharing this client's engine; this one itself when there are none. */
internal fun HttpClient.withHeaders(headers: Map<String, String>): HttpClient =
    if (headers.isEmpty()) {
        this
    } else {
        config { defaultRequest { headers.forEach { (name, value) -> header(name, value) } } }
    }

/** Runs a call to Actual; when the local address in use stops answering, later calls go to the server address. */
internal suspend fun <T> TandemApiClient.call(
    requestServerUrl: String? = activeServerUrl,
    block: suspend () -> T,
): T {
    val local = requestServerUrl.takeIf { isUsingLocalServer && it == activeServerUrl }
    return try {
        callActual(
            requestServerUrl?.let { runCatching { parseServerUrl(it, allowInsecurePrivateNetwork).host }.getOrNull() },
            block,
        )
    } catch (error: TandemApiException) {
        if (local != null && local == activeServerUrl && error.errorCode in LOCAL_SERVER_LOST) useExternalServerAfterLocalFailure()
        throw error
    }
}

private val LOCAL_SERVER_LOST = setOf("address_unreachable", "server_timeout", "certificate_untrusted")

/** Runs a call to Actual and reports its failures with Tandem's error codes. */
internal suspend fun <T> callActual(
    requestHost: String? = null,
    block: suspend () -> T,
): T = callActual(requestHost, ::isPlatformTimeoutFailure, block)

internal suspend fun <T> callActual(
    requestHost: String?,
    platformTimeoutDetector: (Throwable) -> Boolean,
    block: suspend () -> T,
): T {
    val refusalsBefore = requestHost?.let(TrustedCertificates::refusalsFor)
    return budgetWork(
        failed = { error ->
            actualFailure(error, platformTimeoutDetector) {
                requestHost != null && TrustedCertificates.refusalsFor(requestHost) != refusalsBefore
            }
        },
    ) { withContext(Dispatchers.IO) { block() } }
}

private fun actualFailure(
    error: Exception,
    platformTimeoutDetector: (Throwable) -> Boolean,
    certificateRefused: () -> Boolean,
): TandemApiException =
    when (error) {
        is TandemApiException -> error
        is BudgetReadOnlyException -> TandemApiException(READ_ONLY_ERROR, HTTP_FORBIDDEN, error)
        is ActualEditException -> TandemApiException(error.code ?: INVALID_REQUEST, HTTP_UNPROCESSABLE, error, error.message)
        is UnsupportedRuleException -> TandemApiException("rule_unsupported", HTTP_UNPROCESSABLE, error)
        is ActualServerException -> serverFailure(error, platformTimeoutDetector, certificateRefused)
        is ActualSyncException -> TandemApiException(error.reason.replace('-', '_'), null, error)
        is InvalidTransactionRequestException -> TandemApiException(INVALID_REQUEST, HTTP_UNPROCESSABLE, error, error.message)
        is IOException -> TandemApiException(networkFailureCode(error, platformTimeoutDetector, certificateRefused), null, error)
        else -> TandemApiException(if (certificateRefused()) "certificate_untrusted" else "unexpected_error", null, error)
    }

private fun serverFailure(
    error: ActualServerException,
    platformTimeoutDetector: (Throwable) -> Boolean,
    certificateRefused: () -> Boolean,
): TandemApiException {
    val cause = error.cause
    val code =
        if (error.reason == "network-failure" && cause is IOException) {
            networkFailureCode(cause, platformTimeoutDetector, certificateRefused)
        } else {
            serverErrorCode(error.reason)
        }
    return TandemApiException(code, error.httpStatus, error)
}

private fun networkFailureCode(
    error: IOException,
    platformTimeoutDetector: (Throwable) -> Boolean,
    certificateRefused: () -> Boolean,
): String =
    when {
        error.isTimeout() || platformTimeoutDetector(error) -> "server_timeout"
        certificateRefused() -> "certificate_untrusted"
        else -> "address_unreachable"
    }

private fun IOException.isTimeout(): Boolean =
    this is ConnectTimeoutException || this is HttpRequestTimeoutException || this is SocketTimeoutException

/** The error code of an edit refused because the budget is read-only on this device. */
const val READ_ONLY_ERROR = "read_only"

private fun serverErrorCode(reason: String): String =
    when (reason) {
        "invalid-password" -> "invalid_credentials"
        "unauthorized", "token-expired" -> "sign_in_expired"
        "budget-unavailable", "file-not-found" -> "budget_unavailable"
        "encrypted-budget" -> "encrypted_budget"
        "file-has-reset" -> "file_has_reset"
        "file-has-new-key" -> "file_has_new_key"
        "Invalid redirect URL" -> "invalid_return_url"
        "not-found", "network-failure" -> "address_unreachable"
        else -> if (reason.startsWith("bank-sync-")) "bank_sync_failed" else reason.replace('-', '_')
    }
