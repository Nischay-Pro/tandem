@file:Suppress("ktlint:standard:function-naming")

package app.tandemforactual.ui.app.shell

import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import app.tandemforactual.ui.core.security.DeviceAuthResult
import app.tandemforactual.ui.core.security.budgetPasswordSecretId
import app.tandemforactual.ui.core.session.TandemMobileSession
import app.tandemforactual.ui.core.session.clearBudgetRecordLists
import app.tandemforactual.ui.core.session.forgetEncryptionPasswords
import app.tandemforactual.ui.core.session.loadBudgets
import app.tandemforactual.ui.core.session.observeLocalRecords
import app.tandemforactual.ui.core.session.observeSelectedBudgetMonth
import app.tandemforactual.ui.core.session.syncComplete
import app.tandemforactual.ui.core.session.unbindEncryptedBudgetDatabase
import app.tandemforactual.ui.core.session.unlockSecret
import app.tandemforactual.ui.core.state.AppRoute
import app.tandemforactual.ui.core.state.AppState
import app.tandemforactual.ui.core.state.chooseBiometrics
import app.tandemforactual.ui.core.state.forgetChangedBackgroundPassword
import app.tandemforactual.ui.generated.resources.Res
import app.tandemforactual.ui.generated.resources.auth_prompt_use_biometrics_for
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.jetbrains.compose.resources.getString

/** Empties the session's record lists in the same instant the open budget changes, so no frame shows one budget's data under another. */
@Composable
internal fun BudgetChangeEffect(
    state: AppState,
    mobileSession: TandemMobileSession,
) {
    DisposableEffect(state, mobileSession) {
        state.onBudgetChange = { mobileSession.clearBudgetRecordLists() }
        onDispose { state.onBudgetChange = null }
    }
}

/** Loads the budget list, runs the first sync, and keeps the session bound to the selected budget and month. */
@Composable
internal fun BudgetSessionEffects(ctx: ShellContext) {
    val state = ctx.state
    val mobileSession = ctx.mobileSession
    val route = ctx.route
    BudgetChangeEffect(state, mobileSession)
    LaunchedEffect(route, mobileSession.authenticatedDevice?.deviceId) {
        val catalogMissing = !mobileSession.budgetCatalogLoaded && mobileSession.budgets.isEmpty()
        if (route == AppRoute.BUDGET_CHOOSER && mobileSession.isAuthenticated && catalogMissing) {
            mobileSession.loadBudgets()
        }
    }
    LaunchedEffect(route) {
        mobileSession.feedback.clearBudgetActionMessage()
    }
    FirstSyncEffect(ctx)
    LaunchedEffect(state.selectedBudgetEncrypted, state.selectedBudgetId, ctx.env.encryptedBudgetVault) {
        mobileSession.encryptedStorageRequired =
            if (ctx.env.encryptedBudgetVault != null && state.selectedBudgetEncrypted && state.selectedBudgetId.isNotBlank()) {
                setOf(state.selectedBudgetId)
            } else {
                emptySet()
            }
    }
    LaunchedEffect(state.encryptedPassword.isBlank(), state.selectedBudgetId) {
        if (state.encryptedPassword.isBlank()) mobileSession.forgetEncryptionPasswords()
        val bound = mobileSession.boundEncryptedBudgetId
        if (bound != null && (state.encryptedPassword.isBlank() || bound != state.selectedBudgetId)) {
            mobileSession.unbindEncryptedBudgetDatabase()
        }
    }
    LaunchedEffect(
        state.selectedBudgetId,
        mobileSession,
        mobileSession.databaseGeneration,
        mobileSession.authenticatedDevice?.principalId,
    ) {
        if (state.selectedBudgetId.isNotBlank()) {
            mobileSession.observeLocalRecords(state.selectedBudgetId)
        }
    }
    LaunchedEffect(
        state.selectedBudgetId,
        state.selectedMonthId,
        mobileSession,
        mobileSession.databaseGeneration,
        mobileSession.authenticatedDevice?.principalId,
    ) {
        mobileSession.observeSelectedBudgetMonth(state.selectedBudgetId, state.selectedMonthId)
    }
}

@Composable
private fun FirstSyncEffect(ctx: ShellContext) {
    val state = ctx.state
    val mobileSession = ctx.mobileSession
    val deviceAuthenticator = ctx.env.deviceAuthenticator
    LaunchedEffect(ctx.route, state.selectedBudgetId, ctx.shell.syncRetryCounter) {
        if (ctx.route == AppRoute.FIRST_SYNC && state.selectedBudgetId.isNotBlank()) {
            mobileSession.synchronize(
                budgetId = state.selectedBudgetId,
                encryptionPassword = state.encryptedPassword.takeIf { it.isNotBlank() },
            )
            val unlockedPassword = state.encryptedPassword
            if (mobileSession.syncComplete(state.selectedBudgetId) && state.selectedBudgetEncrypted && unlockedPassword.isNotBlank()) {
                val budgetId = state.selectedBudgetId
                val secretId = budgetPasswordSecretId(budgetId)
                withContext(Dispatchers.Default) { deviceAuthenticator?.rememberPasswordCheck(secretId, unlockedPassword) }
                state.forgetChangedBackgroundPassword(ctx.env.backgroundBudgetKeyStore, state.selectedBudgetId, unlockedPassword)
                if (state.rememberBudgetPasswordWithBiometrics && deviceAuthenticator?.canStoreSecrets() == true) {
                    deviceAuthenticator.storeSecret(
                        secretId,
                        unlockSecret(ctx.env.encryptedBudgetVault, state.selectedBudgetId, unlockedPassword),
                        getString(Res.string.auth_prompt_use_biometrics_for, state.selectedBudget),
                    ) { if (it == DeviceAuthResult.SUCCESS) state.chooseBiometrics(budgetId, on = true) }
                } else {
                    deviceAuthenticator?.deleteSecret(secretId)
                    if (deviceAuthenticator?.canStoreSecrets() == true) state.chooseBiometrics(budgetId, on = false)
                }
            }
        }
    }
}
