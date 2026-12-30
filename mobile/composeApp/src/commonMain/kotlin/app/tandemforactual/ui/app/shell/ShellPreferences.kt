@file:Suppress("ktlint:standard:function-naming")

package app.tandemforactual.ui.app.shell

import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.snapshotFlow
import app.tandemforactual.data.store.AppPreferencesStore
import app.tandemforactual.data.store.WatchSettings
import app.tandemforactual.ui.core.ACTUAL_UNSUPPORTED_KEY
import app.tandemforactual.ui.core.BIOMETRIC_BUDGETS_KEY
import app.tandemforactual.ui.core.PINNED_CATEGORY_IDS_KEY
import app.tandemforactual.ui.core.PRIVACY_MODE_ENABLED_KEY
import app.tandemforactual.ui.core.READ_ONLY_MODE_KEY
import app.tandemforactual.ui.core.SELECTED_BUDGET_ENCRYPTED_KEY
import app.tandemforactual.ui.core.SELECTED_BUDGET_ID_KEY
import app.tandemforactual.ui.core.SELECTED_BUDGET_KEY
import app.tandemforactual.ui.core.automation.AutomationAccess
import app.tandemforactual.ui.core.format.currentMonthId
import app.tandemforactual.ui.core.format.currentMonthLabel
import app.tandemforactual.ui.core.format.platformTodayIsoDate
import app.tandemforactual.ui.core.session.LocalBackupSecrets
import app.tandemforactual.ui.core.session.TandemMobileSession
import app.tandemforactual.ui.core.session.budgetIdsKeepingNames
import app.tandemforactual.ui.core.session.expectedResult
import app.tandemforactual.ui.core.session.planning.LocalPlanningFolders
import app.tandemforactual.ui.core.session.planning.planningSyncAccess
import app.tandemforactual.ui.core.state.AppState
import app.tandemforactual.ui.core.state.dropInputsOfRemovedSamples
import app.tandemforactual.ui.core.state.rememberBudgetNames
import app.tandemforactual.ui.core.state.settingsReadRetryDelayMillis
import app.tandemforactual.ui.core.state.syncPreferences
import app.tandemforactual.ui.core.watch.WatchPairing
import app.tandemforactual.ui.generated.resources.Res
import app.tandemforactual.ui.generated.resources.shell_settings_load_failed
import app.tandemforactual.ui.generated.resources.shell_settings_save_failed
import app.tandemforactual.ui.generated.resources.shell_settings_still_unsaved
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeoutOrNull
import org.jetbrains.compose.resources.getString

/** Restores and saves app settings, and reports background sync and budget catalog changes to the host. */
@Composable
internal fun AppSettingsEffects(
    env: ShellEnvironment,
    state: AppState,
    mobileSession: TandemMobileSession,
    appPreferencesStore: AppPreferencesStore?,
) {
    LaunchedEffect(appPreferencesStore) {
        val store = appPreferencesStore
        if (store == null) {
            state.settingsStorageReady = true
            return@LaunchedEffect
        }
        persistAppSettings(store, state)
    }
    LaunchedEffect(
        state.settingsStorageReady,
        state.backgroundSyncEnabled,
        state.syncNetwork,
        state.selectedBudgetId,
        env.onBackgroundSyncSettingsChanged,
    ) {
        if (state.settingsStorageReady) {
            env.onBackgroundSyncSettingsChanged?.invoke(
                state.backgroundSyncEnabled,
                state.syncNetwork,
                state.selectedBudgetId,
            )
        }
    }
    LaunchedEffect(state.settingsStorageReady, state.automaticBackup, env.onAutomaticBackupSettingsChanged) {
        if (state.settingsStorageReady) env.onAutomaticBackupSettingsChanged?.invoke(state.automaticBackup)
    }
    PlanningSyncAccessEffect(state, mobileSession)
    LaunchedEffect(mobileSession.budgetCatalogVersion, state.settingsStorageReady) {
        if (mobileSession.budgetCatalogVersion > 0 && state.settingsStorageReady) state.keepNamesOfSavedBudgets(mobileSession)
    }
}

internal suspend fun AppState.keepNamesOfSavedBudgets(mobileSession: TandemMobileSession) {
    val saved = expectedResult { mobileSession.budgetIdsKeepingNames() }.getOrDefault(emptySet())
    dropInputsOfRemovedSamples(saved)
    cachedBudgetCatalogJson = rememberBudgetNames(cachedBudgetCatalogJson, mobileSession.budgets, saved)
}

private suspend fun CoroutineScope.persistAppSettings(
    store: AppPreferencesStore,
    state: AppState,
) {
    val initialSettings = state.persistentSettings()
    val localChanges = mutableMapOf<String, String>()
    val localSettingsObserver =
        launch {
            snapshotFlow { state.persistentSettings() }
                .collect { currentSettings ->
                    currentSettings
                        .filter { (name, value) -> initialSettings[name] != value }
                        .forEach { (name, value) -> localChanges[name] = value }
                }
        }
    var storedPreferences: Map<String, String>? = null
    var failedReads = 0
    while (storedPreferences == null) {
        val retryAtRead = state.settingsStorageRetry
        try {
            storedPreferences = store.read()
        } catch (error: CancellationException) {
            throw error
        } catch (_: Exception) {
            failedReads += 1
            state.settingsStorageError = getString(Res.string.shell_settings_load_failed)
            withTimeoutOrNull(settingsReadRetryDelayMillis(failedReads)) {
                snapshotFlow { state.settingsStorageRetry }.first { it != retryAtRead }
            }
        }
    }
    state.settingsStorageError = null
    state
        .persistentSettings()
        .filter { (name, value) -> initialSettings[name] != value }
        .forEach { (name, value) -> localChanges[name] = value }
    localSettingsObserver.cancel()
    state.restorePersistentSettings(storedPreferences + localChanges)
    state.selectedMonthId = currentMonthId()
    state.selectedMonth = currentMonthLabel()
    state.reportsMonthId = state.monthStart.monthOf(platformTodayIsoDate())
    state.settingsStorageReady = true
    // Which budgets open with biometrics is written once even unchanged, so it's never worked out from the app lock again.
    val settings = state.persistentSettings()
    val written = if (BIOMETRIC_BUDGETS_KEY in storedPreferences) settings else settings - BIOMETRIC_BUDGETS_KEY
    saveAppSettingsChanges(store, state, if (localChanges.isEmpty()) written else emptyMap())
}

/** Settings that change what a paired watch may show, so a change sends it a fresh summary or clears it. */
private val WATCH_KEYS =
    listOf(
        SELECTED_BUDGET_ID_KEY,
        SELECTED_BUDGET_KEY,
        SELECTED_BUDGET_ENCRYPTED_KEY,
        PRIVACY_MODE_ENABLED_KEY,
        READ_ONLY_MODE_KEY,
        ACTUAL_UNSUPPORTED_KEY,
        PINNED_CATEGORY_IDS_KEY,
        AutomationAccess.READS,
    ) + WatchSettings().toPreferences().keys

private suspend fun saveAppSettingsChanges(
    store: AppPreferencesStore,
    state: AppState,
    savedPreferences: Map<String, String>,
) {
    var lastSavedPreferences = savedPreferences
    var lastAttemptedRetry = state.settingsStorageRetry
    snapshotFlow { state.persistentSettings() to state.settingsStorageRetry }
        .collect { (updatedPreferences, retryCount) ->
            if (updatedPreferences == lastSavedPreferences && retryCount == lastAttemptedRetry) return@collect
            val retryRequested = retryCount != lastAttemptedRetry
            lastAttemptedRetry = retryCount
            try {
                store.save(updatedPreferences)
                if (WATCH_KEYS.any { updatedPreferences[it] != lastSavedPreferences[it] }) WatchPairing.refresh()
                lastSavedPreferences = updatedPreferences
                state.settingsStorageError = null
            } catch (error: CancellationException) {
                throw error
            } catch (_: Exception) {
                state.settingsStorageError =
                    if (retryRequested) {
                        getString(Res.string.shell_settings_still_unsaved)
                    } else {
                        getString(Res.string.shell_settings_save_failed)
                    }
            }
        }
}

/**
 * Hands the session this device's planning sync choice once its settings are read, and syncs straight away after the
 * person changes it. Until then planning details don't sync, so a saved choice of Off always holds.
 */
@Composable
internal fun PlanningSyncAccessEffect(
    state: AppState,
    mobileSession: TandemMobileSession,
) {
    val backupSecrets = LocalBackupSecrets.current
    val folders = LocalPlanningFolders.current
    val backup = state.automaticBackup
    LaunchedEffect(
        state.settingsStorageReady,
        state.planningSyncBackend,
        state.planningSyncFolder,
        backup.webDavUrl,
        backup.webDavUser,
        backupSecrets,
        folders,
    ) {
        if (!state.settingsStorageReady) return@LaunchedEffect
        val password = { runCatching { backupSecrets?.webDavPassword?.read() }.getOrNull() }
        mobileSession.planning.syncAccess = planningSyncAccess(state.syncPreferences(), password, folders?.open)
    }
    LaunchedEffect(state.planningSyncChoices) {
        if (state.planningSyncChoices > 0 && state.selectedBudgetId.isNotEmpty()) mobileSession.planning.sync(state.selectedBudgetId)
    }
}
