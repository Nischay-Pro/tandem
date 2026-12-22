package app.tandemforactual.ui.core.session

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.Saver
import androidx.compose.runtime.saveable.listSaver
import androidx.compose.runtime.setValue
import app.tandemforactual.api.client.createOpenIdCallbackState
import app.tandemforactual.api.client.createOpenIdPkceProof
import app.tandemforactual.ui.core.OPEN_ID_PROOF_TTL_MILLIS

/** Short-lived proof for one browser round trip. Saved instance state restores it; credentials do not. */
internal class OpenIdLoginProofState(
    private val nowEpochMillis: () -> Long,
) {
    private var pendingVerifier: String? = null
    private var pendingCallbackState: String? = null
    private var pendingServerUrl: String? = null
    private var pendingAddsServer by mutableStateOf(false)
    private var expiresAtEpochMillis: Long = 0

    /** Whether a browser sign-in for "Add another server" is still waiting for its answer. */
    val addsServer: Boolean get() = pendingAddsServer

    /** The state of the browser sign-in still waiting for its answer. */
    val waitingState: String? get() = pendingCallbackState

    fun begin(
        serverUrl: String,
        addsServer: Boolean = false,
    ): OpenIdLoginRequestProof {
        val proof = createOpenIdPkceProof()
        val callbackState = createOpenIdCallbackState()
        pendingVerifier = proof.codeVerifier
        pendingCallbackState = callbackState
        pendingServerUrl = serverUrl.trim()
        pendingAddsServer = addsServer
        expiresAtEpochMillis = nowEpochMillis() + OPEN_ID_PROOF_TTL_MILLIS
        return OpenIdLoginRequestProof(proof.codeChallenge, callbackState)
    }

    fun takeVerifierForCallback(
        serverUrl: String,
        callbackState: String,
    ): String? {
        expireIfNeeded()
        return when {
            pendingCallbackState != callbackState -> {
                null
            }

            pendingServerUrl != serverUrl.trim() -> {
                clear()
                null
            }

            else -> {
                pendingVerifier.also { clear() }
            }
        }
    }

    /** The server a browser sign-in for "Add another server" is adding, when [callbackState] answers one. */
    fun addedServerFor(callbackState: String): String? {
        expireIfNeeded()
        return pendingServerUrl.takeIf { pendingAddsServer && pendingCallbackState == callbackState }
    }

    /** Drops a sign-in that has waited too long, and says whether it did. */
    fun expireIfNeeded(): Boolean {
        val now = nowEpochMillis()
        val expired = now >= expiresAtEpochMillis || expiresAtEpochMillis - now > OPEN_ID_PROOF_TTL_MILLIS
        return (pendingVerifier != null && expired).also { if (it) clear() }
    }

    fun remainingTtlMillis(): Long {
        expireIfNeeded()
        return if (pendingVerifier == null) 0 else (expiresAtEpochMillis - nowEpochMillis()).coerceAtLeast(0)
    }

    fun clear() {
        pendingVerifier = null
        pendingCallbackState = null
        pendingServerUrl = null
        pendingAddsServer = false
        expiresAtEpochMillis = 0
    }

    internal fun saveTransientSnapshot(): List<String> =
        listOf(
            pendingVerifier.orEmpty(),
            pendingServerUrl.orEmpty(),
            pendingCallbackState.orEmpty(),
            expiresAtEpochMillis.toString(),
            pendingAddsServer.toString(),
        )

    companion object {
        private const val VERIFIER_FIELD = 0
        private const val SERVER_URL_FIELD = 1
        private const val CALLBACK_STATE_FIELD = 2
        private const val EXPIRES_AT_FIELD = 3
        private const val ADDS_SERVER_FIELD = 4

        fun saver(nowEpochMillis: () -> Long): Saver<OpenIdLoginProofState, Any> =
            listSaver(
                save = { state -> state.saveTransientSnapshot() },
                restore = { saved -> restoreTransientSnapshot(saved, nowEpochMillis) },
            )

        internal fun restoreTransientSnapshot(
            saved: List<String>,
            nowEpochMillis: () -> Long,
        ): OpenIdLoginProofState =
            OpenIdLoginProofState(nowEpochMillis).apply {
                pendingVerifier = saved.getOrNull(VERIFIER_FIELD)?.takeIf(String::isNotEmpty)
                pendingServerUrl = saved.getOrNull(SERVER_URL_FIELD)?.takeIf(String::isNotEmpty)
                pendingCallbackState = saved.getOrNull(CALLBACK_STATE_FIELD)?.takeIf(String::isNotEmpty)
                expiresAtEpochMillis = saved.getOrNull(EXPIRES_AT_FIELD)?.toLongOrNull() ?: 0
                pendingAddsServer = saved.getOrNull(ADDS_SERVER_FIELD) == "true"
                if (pendingVerifier == null || pendingServerUrl == null || pendingCallbackState == null) {
                    clear()
                } else {
                    expireIfNeeded()
                }
            }
    }
}

internal data class OpenIdLoginRequestProof(
    val codeChallenge: String,
    val callbackState: String,
)
