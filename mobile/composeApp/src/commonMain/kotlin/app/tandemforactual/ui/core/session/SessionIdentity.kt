package app.tandemforactual.ui.core.session

import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import app.tandemforactual.data.store.AppPreferencesStore
import app.tandemforactual.data.store.serverIdentity
import kotlinx.coroutines.CancellationException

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
    return try {
        store.read()[AppPreferencesStore.ACTIVE_SERVER_KEY] == serverIdentity(serverUrl, device.principalId)
    } catch (error: CancellationException) {
        throw error
    } catch (_: Exception) {
        false
    }
}
