package app.tandemforactual.ui.core.session

import app.tandemforactual.api.client.exportStoredSession
import app.tandemforactual.api.client.forgetSession
import app.tandemforactual.api.client.restoreStoredSession
import app.tandemforactual.ui.core.format.uiText
import app.tandemforactual.ui.generated.resources.Res
import app.tandemforactual.ui.generated.resources.session_credential_access_failed
import app.tandemforactual.ui.generated.resources.session_credential_invalid
import app.tandemforactual.ui.generated.resources.session_credential_remove_failed
import app.tandemforactual.ui.generated.resources.session_credential_session_only
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

internal suspend fun TandemMobileSession.restoreStoredSession(): String? {
    val store = credentialStore ?: return null
    if (isRestoringStoredSession) return null
    isRestoringStoredSession = true
    try {
        credentialStorageError = null
        loadSavedServers()
        val storedSession = readStoredCredential(store) ?: return null
        return restoreSignedInDevice(storedSession)
    } finally {
        isRestoringStoredSession = false
    }
}

private suspend fun TandemMobileSession.readStoredCredential(store: DeviceCredentialStore): String? =
    try {
        withContext(Dispatchers.Default) { store.read() }
    } catch (error: CancellationException) {
        throw error
    } catch (_: Exception) {
        credentialStorageError = uiText(Res.string.session_credential_access_failed)
        null
    }

private suspend fun TandemMobileSession.restoreSignedInDevice(storedSession: String): String? {
    val restoredDevice =
        try {
            apiClient.restoreStoredSession(storedSession)
        } catch (error: CancellationException) {
            throw error
        } catch (_: Exception) {
            apiClient.forgetSession()
            authenticatedDevice = null
            budgets = emptyList()
            credentialStorageError = uiText(Res.string.session_credential_invalid)
            clearStoredCredential()
            return null
        }
    return if (acceptAuthenticatedIdentity(restoredDevice, previousSession = null)) {
        isCredentialStored = true
        loadCachedBudgets()
        apiClient.currentServerUrl.takeIf { apiClient.isAuthenticated }
    } else {
        credentialStorageError = signInError
        expectedResult { loadCachedBudgets() }
        null
    }
}

/** Switches the headers sent to the signed-in server and keeps them with the saved sign-in. */
internal suspend fun TandemMobileSession.updateCustomHeaders(headers: Map<String, String>) {
    apiClient.customHeaders = headers
    connectedServerHeaders = headers
    persistCurrentSession()
}

/** Saves the signed-in session for the next launch. False when it couldn't be saved. */
internal suspend fun TandemMobileSession.persistCurrentSession(): Boolean {
    val store = credentialStore ?: return true
    val storedSession = apiClient.exportStoredSession() ?: return true
    credentialStorageError = null
    return try {
        withContext(Dispatchers.Default) { store.write(storedSession) }
        isCredentialStored = true
        true
    } catch (error: CancellationException) {
        throw error
    } catch (_: Exception) {
        isCredentialStored = false
        credentialStorageError = uiText(Res.string.session_credential_session_only)
        false
    }
}

internal suspend fun TandemMobileSession.clearStoredCredential() {
    val store = credentialStore ?: return
    try {
        withContext(Dispatchers.Default) { store.clear() }
        isCredentialStored = false
    } catch (error: CancellationException) {
        throw error
    } catch (_: Exception) {
        credentialStorageError = uiText(Res.string.session_credential_remove_failed)
    }
}
