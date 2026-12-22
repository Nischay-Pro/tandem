package app.tandemforactual.ui.core.session

import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import app.tandemforactual.data.store.AppPreferencesStore
import app.tandemforactual.data.store.serverIdentity
import app.tandemforactual.ui.core.format.UiText
import app.tandemforactual.ui.core.format.uiText
import app.tandemforactual.ui.core.state.settingsReadRetryDelayMillis
import app.tandemforactual.ui.generated.resources.Res
import app.tandemforactual.ui.generated.resources.session_settings_unavailable
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.delay

internal fun TandemMobileSession.signedInBudgetCacheOwner(): String? {
    val device = authenticatedDevice ?: return null
    val serverUrl = apiClient.currentServerUrl ?: return null
    return serverIdentity(serverUrl, device.principalId)
}

internal suspend fun TandemMobileSession.cacheOwnerForLocalEdit(): String? {
    val activeOwner = activeBudgetCacheOwner()
    if (activeOwner != null) return activeOwner
    return try {
        preferencesStore?.read()?.get(AppPreferencesStore.ACTIVE_SERVER_KEY)
    } catch (error: CancellationException) {
        throw error
    } catch (_: Exception) {
        null
    }
}

internal suspend fun TandemMobileSession.ownsBudgetCache(): Boolean {
    if (!apiClient.isAuthenticated) return true
    val device = authenticatedDevice ?: return false
    val serverUrl = apiClient.currentServerUrl ?: return false
    val store = preferencesStore ?: return true
    return readSettingsOr(false) { store.read()[AppPreferencesStore.ACTIVE_SERVER_KEY] == serverIdentity(serverUrl, device.principalId) }
}

/** False when this device's settings can't be read, so nothing is known about whose the budgets are. */
internal suspend fun SessionHost.settingsReadable(): Boolean =
    readSettingsOr(false) {
        preferencesStore?.read()
        true
    }

/** What to say when the signed-in person isn't known to own the budget: [wrongAccount], unless settings can't be read. */
internal suspend fun SessionHost.notOwnerMessage(wrongAccount: UiText): UiText =
    if (settingsReadable()) wrongAccount else uiText(Res.string.session_settings_unavailable)

/**
 * Reads the app's settings, reading again a few times with start-up's backoff before giving up with the last error. Edits,
 * syncs and server switches wait on this, some holding the sync lock, so it never waits for long.
 */
internal suspend fun <T> readSettingsPatiently(read: suspend () -> T): T {
    repeat(SETTINGS_READ_RETRIES) { retry ->
        try {
            return read()
        } catch (error: CancellationException) {
            throw error
        } catch (_: Exception) {
            delay(settingsReadRetryDelayMillis(retry + 1))
        }
    }
    return read()
}

/** [readSettingsPatiently], or [fallback] when the settings still can't be read. */
internal suspend fun <T> readSettingsOr(
    fallback: T,
    read: suspend () -> T,
): T =
    try {
        readSettingsPatiently(read)
    } catch (error: CancellationException) {
        throw error
    } catch (_: Exception) {
        fallback
    }

private const val SETTINGS_READ_RETRIES = 4
