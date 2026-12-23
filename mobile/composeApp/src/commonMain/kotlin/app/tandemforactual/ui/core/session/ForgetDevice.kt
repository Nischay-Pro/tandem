package app.tandemforactual.ui.core.session

import app.tandemforactual.api.client.TandemApiException
import app.tandemforactual.api.client.forgetSession
import app.tandemforactual.api.client.revokeCurrentDevice
import app.tandemforactual.ui.core.format.uiText
import app.tandemforactual.ui.generated.resources.Res
import app.tandemforactual.ui.generated.resources.session_check_connection_try_again
import app.tandemforactual.ui.generated.resources.session_settings_unavailable
import kotlinx.coroutines.CancellationException

internal suspend fun TandemMobileSession.forgetDevice() {
    if (authenticatedDevice == null || isRevokingDevice) return
    deviceRevocationError = null
    isRevokingDevice = true
    try {
        val owner = ownerToHide()
        val device = authenticatedDevice
        when {
            !hideBudgets(owner) -> {}

            revokeDevice() -> {
                clearDeviceSession(hidden = owner != null)
            }

            owner != null -> {
                recoverExpected({ showBudgetsOf(owner, device) }) {}
                loadBudgets()
            }
        }
    } finally {
        isRevokingDevice = false
    }
}

/** Unlinks this device from the server; false, with the reason shown, when it couldn't. */
private suspend fun TandemMobileSession.revokeDevice(): Boolean {
    stopOpening(mayBeRefused = false)
    val revoked =
        try {
            apiClient.revokeCurrentDevice()
            true
        } catch (error: CancellationException) {
            throw error
        } catch (error: TandemApiException) {
            error.deviceAlreadyForgotten()
        } catch (_: Exception) {
            false
        }
    if (!revoked) deviceRevocationError = uiText(Res.string.session_check_connection_try_again)
    return revoked
}

internal suspend fun TandemMobileSession.forgetDeviceLocally() {
    if (authenticatedDevice == null || isRevokingDevice) return
    deviceRevocationError = null
    isRevokingDevice = true
    try {
        val owner = ownerToHide()
        if (hideBudgets(owner)) clearDeviceSession(hidden = owner != null)
    } finally {
        isRevokingDevice = false
    }
}

/** Hides [owner]'s budgets, if signing out hides any; false, still signed in, when that couldn't be saved. */
private suspend fun TandemMobileSession.hideBudgets(owner: String?): Boolean =
    recoverExpected({
        owner?.let { hideBudgetsOf(it) }
        true
    }) {
        deviceRevocationError = uiText(Res.string.session_settings_unavailable)
        false
    }

internal fun TandemApiException.deviceAlreadyForgotten(): Boolean =
    httpStatus == HttpStatus.UNAUTHORIZED || httpStatus == HttpStatus.NOT_FOUND

private suspend fun TandemMobileSession.clearDeviceSession(hidden: Boolean) {
    cancelActualOpenIdSignIn()
    stopOpening(mayBeRefused = false)
    apiClient.forgetSession()
    authenticatedDevice = null
    budgets = emptyList()
    heldBudgets = emptyList()
    budgetCatalogLoaded = false
    forgetServerReachability()
    budgetError = null
    clearStoredCredential()
    if (hidden) {
        closeBudgetsOfPreviousOwner()
        hiddenSignOuts += 1
        loadCachedBudgets()
    }
}

/** Back to not knowing whether the server answers, so nothing reports it unreachable before the next attempt. */
internal fun TandemMobileSession.forgetServerReachability() {
    isServerReachable = false
    serverReachabilityKnown = false
}
