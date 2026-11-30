@file:Suppress("ktlint:standard:function-naming")

package app.tandemforactual.ui.feature.banking

import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import app.tandemforactual.data.actual.LinkedAccount
import app.tandemforactual.data.regions.global.bank.BankProviders
import app.tandemforactual.data.regions.global.bank.BrowserBankProvider
import app.tandemforactual.ui.core.format.bankFailureMessage
import app.tandemforactual.ui.core.format.budgetCurrencyCode
import app.tandemforactual.ui.core.format.keepTogether
import app.tandemforactual.ui.core.format.platformFormatDateAtEpochMilliseconds
import app.tandemforactual.ui.core.session.TandemMobileSession
import app.tandemforactual.ui.core.session.budgetActionFeedbackMessage
import app.tandemforactual.ui.core.state.AppState
import app.tandemforactual.ui.core.state.LiveAccountSummary
import app.tandemforactual.ui.core.ui.accountTypeIcon
import app.tandemforactual.ui.core.ui.bankLinkBadge
import app.tandemforactual.ui.design.buttons.TandemActionButton
import app.tandemforactual.ui.design.buttons.TandemActionButtonTone
import app.tandemforactual.ui.design.buttons.TandemModalHeader
import app.tandemforactual.ui.design.cards.IntroCard
import app.tandemforactual.ui.design.feedback.InlineMessage
import app.tandemforactual.ui.design.feedback.InlineMessageKind
import app.tandemforactual.ui.design.rows.DividerLine
import app.tandemforactual.ui.design.rows.ListRow
import app.tandemforactual.ui.design.rows.ListRowOptions
import app.tandemforactual.ui.design.rows.RowLeading
import app.tandemforactual.ui.design.rows.SectionCard
import app.tandemforactual.ui.design.sheets.DestructiveConfirmationDialog
import app.tandemforactual.ui.design.sheets.SheetCard
import app.tandemforactual.ui.design.sheets.TandemChoiceDialog
import app.tandemforactual.ui.design.templates.PageColumn
import app.tandemforactual.ui.design.theme.TandemSpacing
import app.tandemforactual.ui.design.theme.TandemTypography
import app.tandemforactual.ui.design.theme.tandemPalette
import app.tandemforactual.ui.generated.resources.Res
import app.tandemforactual.ui.generated.resources.bank_connections_linked_account_count
import com.composables.icons.lucide.Landmark
import com.composables.icons.lucide.Link
import com.composables.icons.lucide.Lucide
import com.composables.icons.lucide.RefreshCw
import com.composables.icons.lucide.Unlink
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.launch
import org.jetbrains.compose.resources.pluralStringResource

/** Links budget accounts to the bank providers set up on the Actual server, grouped by where each provider works. */
@Composable
internal fun BankConnectionsScreen(
    state: AppState,
    mobileSession: TandemMobileSession,
    liveAccounts: List<LiveAccountSummary>,
) {
    val scope = rememberCoroutineScope()
    val password = state.encryptedPassword.takeIf { it.isNotBlank() }
    val linked = mobileSession.banking.linkedAccountsForBudget(state.selectedBudgetId)
    val ui = remember(state.selectedBudgetId) { BankConnectionsState() }
    LaunchedEffect(state.selectedBudgetId, ui.reload) {
        ui.linkedAccountsLoadState = BankDataLoadState.LOADING
        ui.syncIntervalLoadState = BankDataLoadState.LOADING
        try {
            mobileSession.banking.loadLinkedAccounts(state.selectedBudgetId, password)
            ui.linkedAccountsLoadState = BankDataLoadState.LOADED
        } catch (error: CancellationException) {
            throw error
        } catch (_: Exception) {
            ui.linkedAccountsLoadState = BankDataLoadState.FAILED
        }
        try {
            mobileSession.banking.loadSyncInterval(state.selectedBudgetId, password)
            ui.syncIntervalLoadState = BankDataLoadState.LOADED
        } catch (error: CancellationException) {
            throw error
        } catch (_: Exception) {
            ui.syncIntervalLoadState = BankDataLoadState.FAILED
        }
    }
    val actions = BankConnectionsActions(ui, scope, state, mobileSession, password)
    BankConnectionsContent(state, mobileSession, liveAccounts, linked, ui, actions, password, scope)
    BankConnectionsDialogs(ui, mobileSession, liveAccounts, linked, actions)
}

@Composable
private fun BankConnectionsContent(
    state: AppState,
    mobileSession: TandemMobileSession,
    liveAccounts: List<LiveAccountSummary>,
    linked: List<LinkedAccount>,
    ui: BankConnectionsState,
    actions: BankConnectionsActions,
    password: String?,
    scope: CoroutineScope,
) {
    PageColumn(verticalSpacing = TandemSpacing.large) {
        IntroCard(
            "Your Actual server keeps the bank credentials. Link accounts here, then sync them from the device.",
        )
        budgetActionFeedbackMessage(mobileSession)
        LinkedAccountsSection(
            state,
            mobileSession,
            linked,
            ui.linkedAccountsLoadState,
            onManage = { ui.managing = it },
            onSync = actions::syncLinkedAccounts,
            onRetry = ui::reloadBankDetails,
        )
        BankSyncScheduleCard(
            mobileSession.banking.syncIntervalMinutesForBudget(state.selectedBudgetId),
            enabled = !state.readOnlyMode,
            loadState = ui.syncIntervalLoadState,
            onRetry = ui::reloadBankDetails,
        ) { minutes ->
            scope.launch { mobileSession.banking.setSyncInterval(state.selectedBudgetId, minutes, password) }
        }
        ui.relinkFor?.let { target ->
            InlineMessage(
                "Choose the bank account ${target.name} should sync from.",
                InlineMessageKind.INFO,
                onDismiss = { ui.relinkFor = null },
            )
        }
        BankProviderSections(
            ui.providerStates,
            linked,
            liveAccounts,
            homeBankRegions(state.budgetCurrencyCode),
            relinking = ui.relinkFor != null,
            onLoad = actions::loadAccounts,
            onLink = actions::pickProviderAccount,
            onSetUpSimpleFin = actions::openSimpleFinSetup,
        )
    }
}

@Composable
private fun BankConnectionsDialogs(
    ui: BankConnectionsState,
    mobileSession: TandemMobileSession,
    liveAccounts: List<LiveAccountSummary>,
    linked: List<LinkedAccount>,
    actions: BankConnectionsActions,
) {
    ManageBankLinkDialog(ui.managing, onDismiss = { ui.managing = null }, onRelink = actions::relink, onUnlink = actions::confirmUnlink)
    ui.unlinking?.let { account ->
        DestructiveConfirmationDialog(
            title = "Unlink ${account.name}?",
            message = "It stops syncing with the bank. Transactions already imported stay. You can link it again later.",
            confirmLabel = "Unlink",
            dismissLabel = "Cancel",
            onDismissRequest = { ui.unlinking = null },
        ) { actions.unlink(account) }
    }
    BankBrowserLinkSheet(
        ui.browserProvider,
        mobileSession,
        onDismiss = {
            ui.browserProvider = null
            ui.relinkFor = null
        },
    ) { provider, providerAccount ->
        ui.browserProvider = null
        actions.pickProviderAccount(provider, providerAccount)
    }
    SimpleFinSetupSheet(
        ui.simpleFinSetup,
        onDismiss = { ui.simpleFinSetup = null },
        onSave = actions::saveSimpleFinToken,
        onRemove = actions::removeSimpleFinBudgetToken,
    )
    LinkBankAccountDialog(
        ui.linking,
        liveAccounts,
        linked,
        onDismiss = { ui.linking = null },
        onPick = actions::linkInto,
        onCreate = actions::linkIntoNew,
    )
}

/** The budget accounts already linked to a bank, with a button to sync them. */
@Composable
private fun LinkedAccountsSection(
    state: AppState,
    mobileSession: TandemMobileSession,
    linked: List<LinkedAccount>,
    loadState: BankDataLoadState,
    onManage: (LinkedAccount) -> Unit,
    onSync: () -> Unit,
    onRetry: () -> Unit,
) {
    SectionCard(
        "Linked accounts",
        linkedAccountsSectionDescription(
            linked.size,
            loadState,
            pluralStringResource(Res.plurals.bank_connections_linked_account_count, linked.size, linked.size),
        ),
    ) {
        if (loadState == BankDataLoadState.FAILED) {
            InlineMessage(
                if (linked.isEmpty()) {
                    "Couldn’t load linked accounts from your Actual server. Check your connection and try again."
                } else {
                    "Couldn’t refresh linked accounts. Showing the last list from your Actual server."
                },
                InlineMessageKind.ERROR,
            )
            ListRow(
                "Try again",
                leading = RowLeading.Icon(Lucide.RefreshCw),
                options = ListRowOptions(showChevron = false),
                onClick = onRetry,
            )
        }
        linked.forEachIndexed { index, account ->
            if (index > 0) DividerLine()
            val provider = BankProviders.forSource(account.source)
            val now = mobileSession.nowEpochMillis()
            ListRow(
                account.name,
                listOfNotNull(
                    provider.displayName,
                    account.bankName,
                    account.lastSyncMillis.let { last ->
                        when {
                            account.failure != null -> "Last sync failed"
                            last == null -> "Not synced yet"
                            else -> "Synced ${keepTogether(platformFormatDateAtEpochMilliseconds(last))}"
                        }
                    },
                ).distinct().joinToString(" · "),
                leading = RowLeading.Account(account.name, fallback = accountTypeIcon(account.name)),
                options = ListRowOptions(badge = bankLinkBadge(account, now)),
                onClick = { onManage(account) },
            )
        }
        if (linked.isNotEmpty()) {
            TandemActionButton(
                "Sync linked accounts",
                TandemActionButtonTone.PRIMARY,
                Modifier.fillMaxWidth().padding(TandemSpacing.medium),
                icon = Lucide.RefreshCw,
                enabled = !state.readOnlyMode && !mobileSession.isPerformingBudgetAction,
                loading = mobileSession.isPerformingBudgetAction,
            ) { onSync() }
        }
    }
}

internal fun linkedAccountsSectionDescription(
    accountCount: Int,
    loadState: BankDataLoadState,
    linkedAccountStatus: String,
): String =
    when {
        loadState == BankDataLoadState.LOADING && accountCount == 0 -> "Loading linked accounts…"
        loadState == BankDataLoadState.LOADING -> "Refreshing linked accounts…"
        loadState == BankDataLoadState.FAILED && accountCount == 0 -> "Couldn’t load linked accounts"
        loadState == BankDataLoadState.FAILED -> "Couldn’t refresh linked accounts"
        accountCount == 0 -> "No accounts are linked yet"
        else -> linkedAccountStatus
    }

/** Options for one linked account: relink it to another bank account or unlink it. */
@Composable
private fun ManageBankLinkDialog(
    managed: LinkedAccount?,
    onDismiss: () -> Unit,
    onRelink: (LinkedAccount) -> Unit,
    onUnlink: (LinkedAccount) -> Unit,
) {
    val palette = tandemPalette
    TandemChoiceDialog(visible = managed != null, onDismissRequest = onDismiss) {
        SheetCard(
            maxWidth = 480.dp,
            spacing = TandemSpacing.small,
            header = {
                TandemModalHeader(managed?.name.orEmpty(), onClose = onDismiss, leadingIcon = Lucide.Landmark)
            },
        ) {
            managed?.failure?.let {
                val browser = BankProviders.forSource(managed?.source) is BrowserBankProvider
                Text(
                    bankFailureMessage(it, browser),
                    color = palette.negative,
                    fontSize = TandemTypography.compactBody,
                )
            }
            ListRow(
                if (managed != null && BankProviders.forSource(managed.source) is BrowserBankProvider) {
                    "Sign in at the bank again"
                } else {
                    "Link to a different bank account"
                },
                "Keeps this budget account and its history",
                leading = RowLeading.Icon(Lucide.Link),
                onClick = {
                    val account = managed ?: return@ListRow
                    onRelink(account)
                },
            )
            ListRow(
                "Unlink",
                "Stops syncing. Transactions already imported stay.",
                leading = RowLeading.Icon(Lucide.Unlink),
                options = ListRowOptions(trailingColor = palette.negative),
                onClick = {
                    val account = managed ?: return@ListRow
                    onUnlink(account)
                },
            )
        }
    }
}
