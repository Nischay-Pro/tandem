package app.tandemforactual.ui.app.shell

import androidx.compose.ui.platform.UriHandler
import app.tandemforactual.api.client.BudgetCatalogItem
import app.tandemforactual.ui.app.NoBrowserException
import app.tandemforactual.ui.core.format.parseServerHeaders
import app.tandemforactual.ui.core.session.TandemMobileSession
import app.tandemforactual.ui.core.session.addServerWithApiKey
import app.tandemforactual.ui.core.session.addServerWithPassword
import app.tandemforactual.ui.core.session.expectedResult
import app.tandemforactual.ui.core.session.hasCachedBudgetSnapshot
import app.tandemforactual.ui.core.session.loadBudgets
import app.tandemforactual.ui.core.session.loadCachedBudgets
import app.tandemforactual.ui.core.session.openIdPageClosed
import app.tandemforactual.ui.core.session.signInWithApiKey
import app.tandemforactual.ui.core.session.signInWithPassword
import app.tandemforactual.ui.core.session.startActualOpenIdSignIn
import app.tandemforactual.ui.core.session.stopActualOpenIdSignIn
import app.tandemforactual.ui.core.state.AppNavigation
import app.tandemforactual.ui.core.state.AppRoute
import app.tandemforactual.ui.core.state.AppState
import app.tandemforactual.ui.core.state.BudgetSelectionSnapshot
import app.tandemforactual.ui.core.state.askToDiscardDraft
import app.tandemforactual.ui.core.state.isTab
import app.tandemforactual.ui.feature.onboarding.nextSetupRoute
import app.tandemforactual.ui.feature.onboarding.setupUnfinished
import app.tandemforactual.ui.generated.resources.Res
import app.tandemforactual.ui.generated.resources.session_sign_in_no_browser
import app.tandemforactual.ui.generated.resources.session_sign_in_page_open_failed
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.launch

/** Sign-in, budget selection and budget unlock actions the setup screens call. */
internal class SignInActions(
    private val env: ShellEnvironment,
    private val state: AppState,
    private val shell: AppShellState,
    private val mobileSession: TandemMobileSession,
    private val navigation: AppNavigation,
    private val coroutineScope: CoroutineScope,
    private val uriHandler: UriHandler,
) {
    fun signIn() {
        if (!mobileSession.isSignInBusy) {
            coroutineScope.launch {
                val adding = mobileSession.addingServer
                val signedIn = mobileSession.holdSignInPage({ it }) { if (adding) addServer() else signInToServer() }
                if (signedIn) {
                    state.actualPassword = ""
                    finishSignIn(state, navigation, adding)
                }
            }
        }
    }

    private suspend fun signInToServer(): Boolean =
        if (state.signInWithApiKey) {
            mobileSession.signInWithApiKey(state.serverUrl, state.actualPassword)
        } else {
            mobileSession.signInWithPassword(state.serverUrl, state.actualPassword, env.deviceName)
        }

    private suspend fun addServer(): Boolean {
        val headers = parseServerHeaders(state.serverHeaders).getOrDefault(emptyMap())
        return if (state.signInWithApiKey) {
            mobileSession.addServerWithApiKey(state.serverUrl, state.actualPassword, headers)
        } else {
            mobileSession.addServerWithPassword(state.serverUrl, state.actualPassword, env.deviceName, headers)
        }
    }

    fun startOpenIdSignIn() {
        if (!mobileSession.isSignInBusy) {
            coroutineScope.launch {
                mobileSession.startActualOpenIdSignIn(state.serverUrl, env.deviceName)?.let(::openSignInPage)
            }
        }
    }

    private fun openSignInPage(url: String) {
        try {
            env.openSignInPage?.invoke(url, mobileSession::openIdPageClosed) ?: uriHandler.openUri(url)
        } catch (_: NoBrowserException) {
            mobileSession.stopActualOpenIdSignIn(Res.string.session_sign_in_no_browser)
        } catch (_: Exception) {
            mobileSession.stopActualOpenIdSignIn(Res.string.session_sign_in_page_open_failed)
        }
    }

    private fun selectBudget(budget: BudgetCatalogItem) {
        if (state.selectedBudgetId != budget.budgetId) state.encryptedPassword = ""
        if (state.selectedBudgetId != budget.budgetId) state.budgetDisplaySettings = null
        state.selectedBudget = budget.name
        state.selectedBudgetId = budget.budgetId
        state.selectedBudgetEncrypted = budget.isEncrypted
    }

    fun refreshBudgets() {
        coroutineScope.launch {
            mobileSession.loadBudgets()
            expectedResult { mobileSession.loadCachedBudgets() }
            if ((mobileSession.budgets + mobileSession.cachedBudgets).none { it.budgetId == state.selectedBudgetId }) {
                mobileSession.budgets.firstOrNull()?.let(::selectBudget)
            }
        }
    }

    /** Goes on with a switch the person confirmed dropping their unsaved transaction for. */
    fun continueSwitch(chosen: BudgetCatalogItem) {
        if (chosen.isEncrypted && env.encryptedBudgetVault != null) {
            prepareBudgetUnlock(chosen, discardConfirmed = true)
        } else {
            openSelectedBudget(chosen, discardConfirmed = true)
        }
    }

    fun openSelectedBudget(
        selected: BudgetCatalogItem,
        discardConfirmed: Boolean = false,
    ) {
        if (selected.budgetId.isBlank()) {
            navigation.reset(AppRoute.BUDGET_CHOOSER)
            return
        }
        if (!discardConfirmed && state.askToDiscardDraft(selected, shell.backStack.map { it.route })) return
        val previousSelection =
            state.pendingBudgetSelectionOrigin ?: BudgetSelectionSnapshot(
                budgetId = state.selectedBudgetId,
                name = state.selectedBudget,
                isEncrypted = state.selectedBudgetEncrypted,
            )
        val switchingBudget = state.selectedBudgetId != selected.budgetId
        if (switchingBudget) {
            state.budgetDisplaySettings = null
            state.encryptedPassword = ""
        }
        state.selectedBudget = selected.name
        state.selectedBudgetId = selected.budgetId
        state.selectedBudgetEncrypted = selected.isEncrypted
        if (selected.isEncrypted && env.encryptedBudgetVault != null) {
            val alreadyUnlocked =
                mobileSession.boundEncryptedBudgetId == selected.budgetId && state.encryptedPassword.isNotBlank()
            if (!alreadyUnlocked) state.encryptedPassword = ""
            val setupIncomplete = !state.hasCompletedSyncOnboarding
            state.pendingSetupAfterUnlock = !alreadyUnlocked && setupIncomplete
            state.pendingBudgetSelectionOrigin = null
            if (alreadyUnlocked && setupIncomplete) {
                navigation.open(nextSetupRoute(state))
            } else {
                navigation.reset(AppRoute.HOME)
            }
            return
        }
        coroutineScope.launch { openUnencryptedBudget(selected, switchingBudget, previousSelection) }
    }

    private suspend fun openUnencryptedBudget(
        selected: BudgetCatalogItem,
        switchingBudget: Boolean,
        previousSelection: BudgetSelectionSnapshot,
    ) {
        val isCached =
            !selected.isEncrypted &&
                (
                    mobileSession.cachedBudgets.any { it.budgetId == selected.budgetId } ||
                        mobileSession.hasCachedBudgetSnapshot(selected.budgetId)
                )
        when {
            isCached && setupUnfinished(state) -> {
                state.pendingBudgetSelectionOrigin = previousSelection
                navigation.open(AppRoute.FIRST_SYNC)
            }

            isCached -> {
                if (switchingBudget) {
                    state.budgetSwitchSplashId = selected.budgetId
                    shell.savedTabBackStacks = ""
                }
                state.pendingBudgetSelectionOrigin = null
                val previousRoute = shell.backStack.getOrNull(shell.backStack.lastIndex - 1)?.route
                if (previousRoute?.isTab() == true) {
                    navigation.back()
                } else {
                    navigation.reset(AppRoute.HOME)
                }
            }

            !selected.isEncrypted || state.encryptedPassword.isNotBlank() -> {
                state.pendingBudgetSelectionOrigin = previousSelection
                navigation.open(AppRoute.FIRST_SYNC)
            }
        }
    }

    fun prepareBudgetUnlock(
        selected: BudgetCatalogItem,
        discardConfirmed: Boolean = false,
    ) {
        if (!discardConfirmed && state.askToDiscardDraft(selected, shell.backStack.map { it.route })) return
        state.pendingBudgetSelectionOrigin =
            BudgetSelectionSnapshot(
                budgetId = state.selectedBudgetId,
                name = state.selectedBudget,
                isEncrypted = state.selectedBudgetEncrypted,
            )
        state.selectedBudget = selected.name
        state.selectedBudgetId = selected.budgetId
        state.selectedBudgetEncrypted = selected.isEncrypted
        state.encryptedPassword = ""
        navigation.open(AppRoute.BUDGET_UNLOCK)
    }
}
