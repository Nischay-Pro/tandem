package app.tandemforactual.ui.core.session

import app.tandemforactual.api.client.TandemApiException
import app.tandemforactual.api.client.forgetSession
import app.tandemforactual.api.client.revokeCurrentDevice
import app.tandemforactual.ui.core.format.uiText
import app.tandemforactual.ui.generated.resources.Res
import app.tandemforactual.ui.generated.resources.session_check_connection_try_again
import kotlinx.coroutines.CancellationException

internal suspend fun TandemMobileSession.forgetDevice() {
    if (authenticatedDevice == null || isRevokingDevice) return
    deviceRevocationError = null
    isRevokingDevice = true
    try {
        val owner = ownerToHide()
        try {
            apiClient.revokeCurrentDevice()
        } catch (error: CancellationException) {
            throw error
        } catch (error: TandemApiException) {
            if (!error.deviceAlreadyForgotten()) {
                deviceRevocationError = uiText(Res.string.session_check_connection_try_again)
                return
            }
        } catch (_: Exception) {
            deviceRevocationError = uiText(Res.string.session_check_connection_try_again)
            return
        }
        clearDeviceSession(owner)
    } finally {
        isRevokingDevice = false
    }
}

internal suspend fun TandemMobileSession.forgetDeviceLocally() {
    if (authenticatedDevice == null || isRevokingDevice) return
    deviceRevocationError = null
    clearDeviceSession(ownerToHide())
}

internal fun TandemApiException.deviceAlreadyForgotten(): Boolean =
    httpStatus == HttpStatus.UNAUTHORIZED || httpStatus == HttpStatus.NOT_FOUND

private suspend fun TandemMobileSession.clearDeviceSession(hiding: String?) {
    hiding?.let { hideBudgetsOf(it) }
    openIdLoginProofState.clear()
    apiClient.forgetSession()
    authenticatedDevice = null
    budgets = emptyList()
    heldBudgets = emptyList()
    budgetCatalogLoaded = false
    forgetServerReachability()
    budgetError = null
    clearStoredCredential()
    if (hiding != null) {
        closeBudgetsOfPreviousOwner()
        loadCachedBudgets()
        hiddenSignOuts += 1
    }
}

/** Back to not knowing whether the server answers, so nothing reports it unreachable before the next attempt. */
internal fun TandemMobileSession.forgetServerReachability() {
    isServerReachable = false
    serverReachabilityKnown = false
}
