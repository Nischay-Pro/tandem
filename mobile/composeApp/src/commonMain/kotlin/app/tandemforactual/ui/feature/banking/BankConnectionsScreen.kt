@file:Suppress("ktlint:standard:function-naming")

package app.tandemforactual.ui.feature.banking

import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import app.tandemforactual.data.actual.LinkedAccount
import app.tandemforactual.data.regions.global.bank.BankProviders
import app.tandemforactual.data.regions.global.bank.BrowserBankProvider
import app.tandemforactual.ui.core.format.UiText
import app.tandemforactual.ui.core.format.bankFailureMessage
import app.tandemforactual.ui.core.format.budgetCurrencyCode
import app.tandemforactual.ui.core.format.keepTogether
import app.tandemforactual.ui.core.format.platformFormatDateAtEpochMilliseconds
import app.tandemforactual.ui.core.format.pluralUiText
import app.tandemforactual.ui.core.format.resolve
import app.tandemforactual.ui.core.format.uiText
import app.tandemforactual.ui.core.session.TandemMobileSession
import app.tandemforactual.ui.core.session.budgetActionFeedbackMessage
import app.tandemforactual.ui.core.state.AppNavigation
import app.tandemforactual.ui.core.state.AppRoute
import app.tandemforactual.ui.core.state.AppState
import app.tandemforactual.ui.core.state.LiveAccountSummary
import app.tandemforactual.ui.core.ui.LocalMaskNames
import app.tandemforactual.ui.core.ui.SignCheckFlagsEffect
import app.tandemforactual.ui.core.ui.SignCheckResultMessage
import app.tandemforactual.ui.core.ui.accountTypeIcon
import app.tandemforactual.ui.core.ui.bankLinkBadge
import app.tandemforactual.ui.core.ui.maskedName
import app.tandemforactual.ui.core.usage.UsageSubject
import app.tandemforactual.ui.core.usage.transactionCountText
import app.tandemforactual.ui.design.buttons.TandemActionButton
import app.tandemforactual.ui.design.buttons.TandemActionButtonTone
import app.tandemforactual.ui.design.buttons.TandemModalHeader
import app.tandemforactual.ui.design.cards.IntroCard
import app.tandemforactual.ui.design.feedback.BodyText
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
import app.tandemforactual.ui.generated.resources.bank_cancel
import app.tandemforactual.ui.generated.resources.bank_connections_linked_account_count
import app.tandemforactual.ui.generated.resources.bank_intro
import app.tandemforactual.ui.generated.resources.bank_last_sync_failed
import app.tandemforactual.ui.generated.resources.bank_linked_accounts
import app.tandemforactual.ui.generated.resources.bank_linked_load_failed
import app.tandemforactual.ui.generated.resources.bank_linked_load_failed_detail
import app.tandemforactual.ui.generated.resources.bank_linked_loading
import app.tandemforactual.ui.generated.resources.bank_linked_none
import app.tandemforactual.ui.generated.resources.bank_linked_refresh_failed
import app.tandemforactual.ui.generated.resources.bank_linked_refresh_failed_detail
import app.tandemforactual.ui.generated.resources.bank_linked_refreshing
import app.tandemforactual.ui.generated.resources.bank_not_synced_yet
import app.tandemforactual.ui.generated.resources.bank_relink_choose
import app.tandemforactual.ui.generated.resources.bank_relink_detail
import app.tandemforactual.ui.generated.resources.bank_relink_other
import app.tandemforactual.ui.generated.resources.bank_sign_in_again
import app.tandemforactual.ui.generated.resources.bank_sync_linked
import app.tandemforactual.ui.generated.resources.bank_synced_at
import app.tandemforactual.ui.generated.resources.bank_try_again
import app.tandemforactual.ui.generated.resources.bank_unlink
import app.tandemforactual.ui.generated.resources.bank_unlink_detail
import app.tandemforactual.ui.generated.resources.bank_unlink_message
import app.tandemforactual.ui.generated.resources.bank_unlink_title
import com.composables.icons.lucide.Link
import com.composables.icons.lucide.Lucide
import com.composables.icons.lucide.RefreshCw
import com.composables.icons.lucide.Unlink
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.launch
import org.jetbrains.compose.resources.stringResource

/** Links budget accounts to the bank providers set up on the Actual server, grouped by where each provider works. */
@Composable
internal fun BankConnectionsScreen(
    state: AppState,
    mobileSession: TandemMobileSession,
    liveAccounts: List<LiveAccountSummary>,
    navigation: AppNavigation,
) {
    val scope = rememberCoroutineScope()
    val password = state.encryptedPassword.takeIf { it.isNotBlank() }
    SignCheckFlagsEffect(state, mobileSession, liveAccounts)
    val linked = mobileSession.banking.linkedAccountsForBudget(state.selectedBudgetId)
    val ui = rememberBankConnectionsState(state)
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
            mobileSession.banking.loadReviewNewTransactions(state.selectedBudgetId, password)
            ui.syncIntervalLoadState = BankDataLoadState.LOADED
        } catch (error: CancellationException) {
            throw error
        } catch (_: Exception) {
            ui.syncIntervalLoadState = BankDataLoadState.FAILED
        }
    }
    val actions = BankConnectionsActions(ui, scope, state, mobileSession, password)
    BankConnectionsRestoreEffect(state, mobileSession, ui, actions, linked)
    BankConnectionsContent(state, mobileSession, liveAccounts, linked, ui, actions, password) { accountId ->
        state.selectedAccountId = accountId
        navigation.open(AppRoute.ACCOUNT_DETAIL)
    }
    BankConnectionsDialogs(ui, mobileSession, state.selectedBudgetId, liveAccounts, linked, actions)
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
    onOpenAccount: (String) -> Unit,
) {
    PageColumn(verticalSpacing = TandemSpacing.large) {
        IntroCard(
            stringResource(Res.string.bank_intro),
        )
        budgetActionFeedbackMessage(mobileSession)
        SignCheckResultMessage(state, mobileSession, onOpenAccount)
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
            mobileSession.sessionScope.launch { mobileSession.banking.setSyncInterval(state.selectedBudgetId, minutes, password) }
        }
        BankReviewNewCard(
            mobileSession.banking.reviewsNewTransactionsForBudget(state.selectedBudgetId),
            enabled = !state.readOnlyMode,
        ) { on ->
            mobileSession.sessionScope.launch { mobileSession.banking.setReviewNewTransactions(state.selectedBudgetId, on, password) }
        }
        ui.relinkFor?.let { target ->
            InlineMessage(
                stringResource(Res.string.bank_relink_choose, maskedName(target.name)),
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
            onSetUpSimpleFin = actions.simpleFin::openSimpleFinSetup,
        )
    }
}

@Composable
private fun BankConnectionsDialogs(
    ui: BankConnectionsState,
    mobileSession: TandemMobileSession,
    budgetId: String,
    liveAccounts: List<LiveAccountSummary>,
    linked: List<LinkedAccount>,
    actions: BankConnectionsActions,
) {
    ManageBankLinkDialog(ui.managing, onDismiss = { ui.managing = null }, onRelink = actions::relink, onUnlink = actions::confirmUnlink)
    ui.unlinking?.let { account ->
        UnlinkBankDialog(account, mobileSession, budgetId, onDismiss = { ui.unlinking = null }) { actions.unlink(account) }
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
        onSave = actions.simpleFin::saveSimpleFinToken,
        onRemove = actions.simpleFin::removeSimpleFinBudgetToken,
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
    val lastSyncFailed = stringResource(Res.string.bank_last_sync_failed)
    val notSynced = stringResource(Res.string.bank_not_synced_yet)
    SectionCard(
        stringResource(Res.string.bank_linked_accounts),
        linkedAccountsSectionDescription(
            linked.size,
            loadState,
            pluralUiText(Res.plurals.bank_connections_linked_account_count, linked.size, linked.size),
        ).resolve(),
    ) {
        if (loadState == BankDataLoadState.FAILED) LinkedAccountsLoadFailure(linked.isEmpty(), onRetry)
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
                            account.failure != null -> lastSyncFailed
                            last == null -> notSynced
                            else -> stringResource(Res.string.bank_synced_at, keepTogether(platformFormatDateAtEpochMilliseconds(last)))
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
                stringResource(Res.string.bank_sync_linked),
                TandemActionButtonTone.PRIMARY,
                Modifier.fillMaxWidth().padding(TandemSpacing.medium),
                icon = Lucide.RefreshCw,
                enabled = !state.readOnlyMode && !mobileSession.isPerformingBudgetAction,
                loading = mobileSession.isPerformingBudgetAction,
            ) { onSync() }
        }
    }
}

@Composable
private fun LinkedAccountsLoadFailure(
    nothingLoaded: Boolean,
    onRetry: () -> Unit,
) {
    InlineMessage(
        if (nothingLoaded) {
            stringResource(Res.string.bank_linked_load_failed_detail)
        } else {
            stringResource(Res.string.bank_linked_refresh_failed_detail)
        },
        InlineMessageKind.ERROR,
    )
    ListRow(
        stringResource(Res.string.bank_try_again),
        leading = RowLeading.Icon(Lucide.RefreshCw),
        options = ListRowOptions(showChevron = false),
        onClick = onRetry,
    )
}

internal fun linkedAccountsSectionDescription(
    accountCount: Int,
    loadState: BankDataLoadState,
    linkedAccountStatus: UiText,
): UiText =
    when {
        loadState == BankDataLoadState.LOADING && accountCount == 0 -> uiText(Res.string.bank_linked_loading)
        loadState == BankDataLoadState.LOADING -> uiText(Res.string.bank_linked_refreshing)
        loadState == BankDataLoadState.FAILED && accountCount == 0 -> uiText(Res.string.bank_linked_load_failed)
        loadState == BankDataLoadState.FAILED -> uiText(Res.string.bank_linked_refresh_failed)
        accountCount == 0 -> uiText(Res.string.bank_linked_none)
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
                TandemModalHeader(managed?.name.orEmpty(), onClose = onDismiss)
            },
        ) {
            managed?.failure?.let {
                val browser = BankProviders.forSource(managed.source) is BrowserBankProvider
                Text(
                    bankFailureMessage(it, browser).resolve(),
                    color = palette.negative,
                    fontSize = TandemTypography.compactBody,
                )
            }
            ListRow(
                if (managed != null && BankProviders.forSource(managed.source) is BrowserBankProvider) {
                    stringResource(Res.string.bank_sign_in_again)
                } else {
                    stringResource(Res.string.bank_relink_other)
                },
                stringResource(Res.string.bank_relink_detail),
                leading = RowLeading.Icon(Lucide.Link),
                onClick = {
                    val account = managed ?: return@ListRow
                    onRelink(account)
                },
            )
            ListRow(
                stringResource(Res.string.bank_unlink),
                stringResource(Res.string.bank_unlink_detail),
                leading = RowLeading.Icon(Lucide.Unlink),
                options = ListRowOptions(titleColor = palette.negative),
                onClick = {
                    val account = managed ?: return@ListRow
                    onUnlink(account)
                },
            )
        }
    }
}

@Composable
internal fun UnlinkBankDialog(
    account: LinkedAccount,
    mobileSession: TandemMobileSession,
    budgetId: String,
    onDismiss: () -> Unit,
    onConfirm: () -> Unit,
) {
    DestructiveConfirmationDialog(
        title = stringResource(Res.string.bank_unlink_title, maskedName(account.name)),
        message = stringResource(Res.string.bank_unlink_message),
        confirmLabel = stringResource(Res.string.bank_unlink),
        dismissLabel = stringResource(Res.string.bank_cancel),
        content = {
            if (LocalMaskNames.current) {
                transactionCountText(mobileSession, budgetId, UsageSubject.ACCOUNT, account.id)?.let { BodyText(it) }
            }
        },
        onDismissRequest = onDismiss,
        onConfirm = onConfirm,
    )
}
