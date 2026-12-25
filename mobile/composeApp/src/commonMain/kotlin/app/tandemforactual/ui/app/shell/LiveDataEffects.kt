@file:Suppress("ktlint:standard:function-naming")

package app.tandemforactual.ui.app.shell

import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.snapshotFlow
import androidx.compose.runtime.structuralEqualityPolicy
import app.tandemforactual.data.database.BudgetRecordEntity
import app.tandemforactual.data.store.observeAccountBalances
import app.tandemforactual.data.store.observeRecord
import app.tandemforactual.data.store.observeRecords
import app.tandemforactual.ui.core.BUDGET_MONTH_RECORD
import app.tandemforactual.ui.core.format.missingNames
import app.tandemforactual.ui.core.format.monthIdOf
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
import app.tandemforactual.ui.core.session.budget.countedMutationsFor
import app.tandemforactual.ui.core.session.budget.deletedCategoryIdsFor
import app.tandemforactual.ui.core.session.budget.pendingCategoryBudgetOverrides
import app.tandemforactual.ui.core.session.budget.pendingCategoryCarryoverOverrides
import app.tandemforactual.ui.core.session.budget.pendingCategoryCreatesFor
import app.tandemforactual.ui.core.session.budget.pendingCategoryGroupCreatesFor
import app.tandemforactual.ui.core.session.budget.pendingCategoryTransfersFor
import app.tandemforactual.ui.core.session.showsBudget
import app.tandemforactual.ui.core.state.AppState
import app.tandemforactual.ui.core.state.LiveBudgetMonthSummary
import app.tandemforactual.ui.core.state.LiveCategoryGroupSummary
import app.tandemforactual.ui.core.state.PendingCategorySummary
import app.tandemforactual.ui.core.state.buildLiveTransactionItems
import app.tandemforactual.ui.core.state.kindsFromPlanning
import app.tandemforactual.ui.core.state.liveAccountSummaries
import app.tandemforactual.ui.core.state.liveBudgetMonthSummary
import app.tandemforactual.ui.core.state.liveScheduleSummaries
import app.tandemforactual.ui.core.state.liveUncategorizedItems
import app.tandemforactual.ui.core.state.monthWalkStart
import app.tandemforactual.ui.core.state.owedOnly
import app.tandemforactual.ui.core.state.waitingActivityFor
import app.tandemforactual.ui.generated.resources.Res
import app.tandemforactual.ui.generated.resources.schedules_unnamed
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.emitAll
import kotlinx.coroutines.flow.flow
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

/** Each account's balance from every transaction on this device whatever its date, as Actual shows it, so unsent edits and deletes show at once; null until read. */
@Composable
private fun rememberLedgerBalances(
    mobileSession: TandemMobileSession,
    budgetId: String,
): Map<String, Long>? {
    val repository = mobileSession.repository
    val balances =
        remember(repository, budgetId) {
            repository?.takeIf { budgetId.isNotBlank() }?.observeAccountBalances(budgetId) ?: flowOf(null)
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
    val ready = mobileSession.showsBudget(ctx.state.selectedBudgetId)
    LaunchedEffect(
        ready,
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
                if (!ready) {
                    emptyList()
                } else {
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
    }
    LiveActivityTransactionsEffect(shell, mobileSession, ctx.state.selectedBudgetId, accountRecords, categoryTransfers)
    LiveSearchItemsEffect(shell, mobileSession, ctx.state.selectedBudgetId, accountRecords, categoryTransfers)
}

/** Keeps the live activity list to [budgetId]'s transactions, loading their first page when the list held another budget's. */
@Composable
internal fun LiveActivityTransactionsEffect(
    shell: AppShellState,
    mobileSession: TandemMobileSession,
    budgetId: String,
    accountRecords: List<BudgetRecordEntity>,
    categoryTransfers: Map<String, String>,
) {
    val todayIso = rememberTodayIsoDate()
    val dateLabels = transactionDateLabels()
    val missing = missingNames()
    val pageBudgetId = mobileSession.activity.activityTransactionPageBudgetId
    val ready = pageBudgetId == budgetId && mobileSession.showsBudget(budgetId)
    LaunchedEffect(budgetId) {
        if (budgetId.isBlank()) return@LaunchedEffect
        snapshotFlow {
            (mobileSession.activity.activityTransactionPageBudgetId != budgetId) to mobileSession.activity.activityTransactionPageGeneration
        }.collect { (other, _) ->
            if (other) mobileSession.activity.ensureActivityTransactionsLoaded(budgetId)
        }
    }
    val activityTransactionRecords = mobileSession.activity.activityTransactionRecords
    val activityTransactionRecordsVersion = mobileSession.activity.activityTransactionRecordsVersion
    val payeeRecords = mobileSession.payeeRecords
    val categoryRecords = mobileSession.categoryRecords
    val displaySettings = mobileSession.budgetDisplaySettings
    val activityItemCache = remember { LiveTransactionItemCache() }
    val windowItemCache = remember { LiveTransactionItemCache() }
    val window = mobileSession.activity.window
    val windowVersion = window.version
    LaunchedEffect(
        activityTransactionRecordsVersion,
        windowVersion,
        ready,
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
        val activityTransactionRecordsSnapshot = activityTransactionRecords.takeIf { ready }.orEmpty().toList()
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
        val shownWindow = window.rows.takeIf { ready && window.budgetId == budgetId }.orEmpty()
        val windowSnapshot = shownWindow.toList()
        val built =
            withContext(Dispatchers.Default) {
                activityItemCache.build(activityTransactionRecordsSnapshot, inputs) to windowItemCache.build(windowSnapshot, inputs)
            }
        shell.liveActivityTransactions = built.first
        shell.activityWindowTransactions = built.second
    }
}

/** Builds the rows of the search window as the list shows them, again whenever they or what they are named from change. */
@Composable
internal fun LiveSearchItemsEffect(
    shell: AppShellState,
    mobileSession: TandemMobileSession,
    budgetId: String,
    accountRecords: List<BudgetRecordEntity>,
    categoryTransfers: Map<String, String>,
) {
    val todayIso = rememberTodayIsoDate()
    val dateLabels = transactionDateLabels()
    val missing = missingNames()
    val cache = remember { LiveTransactionItemCache() }
    val searchWindow = mobileSession.activity.searchWindow
    val ready = mobileSession.activity.activityTransactionPageBudgetId == budgetId && mobileSession.showsBudget(budgetId)
    LaunchedEffect(
        searchWindow.version,
        ready,
        accountRecords,
        mobileSession.payeeRecords,
        mobileSession.categoryRecords,
        mobileSession.budgetDisplaySettings,
        shell.merchantIconMatcher,
        todayIso,
        dateLabels,
        missing,
        categoryTransfers,
    ) {
        val inputs =
            LiveTransactionInputs(
                accountRecords,
                mobileSession.payeeRecords,
                mobileSession.categoryRecords,
                mobileSession.budgetDisplaySettings,
                shell.merchantIconMatcher,
                todayIso,
                dateLabels,
                missing,
                categoryTransfers,
            )
        val rows = if (ready) searchWindow.rows.toList() else emptyList()
        searchWindow.items = withContext(Dispatchers.Default) { cache.build(rows, inputs) }
    }
}

/** Keeps the summary of the month Budget shows, and of this month, which goals and cards count whatever Budget shows. */
@Composable
internal fun LiveBudgetMonthEffect(
    state: AppState,
    shell: AppShellState,
    mobileSession: TandemMobileSession,
) {
    val budgetId = state.selectedBudgetId
    val selected = state.selectedMonthId
    val thisMonth = monthIdOf(rememberTodayIsoDate())
    LaunchedEffect(budgetId, thisMonth) { shell.currentBudgetMonth = null }
    key(thisMonth) {
        BudgetMonthSummaryEffect(state, mobileSession, selected, mobileSession.selectedBudgetMonthRecord) { summary ->
            shell.liveBudgetMonth = summary
            if (selected == thisMonth && summary != null) shell.currentBudgetMonth = summary
        }
    }
    if (selected != thisMonth) {
        val repository = mobileSession.repository
        val record by
            remember(
                repository,
                budgetId,
                thisMonth,
                mobileSession.databaseGeneration,
                mobileSession.authenticatedDevice?.principalId,
            ) {
                flow {
                    val owned = repository?.takeIf { mobileSession.isCurrentIdentityCacheOwner() }
                    emitAll(owned?.observeRecord(budgetId, BUDGET_MONTH_RECORD, thisMonth) ?: flowOf(null))
                }
            }.collectAsState(null)
        BudgetMonthSummaryEffect(state, mobileSession, thisMonth, record) { summary -> summary?.let { shell.currentBudgetMonth = it } }
    }
}

/** Rebuilds [monthId]'s budget summary with the queued, not yet synced category and transaction edits applied. */
@Composable
private fun BudgetMonthSummaryEffect(
    state: AppState,
    mobileSession: TandemMobileSession,
    monthId: String,
    record: BudgetRecordEntity?,
    onSummary: (LiveBudgetMonthSummary?) -> Unit,
) {
    val show by rememberUpdatedState(onSummary)
    val edits = rememberPendingBudgetEdits(state, mobileSession, monthId)
    val repository = mobileSession.repository
    val activity = mobileSession.waitingActivityFor(state.selectedBudgetId)
    val walking =
        remember(edits.pendingBudgetMutations, monthId, activity) {
            monthWalkStart(edits.pendingBudgetMutations, monthId, activity) != null
        }
    val monthHistory by
        remember(repository, state.selectedBudgetId, walking) {
            repository?.takeIf { walking }?.observeRecords(state.selectedBudgetId, BUDGET_MONTH_RECORD)
                ?: flowOf(emptyList<BudgetRecordEntity>())
        }.collectAsState(emptyList())
    LaunchedEffect(
        monthHistory,
        record,
        state.selectedBudgetId,
        mobileSession.categoryRecords,
        mobileSession.categoryGroupRecords,
        edits,
        monthId,
        activity,
    ) {
        val monthRecord =
            record?.takeIf {
                it.budgetId == state.selectedBudgetId && it.recordId == monthId
            }
        val monthCategories = mobileSession.categoryRecords
        val monthCategoryGroups = mobileSession.categoryGroupRecords
        val summary =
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
                    activity,
                )
            }
        show(summary)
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
private fun rememberPendingBudgetEdits(
    state: AppState,
    mobileSession: TandemMobileSession,
    monthId: String,
): PendingBudgetEdits {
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
        pendingBudgetMutations = rememberDerived(mobileSession, state) { budgetQueue.countedMutationsFor(state.selectedBudgetId) },
        categoryBudgetOverrides =
            rememberDerived(
                mobileSession,
                state,
                monthId,
            ) { budgetQueue.pendingCategoryBudgetOverrides(state.selectedBudgetId, monthId) },
        categoryCarryoverOverrides =
            rememberDerived(
                mobileSession,
                state,
                monthId,
            ) { budgetQueue.pendingCategoryCarryoverOverrides(state.selectedBudgetId, monthId) },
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
    val ready = mobileSession.showsBudget(ctx.state.selectedBudgetId)
    LaunchedEffect(
        ready,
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
                if (!ready) {
                    emptyList()
                } else {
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
}

/** [calculation] re-run only when the snapshot state it reads changes, not on every recomposition of the shell. */
@Composable
internal fun <T> rememberDerived(
    vararg keys: Any?,
    calculation: () -> T,
): T = remember(*keys) { derivedStateOf(structuralEqualityPolicy(), calculation) }.value
