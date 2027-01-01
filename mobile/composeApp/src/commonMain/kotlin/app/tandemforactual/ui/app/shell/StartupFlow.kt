@file:Suppress("ktlint:standard:function-naming")

package app.tandemforactual.ui.app.shell

import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import app.tandemforactual.api.client.TandemApiClient
import app.tandemforactual.data.store.ReadingOnly
import app.tandemforactual.ui.app.navigationRoutes
import app.tandemforactual.ui.core.format.platformTodayIsoDate
import app.tandemforactual.ui.core.platform.ReportFullyDrawnWhen
import app.tandemforactual.ui.core.session.BackgroundBudgetKey
import app.tandemforactual.ui.core.session.EncryptedBudgetVault
import app.tandemforactual.ui.core.session.LocalLanAccess
import app.tandemforactual.ui.core.session.OpenIdLoginProofState
import app.tandemforactual.ui.core.session.PlanningKeyring
import app.tandemforactual.ui.core.session.SessionWriteLock
import app.tandemforactual.ui.core.session.TandemMobileSession
import app.tandemforactual.ui.core.session.loadCachedBudgets
import app.tandemforactual.ui.core.session.mayShowBudget
import app.tandemforactual.ui.core.session.removeLeftoverCopies
import app.tandemforactual.ui.core.session.restoreStoredSession
import app.tandemforactual.ui.core.state.AppRoute
import app.tandemforactual.ui.core.state.AppStartupDestination
import app.tandemforactual.ui.core.state.AppState
import app.tandemforactual.ui.core.state.cachedBudgetName
import app.tandemforactual.ui.core.state.cachedBudgetsWithLocalSnapshots
import app.tandemforactual.ui.core.state.decodeCachedBudgetCatalog
import app.tandemforactual.ui.core.state.resolveAppStartupDestination
import app.tandemforactual.ui.core.state.startPage
import app.tandemforactual.ui.core.state.stopBackgroundSync
import app.tandemforactual.ui.feature.onboarding.cleanServerAddress
import app.tandemforactual.ui.feature.onboarding.setupUnfinished
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/** Creates the API client and the mobile session the whole app shares. */
@Composable
internal fun rememberShellSession(env: ShellEnvironment): TandemMobileSession {
    val writeLock = remember(env.database) { SessionWriteLock(env.database) }
    val apiClient =
        remember(env.allowInsecurePrivateNetwork, env.actualBudgetFiles, writeLock) {
            TandemApiClient(
                env.allowInsecurePrivateNetwork,
                budgetFiles = env.actualBudgetFiles,
                today = ::platformTodayIsoDate,
                writeLock = writeLock,
            )
        }
    val openIdLoginProofState =
        rememberSaveable(saver = OpenIdLoginProofState.saver(env.nowEpochMillis)) {
            OpenIdLoginProofState(env.nowEpochMillis)
        }
    return remember(apiClient, env.database, env.deviceCredentialStore, openIdLoginProofState) {
        TandemMobileSession(
            apiClient,
            env.database,
            env.nowEpochMillis,
            env.deviceCredentialStore,
            openIdLoginProofState = openIdLoginProofState,
            writeLock = writeLock,
            savedServerStore = env.savedServerStore,
            budgetVault = env.encryptedBudgetVault,
            erasure = env.deviceErasure,
            newServerClient = { TandemApiClient(env.allowInsecurePrivateNetwork, today = ::platformTodayIsoDate, writeLock = ReadingOnly) },
        ).apply { planning.keyring = PlanningKeyring(env.planningKeyStore) }
    }
}

/** Loads cached budgets and the stored sign-in, then leaves the start-up route once both are known. */
@Composable
internal fun StartupEffects(
    env: ShellEnvironment,
    state: AppState,
    shell: AppShellState,
    navigator: ShellNavigator,
    mobileSession: TandemMobileSession,
) {
    LaunchedEffect(mobileSession) {
        try {
            mobileSession.loadCachedBudgets()
        } finally {
            shell.cacheDiscoveryComplete = true
        }
    }
    LaunchedEffect(mobileSession) {
        try {
            val storedServerUrl = mobileSession.restoreStoredSession()
            if (storedServerUrl != null) state.serverUrl = cleanServerAddress(storedServerUrl)
            mobileSession.removeLeftoverCopies()
        } finally {
            shell.sessionRestoreComplete = true
        }
    }
    val lanAccess = LocalLanAccess.current
    LaunchedEffect(shell.sessionRestoreComplete, mobileSession.isAuthenticated, state.localServerUrl, state.automaticBackup.webDavUrl) {
        if (lanAccess == null || !shell.sessionRestoreComplete || !mobileSession.isAuthenticated) return@LaunchedEffect
        listOfNotNull(state.serverUrl, state.localServerUrl, state.automaticBackup.webDavUrl)
            .filter(String::isNotBlank)
            .forEach { lanAccess.request(it) }
    }
    LaunchedEffect(state.selectedBudgetId, state.selectedBudgetEncrypted) {
        if (!state.selectedBudgetEncrypted || !state.backgroundSyncEnabled) return@LaunchedEffect
        val store = env.backgroundBudgetKeyStore
        if (withContext(Dispatchers.Default) { BackgroundBudgetKey.missingFor(store, state.selectedBudgetId) }) state.stopBackgroundSync()
    }
    val cachedBudgets by mobileSession.cachedBudgetsState.collectAsState()
    LaunchedEffect(
        shell.cacheDiscoveryComplete,
        cachedBudgets,
        state.settingsStorageReady,
        state.selectedBudgetId,
        state.cachedBudgetCatalogJson,
        shell.sessionRestoreComplete,
        mobileSession.isAuthenticated,
    ) {
        if (shell.backStack.lastOrNull()?.route != AppRoute.STARTUP) return@LaunchedEffect
        val hasEncryptedStore = mobileSession.hasEncryptedStore(env.encryptedBudgetVault, state.selectedBudgetId)
        if (shell.backStack.lastOrNull()?.route != AppRoute.STARTUP) return@LaunchedEffect
        val destination = startupDestination(state, shell, mobileSession, hasEncryptedStore)
        if (destination == AppStartupDestination.BUDGET_CHOOSER && mobileSession.loadCachedBudgets().isNotEmpty()) return@LaunchedEffect
        if (shell.backStack.lastOrNull()?.route != AppRoute.STARTUP) return@LaunchedEffect
        leaveStartupRoute(state, shell, navigator, mobileSession, hasEncryptedStore)
    }
    ReportFullyDrawnWhen { startPageLoaded(shell) }
}

/** Whether the device keeps this sign-in's encrypted copy of [budgetId], read off the main thread as it may load the vault's file. */
private suspend fun TandemMobileSession.hasEncryptedStore(
    vault: EncryptedBudgetVault?,
    budgetId: String,
): Boolean {
    if (vault == null || budgetId.isBlank()) return false
    return withContext(Dispatchers.Default) { vault.hasStore(budgetId) } && mayShowBudget(budgetId)
}

/** The first page is on screen with its content: Home once both its budget and its accounts have loaded. */
private fun startPageLoaded(shell: AppShellState): Boolean =
    when (shell.backStack.lastOrNull()?.route) {
        null, AppRoute.STARTUP -> false
        AppRoute.HOME -> shell.liveBudgetMonth != null && shell.liveAccounts.isNotEmpty()
        else -> true
    }

private fun startupDestination(
    state: AppState,
    shell: AppShellState,
    mobileSession: TandemMobileSession,
    hasEncryptedStore: Boolean,
): AppStartupDestination =
    resolveAppStartupDestination(
        cacheDiscoveryComplete = shell.cacheDiscoveryComplete,
        hasCachedBudget = mobileSession.cachedBudgets.isNotEmpty() || hasEncryptedStore,
        preferencesReady = state.settingsStorageReady,
        sessionRestoreComplete = shell.sessionRestoreComplete,
        isAuthenticated = mobileSession.isAuthenticated,
    )

private fun leaveStartupRoute(
    state: AppState,
    shell: AppShellState,
    navigator: ShellNavigator,
    mobileSession: TandemMobileSession,
    hasEncryptedStore: Boolean,
) {
    val backStack = shell.backStack
    when (startupDestination(state, shell, mobileSession, hasEncryptedStore)) {
        AppStartupDestination.WAIT -> {}

        AppStartupDestination.CACHED_BUDGET -> {
            openSavedBudget(state, shell, navigator, mobileSession, hasEncryptedStore)
        }

        AppStartupDestination.BUDGET_CHOOSER -> {
            backStack.clear()
            backStack.add(navigator.newRouteEntry(AppRoute.BUDGET_CHOOSER))
        }

        AppStartupDestination.WELCOME -> {
            backStack.clear()
            backStack.add(navigator.newRouteEntry(AppRoute.WELCOME))
        }
    }
}

/**
 * Opens the chosen budget's saved copy, or another one when it's gone. One the server still lists stays chosen with only
 * part of a copy, and says it couldn't be loaded. An encrypted budget with no copy yet, as after
 * closing the app while it downloaded, asks for its password instead: another copy can be its old unencrypted one.
 */
private fun openSavedBudget(
    state: AppState,
    shell: AppShellState,
    navigator: ShellNavigator,
    mobileSession: TandemMobileSession,
    hasEncryptedStore: Boolean,
) {
    val listed = decodeCachedBudgetCatalog(state.cachedBudgetCatalogJson)
    val saved = cachedBudgetsWithLocalSnapshots(listed, mobileSession.cachedBudgets)
    val chosen = saved.firstOrNull { it.budgetId == state.selectedBudgetId }
    if (hasEncryptedStore) {
        state.selectedBudgetEncrypted = true
        openStartPage(state, shell, navigator)
        return
    }
    if (chosen == null && state.selectedBudgetEncrypted && state.selectedBudgetId.isNotBlank()) {
        shell.backStack.clear()
        shell.backStack.add(navigator.newRouteEntry(AppRoute.BUDGET_CHOOSER))
        shell.backStack.add(navigator.newRouteEntry(AppRoute.BUDGET_UNLOCK))
        return
    }
    val opened = chosen ?: listed.firstOrNull { it.budgetId == state.selectedBudgetId } ?: saved.firstOrNull() ?: return
    state.selectedBudget = cachedBudgetName(state.selectedBudgetId, state.selectedBudget, opened)
    state.selectedBudgetId = opened.budgetId
    state.selectedBudgetEncrypted = opened.isEncrypted
    if (setupUnfinished(state) || saved.none { it.budgetId == opened.budgetId }) {
        state.connectionsAsked = true
        shell.backStack.clear()
        shell.backStack.add(navigator.newRouteEntry(AppRoute.FIRST_SYNC))
    } else {
        openStartPage(state, shell, navigator)
    }
}

/** Opens the start page, with the permissions step on top for an install that has never seen it. */
private fun openStartPage(
    state: AppState,
    shell: AppShellState,
    navigator: ShellNavigator,
) {
    shell.backStack.clear()
    shell.backStack.add(navigator.newRouteEntry(startPage(state.startPageName, navigationRoutes(state.interfaceMode))))
    if (!state.permissionsReviewed) {
        state.permissionsFromStartup = true
        shell.backStack.add(navigator.newRouteEntry(AppRoute.PERMISSIONS))
    }
}
