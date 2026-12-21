@file:Suppress("ktlint:standard:function-naming")

package app.tandemforactual.ui.app.shell

import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.structuralEqualityPolicy
import app.tandemforactual.data.database.BudgetRecordEntity
import app.tandemforactual.data.store.observeAccountBalances
import app.tandemforactual.data.store.observeRecords
import app.tandemforactual.ui.core.BUDGET_MONTH_RECORD
import app.tandemforactual.ui.core.format.MissingNames
import app.tandemforactual.ui.core.format.TransactionDateLabels
import app.tandemforactual.ui.core.format.missingNames
import app.tandemforactual.ui.core.format.rememberTodayIsoDate
import app.tandemforactual.ui.core.format.transactionDateLabels
import app.tandemforactual.ui.core.session.QueuedBudgetReorder
import app.tandemforactual.ui.core.session.TandemMobileSession
import app.tandemforactual.ui.core.session.budget.accountNameOverridesFor
import app.tandemforactual.ui.core.session.budget.accountRecordsWithQueuedEdits
import app.tandemforactual.ui.core.session.budget.categoryGroupIdOverridesFor
import app.tandemforactual.ui.core.session.budget.categoryGroupNameOverridesFor
import app.tandemforactual.ui.core.session.budget.categoryGroupVisibilityOverridesFor
import app.tandemforactual.ui.core.session.budget.categoryNameOverridesFor
import app.tandemforactual.ui.core.session.budget.categoryVisibilityOverridesFor
import app.tandemforactual.ui.core.session.budget.deletedCategoryIdsFor
import app.tandemforactual.ui.core.session.budget.pendingBudgetMutationsFor
import app.tandemforactual.ui.core.session.budget.pendingCategoryBudgetOverrides
import app.tandemforactual.ui.core.session.budget.pendingCategoryCarryoverOverrides
import app.tandemforactual.ui.core.session.budget.pendingCategoryCreatesFor
import app.tandemforactual.ui.core.session.budget.pendingCategoryGroupCreatesFor
import app.tandemforactual.ui.core.session.budget.pendingCategoryTransfersFor
import app.tandemforactual.ui.core.state.LiveCategoryGroupSummary
import app.tandemforactual.ui.core.state.PendingActivityOverlay
import app.tandemforactual.ui.core.state.PendingCategorySummary
import app.tandemforactual.ui.core.state.buildLiveTransactionItems
import app.tandemforactual.ui.core.state.isOffBudgetAccount
import app.tandemforactual.ui.core.state.kindsFromPlanning
import app.tandemforactual.ui.core.state.liveAccountSummaries
import app.tandemforactual.ui.core.state.liveBudgetMonthSummary
import app.tandemforactual.ui.core.state.liveScheduleSummaries
import app.tandemforactual.ui.core.state.liveUncategorizedItems
import app.tandemforactual.ui.core.state.monthWalkStart
import app.tandemforactual.ui.core.state.owedOnly
import app.tandemforactual.ui.core.state.pendingTransactionActivity
import app.tandemforactual.ui.core.state.recordBody
import app.tandemforactual.ui.core.state.withPendingActivity
import app.tandemforactual.ui.generated.resources.Res
import app.tandemforactual.ui.generated.resources.schedules_unnamed
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.withContext
import org.jetbrains.compose.resources.stringResource

/** Rebuilds the live transaction, account and schedule lists from the session's records off the main thread. */
@Composable
internal fun LiveDataEffects(ctx: ShellContext) {
    val state = ctx.state
    val shell = ctx.shell
    val mobileSession = ctx.mobileSession
    LaunchedEffect(
        state.selectedBudgetId,
        mobileSession.budgetDisplaySettingsBudgetId,
        mobileSession.budgetDisplaySettings,
    ) {
        state.budgetDisplaySettings =
            mobileSession.budgetDisplaySettings.takeIf {
                mobileSession.budgetDisplaySettingsBudgetId == state.selectedBudgetId
            }
    }
    val budgetQueue = mobileSession.budgetQueue
    val accountRecords =
        rememberDerived(
            mobileSession,
            state,
        ) { budgetQueue.accountRecordsWithQueuedEdits(state.selectedBudgetId, mobileSession.accountRecords) }
    val categoryTransfers =
        rememberDerived(
            mobileSession,
            state,
        ) { budgetQueue.pendingCategoryTransfersFor(state.selectedBudgetId, mobileSession.categoryRecords) }
    LiveTransactionEffects(ctx, accountRecords, categoryTransfers)
    UncategorizedEffect(ctx, accountRecords)
    AccountAndScheduleEffects(ctx, accountRecords)
    AutomaticCategoryIconsEffect(ctx)
}

/** Rebuilds the account and schedule lists with the queued account edits applied. */
@Composable
private fun AccountAndScheduleEffects(
    ctx: ShellContext,
    accountRecords: List<BudgetRecordEntity>,
) {
    val state = ctx.state
    val shell = ctx.shell
    val mobileSession = ctx.mobileSession
    val budgetQueue = mobileSession.budgetQueue
    val accountNameOverrides = rememberDerived(mobileSession, state) { budgetQueue.accountNameOverridesFor(state.selectedBudgetId) }
    val accountKinds = mobileSession.planning.accountKinds
    val cardNetworks = mobileSession.planning.accountCardNetworks
    val linkedKinds = mobileSession.planning.kindsFromPlanning()
    val unnamedSchedule = stringResource(Res.string.schedules_unnamed)
    val today = rememberTodayIsoDate()
    val accountGroups = mobileSession.accountGroupRecords
    val ledgerBalances = rememberLedgerBalances(mobileSession, state.selectedBudgetId)
    LaunchedEffect(
        accountRecords,
        accountGroups,
        accountNameOverrides,
        accountKinds,
        cardNetworks,
        ledgerBalances,
        linkedKinds,
    ) {
        shell.liveAccounts =
            withContext(Dispatchers.Default) {
                liveAccountSummaries(
                    accountRecords,
                    accountGroups,
                    accountNameOverrides,
                    accountKinds,
                    cardNetworks,
                    ledgerBalances,
                    linkedKinds,
                )
            }
    }
    LaunchedEffect(
        mobileSession.scheduleRecords,
        mobileSession.payeeRecords,
        accountRecords,
        mobileSession.ruleRecords,
        mobileSession.schedules.pendingScheduleActions,
        unnamedSchedule,
        mobileSession.transactionRecords,
        today,
    ) {
        val schedules = mobileSession.scheduleRecords
        val payees = mobileSession.payeeRecords
        val rules = mobileSession.ruleRecords
        val pendingScheduleActions = mobileSession.schedules.pendingScheduleActions
        shell.liveSchedules =
            withContext(Dispatchers.Default) {
                liveScheduleSummaries(schedules, payees, accountRecords, rules, pendingScheduleActions, unnamedSchedule)
                    .owedOnly(mobileSession.repository, state.selectedBudgetId, today)
            }
    }
}

/** Each account's balance from the transactions on this device, so unsent edits and deletes show at once; null until read. */
@Composable
private fun rememberLedgerBalances(
    mobileSession: TandemMobileSession,
    budgetId: String,
): Map<String, Long>? {
    val repository = mobileSession.repository
    val todayIso = rememberTodayIsoDate()
    val balances =
        remember(repository, budgetId, todayIso) {
            repository?.takeIf { budgetId.isNotBlank() }?.observeAccountBalances(budgetId, todayIso) ?: flowOf(null)
        }
    return balances.collectAsState(null).value
}

/** The live transaction and activity lists, rebuilt when their records change or the day turns over. */
@Composable
private fun LiveTransactionEffects(
    ctx: ShellContext,
    accountRecords: List<BudgetRecordEntity>,
    categoryTransfers: Map<String, String>,
) {
    val shell = ctx.shell
    val mobileSession = ctx.mobileSession
    val transactionRecords = mobileSession.transactionRecords
    val payeeRecords = mobileSession.payeeRecords
    val categoryRecords = mobileSession.categoryRecords
    val displaySettings = mobileSession.budgetDisplaySettings
    val todayIso = rememberTodayIsoDate()
    val dateLabels = transactionDateLabels()
    val missing = missingNames()
    LaunchedEffect(
        transactionRecords,
        accountRecords,
        payeeRecords,
        categoryRecords,
        displaySettings,
        shell.merchantIconMatcher,
        todayIso,
        dateLabels,
        missing,
        categoryTransfers,
    ) {
        shell.liveTransactions =
            withContext(Dispatchers.Default) {
                buildLiveTransactionItems(
                    transactionRecords,
                    accountRecords,
                    payeeRecords,
                    categoryRecords,
                    displaySettings,
                    shell.merchantIconMatcher,
                    todayIso,
                    dateLabels,
                    missing,
                    categoryTransfers,
                )
            }
    }
    LiveActivityTransactionsEffect(ctx, accountRecords, todayIso, dateLabels, missing, categoryTransfers)
}

@Composable
private fun LiveActivityTransactionsEffect(
    ctx: ShellContext,
    accountRecords: List<BudgetRecordEntity>,
    todayIso: String,
    dateLabels: TransactionDateLabels,
    missing: MissingNames,
    categoryTransfers: Map<String, String>,
) {
    val shell = ctx.shell
    val mobileSession = ctx.mobileSession
    val activityTransactionRecords = mobileSession.activity.activityTransactionRecords
    val activityTransactionRecordsVersion = mobileSession.activity.activityTransactionRecordsVersion
    val payeeRecords = mobileSession.payeeRecords
    val categoryRecords = mobileSession.categoryRecords
    val displaySettings = mobileSession.budgetDisplaySettings
    val activityItemCache = remember { LiveTransactionItemCache() }
    LaunchedEffect(
        activityTransactionRecordsVersion,
        accountRecords,
        payeeRecords,
        categoryRecords,
        displaySettings,
        shell.merchantIconMatcher,
        todayIso,
        dateLabels,
        missing,
        categoryTransfers,
    ) {
        val activityTransactionRecordsSnapshot = activityTransactionRecords.toList()
        val inputs =
            LiveTransactionInputs(
                accountRecords,
                payeeRecords,
                categoryRecords,
                displaySettings,
                shell.merchantIconMatcher,
                todayIso,
                dateLabels,
                missing,
                categoryTransfers,
            )
        shell.liveActivityTransactions =
            withContext(Dispatchers.Default) { activityItemCache.build(activityTransactionRecordsSnapshot, inputs) }
    }
}

/** Rebuilds the selected month's budget summary with the queued, not yet synced category and transaction edits applied. */
@Composable
internal fun LiveBudgetMonthEffect(ctx: ShellContext) {
    val state = ctx.state
    val mobileSession = ctx.mobileSession
    val edits = rememberPendingBudgetEdits(ctx)
    val activityOverlay = remember(state.selectedBudgetId) { PendingActivityOverlay() }
    val repository = mobileSession.repository
    val walking =
        remember(edits.pendingBudgetMutations, state.selectedMonthId) {
            monthWalkStart(edits.pendingBudgetMutations, state.selectedMonthId) != null
        }
    val monthHistory by
        remember(repository, state.selectedBudgetId, walking) {
            repository?.takeIf { walking }?.observeRecords(state.selectedBudgetId, BUDGET_MONTH_RECORD)
                ?: flowOf(emptyList<BudgetRecordEntity>())
        }.collectAsState(emptyList())
    LaunchedEffect(
        monthHistory,
        mobileSession.selectedBudgetMonthRecord,
        mobileSession.categoryRecords,
        mobileSession.categoryGroupRecords,
        edits,
        state.selectedMonthId,
        mobileSession.pendingWrites,
        mobileSession.accountRecords,
    ) {
        val monthRecord =
            mobileSession.selectedBudgetMonthRecord?.takeIf {
                it.budgetId == state.selectedBudgetId && it.recordId == state.selectedMonthId
            }
        val monthCategories = mobileSession.categoryRecords
        val monthCategoryGroups = mobileSession.categoryGroupRecords
        val activity = activityOverlay.activityFor(mobileSession, state.selectedMonthId, monthRecord)
        ctx.shell.liveBudgetMonth =
            withContext(Dispatchers.Default) {
                liveBudgetMonthSummary(
                    monthRecord,
                    monthCategories,
                    monthCategoryGroups,
                    edits.categoryVisibilityOverrides,
                    edits.categoryGroupNameOverrides,
                    edits.categoryNameOverrides,
                    edits.categoryGroupIdOverrides,
                    edits.categoryGroupVisibilityOverrides,
                    edits.deletedCategoryIds,
                    edits.pendingCategoryGroups,
                    edits.pendingCategories,
                    edits.categoryBudgetOverrides,
                    edits.categoryCarryoverOverrides,
                    edits.pendingBudgetMutations,
                    monthHistory,
                )?.withPendingActivity(activity)
            }
    }
}

private data class PendingBudgetEdits(
    val categoryVisibilityOverrides: Map<String, Boolean>,
    val categoryGroupNameOverrides: Map<String, String>,
    val categoryNameOverrides: Map<String, String>,
    val categoryGroupIdOverrides: Map<String, String>,
    val categoryGroupVisibilityOverrides: Map<String, Boolean>,
    val deletedCategoryIds: Set<String>,
    val pendingCategoryGroups: List<LiveCategoryGroupSummary>,
    val pendingCategories: List<PendingCategorySummary>,
    val pendingBudgetMutations: List<QueuedBudgetReorder>,
    val categoryBudgetOverrides: Map<String, Long>,
    val categoryCarryoverOverrides: Map<String, Boolean>,
)

@Composable
private fun rememberPendingBudgetEdits(ctx: ShellContext): PendingBudgetEdits {
    val state = ctx.state
    val mobileSession = ctx.mobileSession
    val budgetQueue = mobileSession.budgetQueue
    return PendingBudgetEdits(
        categoryVisibilityOverrides =
            rememberDerived(mobileSession, state) { budgetQueue.categoryVisibilityOverridesFor(state.selectedBudgetId) },
        categoryGroupNameOverrides =
            rememberDerived(mobileSession, state) { budgetQueue.categoryGroupNameOverridesFor(state.selectedBudgetId) },
        categoryNameOverrides = rememberDerived(mobileSession, state) { budgetQueue.categoryNameOverridesFor(state.selectedBudgetId) },
        categoryGroupIdOverrides =
            rememberDerived(
                mobileSession,
                state,
            ) { budgetQueue.categoryGroupIdOverridesFor(state.selectedBudgetId) },
        categoryGroupVisibilityOverrides =
            rememberDerived(mobileSession, state) { budgetQueue.categoryGroupVisibilityOverridesFor(state.selectedBudgetId) },
        deletedCategoryIds = rememberDerived(mobileSession, state) { budgetQueue.deletedCategoryIdsFor(state.selectedBudgetId) },
        pendingCategoryGroups =
            rememberDerived(
                mobileSession,
                state,
            ) { budgetQueue.pendingCategoryGroupCreatesFor(state.selectedBudgetId) },
        pendingCategories = rememberDerived(mobileSession, state) { budgetQueue.pendingCategoryCreatesFor(state.selectedBudgetId) },
        pendingBudgetMutations = rememberDerived(mobileSession, state) { budgetQueue.pendingBudgetMutationsFor(state.selectedBudgetId) },
        categoryBudgetOverrides =
            rememberDerived(
                mobileSession,
                state,
            ) { budgetQueue.pendingCategoryBudgetOverrides(state.selectedBudgetId, state.selectedMonthId) },
        categoryCarryoverOverrides =
            rememberDerived(
                mobileSession,
                state,
            ) { budgetQueue.pendingCategoryCarryoverOverrides(state.selectedBudgetId, state.selectedMonthId) },
    )
}

/** Category activity from transaction edits the selected month doesn't include yet. */
private fun PendingActivityOverlay.activityFor(
    mobileSession: TandemMobileSession,
    monthId: String,
    monthRecord: BudgetRecordEntity?,
): Map<String, Long> {
    val writes = mobileSession.pendingWrites
    val offBudgetAccountIds = mobileSession.accountRecords.filter { it.recordBody().isOffBudgetAccount() }.mapTo(HashSet()) { it.recordId }
    return update(
        pendingTransactionActivity(writes, monthId, offBudgetAccountIds),
        writes.mapTo(HashSet()) { it.operationId },
        monthRecord?.let { "${it.recordId}|${it.remoteRevision}" },
    )
}

/** Builds every transaction waiting for a category, for Home's count, its review inbox and the review screen. */
@Composable
private fun UncategorizedEffect(
    ctx: ShellContext,
    accountRecords: List<BudgetRecordEntity>,
) {
    val mobileSession = ctx.mobileSession
    val shell = ctx.shell
    val records = mobileSession.uncategorizedTransactionRecords
    val payeeRecords = mobileSession.payeeRecords
    val categoryRecords = mobileSession.categoryRecords
    val displaySettings = mobileSession.budgetDisplaySettings
    val todayIso = rememberTodayIsoDate()
    val dateLabels = transactionDateLabels()
    val missing = missingNames()
    LaunchedEffect(
        records,
        accountRecords,
        payeeRecords,
        categoryRecords,
        displaySettings,
        shell.merchantIconMatcher,
        todayIso,
        dateLabels,
        missing,
    ) {
        shell.liveUncategorized =
            withContext(Dispatchers.Default) {
                liveUncategorizedItems(
                    records,
                    accountRecords,
                    payeeRecords,
                    categoryRecords,
                    displaySettings,
                    shell.merchantIconMatcher,
                    todayIso,
                    dateLabels,
                    missing,
                )
            }
    }
}

/** [calculation] re-run only when the snapshot state it reads changes, not on every recomposition of the shell. */
@Composable
internal fun <T> rememberDerived(
    vararg keys: Any?,
    calculation: () -> T,
): T = remember(*keys) { derivedStateOf(structuralEqualityPolicy(), calculation) }.value
