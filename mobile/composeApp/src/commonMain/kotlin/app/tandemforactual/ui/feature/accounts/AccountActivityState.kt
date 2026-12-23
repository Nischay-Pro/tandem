@file:Suppress("ktlint:standard:function-naming")

package app.tandemforactual.ui.feature.accounts
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.MutableState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import app.tandemforactual.ui.core.ACCOUNT_RECONCILIATION_PAGE_SIZE
import app.tandemforactual.ui.core.format.missingNames
import app.tandemforactual.ui.core.format.rememberTodayIsoDate
import app.tandemforactual.ui.core.format.transactionDateLabels
import app.tandemforactual.ui.core.session.TandemMobileSession
import app.tandemforactual.ui.core.session.budget.pendingCategoryTransfersFor
import app.tandemforactual.ui.core.session.observeAccountActivityRecords
import app.tandemforactual.ui.core.session.observeClearedAccountBalance
import app.tandemforactual.ui.core.state.AccountActivitySnapshot
import app.tandemforactual.ui.core.state.AppState
import app.tandemforactual.ui.core.state.LiveAccountSummary
import app.tandemforactual.ui.core.state.MerchantIconMatcherPack
import app.tandemforactual.ui.core.state.TransactionItem
import app.tandemforactual.ui.core.state.buildLiveTransactionItems
import app.tandemforactual.ui.design.feedback.LoadState
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.collect
import kotlinx.coroutines.withContext

/** How many of the newest records to watch once [offset] older ones are asked for, so every loaded page stays current. */
internal fun accountActivityLimit(offset: Int): Int = offset + ACCOUNT_RECONCILIATION_PAGE_SIZE

/** Paged account activity and cleared balance shown on the account detail screen. */
internal class AccountActivityState(
    activity: MutableState<List<TransactionItem>>,
    offset: MutableState<Int>,
    hasMore: MutableState<Boolean>,
    loadingOlder: MutableState<Boolean>,
    clearedBalanceMinor: MutableState<Long?>,
    loaded: MutableState<Boolean>,
    reconcilable: MutableState<List<TransactionItem>>,
) {
    var activity by activity
    var offset by offset
    var hasMore by hasMore
    var loadingOlder by loadingOlder
    var clearedBalanceMinor by clearedBalanceMinor
    var loaded by loaded
    var reconcilable by reconcilable
}

/** Loading until the account's first page arrives, so an account with activity never flashes as empty. */
internal fun accountActivityLoadState(
    loaded: Boolean,
    shown: List<TransactionItem>,
): LoadState<List<TransactionItem>> =
    if (!loaded && shown.isEmpty()) LoadState.Loading else LoadState.of(shown, List<TransactionItem>::isEmpty)

@Composable
internal fun rememberAccountActivityState(
    state: AppState,
    mobileSession: TandemMobileSession,
    liveAccount: LiveAccountSummary?,
): AccountActivityState {
    val activity =
        remember(mobileSession, state.selectedBudgetId, liveAccount?.id) {
            mutableStateOf(
                mobileSession.activity
                    .cachedAccountActivity(state.selectedBudgetId, liveAccount?.id.orEmpty())
                    ?.transactions
                    .orEmpty(),
            )
        }
    val offset =
        remember(mobileSession, state.selectedBudgetId, liveAccount?.id) {
            mutableStateOf(mobileSession.activity.cachedAccountActivity(state.selectedBudgetId, liveAccount?.id.orEmpty())?.offset ?: 0)
        }
    val hasMore =
        remember(mobileSession, state.selectedBudgetId, liveAccount?.id) {
            mutableStateOf(
                mobileSession.activity.cachedAccountActivity(state.selectedBudgetId, liveAccount?.id.orEmpty())?.hasMore ?: false,
            )
        }
    val loaded =
        remember(mobileSession, state.selectedBudgetId, liveAccount?.id) {
            mutableStateOf(mobileSession.activity.cachedAccountActivity(state.selectedBudgetId, liveAccount?.id.orEmpty()) != null)
        }
    val reconcilable =
        remember(mobileSession, state.selectedBudgetId, liveAccount?.id) {
            mutableStateOf(
                mobileSession.activity
                    .cachedAccountActivity(state.selectedBudgetId, liveAccount?.id.orEmpty())
                    ?.reconcilable
                    .orEmpty(),
            )
        }
    val loadingOlder = remember(state.selectedBudgetId, liveAccount?.id) { mutableStateOf(false) }
    val clearedBalanceMinor = remember(state.selectedBudgetId, liveAccount?.id) { mutableStateOf<Long?>(null) }
    return AccountActivityState(activity, offset, hasMore, loadingOlder, clearedBalanceMinor, loaded, reconcilable)
}

/** Keeps the account's activity pages and cleared balance in sync with the local database. */
@Composable
internal fun AccountActivityEffects(
    activity: AccountActivityState,
    state: AppState,
    mobileSession: TandemMobileSession,
    liveAccount: LiveAccountSummary?,
    merchantIconMatcher: MerchantIconMatcherPack?,
) {
    val todayIso = rememberTodayIsoDate()
    val dateLabels = transactionDateLabels()
    val missing = missingNames()
    val categoryTransfers = mobileSession.budgetQueue.pendingCategoryTransfersFor(state.selectedBudgetId, mobileSession.categoryRecords)
    LaunchedEffect(
        mobileSession.databaseGeneration,
        state.selectedBudgetId,
        liveAccount?.id,
        activity.offset,
        mobileSession.accountRecords,
        mobileSession.payeeRecords,
        mobileSession.categoryRecords,
        mobileSession.budgetDisplaySettings,
        merchantIconMatcher,
        todayIso,
        dateLabels,
        missing,
        categoryTransfers,
    ) {
        val accountId = liveAccount?.id ?: return@LaunchedEffect
        val limit = accountActivityLimit(activity.offset)
        val accountActivityFlow =
            mobileSession.observeAccountActivityRecords(state.selectedBudgetId, accountId, limit = limit)
        if (accountActivityFlow == null) {
            activity.loaded = true
            return@LaunchedEffect
        }
        accountActivityFlow.collect { records ->
            val items =
                withContext(Dispatchers.Default) {
                    buildLiveTransactionItems(
                        records,
                        mobileSession.accountRecords,
                        mobileSession.payeeRecords,
                        mobileSession.categoryRecords,
                        mobileSession.budgetDisplaySettings,
                        merchantIconMatcher,
                        todayIso,
                        dateLabels,
                        missing,
                        categoryTransfers,
                    )
                }
            val page = items.filterNot(TransactionItem::isSplitParent)
            val hasMore = records.size == limit
            activity.activity = page
            activity.reconcilable = withContext(Dispatchers.Default) { reconcilableTransactions(records, items) }
            activity.hasMore = hasMore
            mobileSession.activity.cacheAccountActivity(
                state.selectedBudgetId,
                accountId,
                AccountActivitySnapshot(page, activity.offset, hasMore, activity.reconcilable),
            )
            activity.loadingOlder = false
            activity.loaded = true
        }
    }
    ClearedBalanceEffect(activity, state, mobileSession, liveAccount)
}

@Composable
private fun ClearedBalanceEffect(
    activity: AccountActivityState,
    state: AppState,
    mobileSession: TandemMobileSession,
    liveAccount: LiveAccountSummary?,
) {
    LaunchedEffect(state.selectedBudgetId, liveAccount?.id, mobileSession.databaseGeneration) {
        val accountId = liveAccount?.id ?: return@LaunchedEffect
        val clearedBalanceFlow = mobileSession.observeClearedAccountBalance(state.selectedBudgetId, accountId) ?: return@LaunchedEffect
        clearedBalanceFlow.collect { activity.clearedBalanceMinor = it }
    }
}
