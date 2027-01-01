package app.tandemforactual.ui.feature.sync

import androidx.compose.runtime.Composable
import app.tandemforactual.api.client.BudgetCatalogItem
import app.tandemforactual.api.client.successorOf
import app.tandemforactual.ui.core.security.LocalEncryptedBudgetVault
import app.tandemforactual.ui.core.session.EncryptedBudgetVault
import app.tandemforactual.ui.core.session.TandemMobileSession
import app.tandemforactual.ui.core.session.downloadBudgetAgainOrKeepChanges
import app.tandemforactual.ui.core.session.expectedResult
import app.tandemforactual.ui.core.session.forgetStoppedDownload
import app.tandemforactual.ui.core.state.AppNavigation
import app.tandemforactual.ui.core.state.AppRoute
import app.tandemforactual.ui.core.state.AppState
import app.tandemforactual.ui.design.sheets.DestructiveConfirmationDialog
import app.tandemforactual.ui.generated.resources.Res
import app.tandemforactual.ui.generated.resources.sync_download_again_dismiss
import app.tandemforactual.ui.generated.resources.sync_download_anyway_confirm
import app.tandemforactual.ui.generated.resources.sync_download_anyway_detail
import app.tandemforactual.ui.generated.resources.sync_download_anyway_title
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.jetbrains.compose.resources.stringResource

/** Offered after "Download again" stopped because the server couldn't take what the copy holds. */
@Suppress("ktlint:standard:function-naming")
@Composable
internal fun DownloadAnywayConfirmation(
    state: AppState,
    mobileSession: TandemMobileSession,
    navigation: AppNavigation,
    onOpenBudget: (BudgetCatalogItem) -> Unit,
) {
    if (mobileSession.stoppedDownload != state.selectedBudgetId) return
    val vault = LocalEncryptedBudgetVault.current
    DestructiveConfirmationDialog(
        title = stringResource(Res.string.sync_download_anyway_title),
        message = stringResource(Res.string.sync_download_anyway_detail),
        confirmLabel = stringResource(Res.string.sync_download_anyway_confirm),
        dismissLabel = stringResource(Res.string.sync_download_again_dismiss),
        onDismissRequest = { mobileSession.forgetStoppedDownload() },
        onConfirm = {
            mobileSession.forgetStoppedDownload()
            downloadAndOpen(state, mobileSession, navigation, onOpenBudget, vault, leaveUnsent = true)
        },
    )
}

/** Downloads the open budget again, then opens it, or its successor when the server replaced it. */
internal fun downloadAndOpen(
    state: AppState,
    mobileSession: TandemMobileSession,
    navigation: AppNavigation,
    onOpenBudget: (BudgetCatalogItem) -> Unit,
    vault: EncryptedBudgetVault?,
    leaveUnsent: Boolean,
) {
    val password = state.encryptedPassword
    val budget = BudgetCatalogItem(state.selectedBudgetId, state.selectedBudget, state.selectedBudgetEncrypted)
    mobileSession.sessionScope.launch {
        val successor = expectedResult { mobileSession.apiClient.successorOf(budget.budgetId) }.getOrNull()
        val downloaded = mobileSession.downloadBudgetAgainOrKeepChanges(budget.budgetId, vault, password, leaveUnsent) != null
        withContext(Dispatchers.Main) {
            if (downloaded && state.selectedBudgetId == budget.budgetId) {
                val replaced = budget.budgetId in mobileSession.replacedBudgets
                val removed = mobileSession.cachedBudgets.none { it.budgetId == budget.budgetId }
                val next = if (replaced) successor.takeIf { removed } else budget
                if (next == null) navigation.open(AppRoute.SWITCH_BUDGET) else onOpenBudget(next)
            }
        }
    }
}
