@file:Suppress("ktlint:standard:function-naming")

package app.tandemforactual.ui.app.shell

import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.structuralEqualityPolicy
import app.tandemforactual.data.database.BudgetRecordEntity
import app.tandemforactual.ui.core.format.missingNames
import app.tandemforactual.ui.core.format.rememberTodayIsoDate
import app.tandemforactual.ui.core.format.transactionDateLabels
import app.tandemforactual.ui.core.session.TandemMobileSession
import app.tandemforactual.ui.core.session.budget.accountClosedOverridesFor
import app.tandemforactual.ui.core.session.budget.accountNameOverridesFor
import app.tandemforactual.ui.core.session.budget.accountRecordsWithPendingCreates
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
import app.tandemforactual.ui.core.state.PendingActivityOverlay
import app.tandemforactual.ui.core.state.buildLiveTransactionItems
import app.tandemforactual.ui.core.state.isOffBudgetAccount
import app.tandemforactual.ui.core.state.liveAccountSummaries
import app.tandemforactual.ui.core.state.liveBudgetMonthSummary
import app.tandemforactual.ui.core.state.liveScheduleSummaries
import app.tandemforactual.ui.core.state.liveUncategorizedItems
import app.tandemforactual.ui.core.state.pendingTransactionActivity
import app.tandemforactual.ui.core.state.recordBody
import app.tandemforactual.ui.core.state.withPendingActivity
import app.tandemforactual.ui.generated.resources.Res
import app.tandemforactual.ui.generated.resources.schedules_unnamed
import kotlinx.coroutines.Dispatchers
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
        ) { budgetQueue.accountRecordsWithPendingCreates(state.selectedBudgetId, mobileSession.accountRecords) }
    LiveTransactionEffects(ctx, accountRecords)
    UncategorizedEffect(ctx, accountRecords)
    AccountAndScheduleEffects(ctx, accountRecords)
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
    val accountClosedOverrides = rememberDerived(mobileSession, state) { budgetQueue.accountClosedOverridesFor(state.selectedBudgetId) }
    val accountKinds = mobileSession.planning.accountKinds
    val cardNetworks = mobileSession.planning.accountCardNetworks
    val unnamedSchedule = stringResource(Res.string.schedules_unnamed)
    val accountGroups = mobileSession.accountGroupRecords
    LaunchedEffect(accountRecords, accountGroups, accountNameOverrides, accountClosedOverrides, accountKinds, cardNetworks) {
        shell.liveAccounts =
            withContext(Dispatchers.Default) {
                liveAccountSummaries(
                    accountRecords,
                    accountGroups,
                    accountNameOverrides,
                    accountClosedOverrides,
                    accountKinds,
                    cardNetworks,
                )
            }
    }
    LaunchedEffect(
        mobileSession.scheduleRecords,
        mobileSession.payeeRecords,
        accountRecords,
        mobileSession.schedules.pendingScheduleActions,
        unnamedSchedule,
    ) {
        val schedules = mobileSession.scheduleRecords
        val payees = mobileSession.payeeRecords
        val pendingScheduleActions = mobileSession.schedules.pendingScheduleActions
        shell.liveSchedules =
            withContext(Dispatchers.Default) {
                liveScheduleSummaries(schedules, payees, accountRecords, pendingScheduleActions, unnamedSchedule)
            }
    }
}

/** The live transaction and activity lists, rebuilt when their records change or the day turns over. */
@Composable
private fun LiveTransactionEffects(
    ctx: ShellContext,
    accountRecords: List<BudgetRecordEntity>,
) {
    val shell = ctx.shell
    val mobileSession = ctx.mobileSession
    val transactionRecords = mobileSession.transactionRecords
    val activityTransactionRecords = mobileSession.activity.activityTransactionRecords
    val activityTransactionRecordsVersion = mobileSession.activity.activityTransactionRecordsVersion
    val payeeRecords = mobileSession.payeeRecords
    val categoryRecords = mobileSession.categoryRecords
    val displaySettings = mobileSession.budgetDisplaySettings
    val todayIso = rememberTodayIsoDate()
    val dateLabels = transactionDateLabels()
    val missing = missingNames()
    val activityItemCache = remember { LiveTransactionItemCache() }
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
                )
            }
    }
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
    val budgetQueue = mobileSession.budgetQueue
    val categoryVisibilityOverrides =
        rememberDerived(mobileSession, state) { budgetQueue.categoryVisibilityOverridesFor(state.selectedBudgetId) }
    val categoryGroupNameOverrides =
        rememberDerived(mobileSession, state) { budgetQueue.categoryGroupNameOverridesFor(state.selectedBudgetId) }
    val categoryNameOverrides = rememberDerived(mobileSession, state) { budgetQueue.categoryNameOverridesFor(state.selectedBudgetId) }
    val categoryGroupIdOverrides = rememberDerived(mobileSession, state) { budgetQueue.categoryGroupIdOverridesFor(state.selectedBudgetId) }
    val categoryGroupVisibilityOverrides =
        rememberDerived(mobileSession, state) { budgetQueue.categoryGroupVisibilityOverridesFor(state.selectedBudgetId) }
    val deletedCategoryIds = rememberDerived(mobileSession, state) { budgetQueue.deletedCategoryIdsFor(state.selectedBudgetId) }
    val pendingCategoryGroups = rememberDerived(mobileSession, state) { budgetQueue.pendingCategoryGroupCreatesFor(state.selectedBudgetId) }
    val pendingCategories = rememberDerived(mobileSession, state) { budgetQueue.pendingCategoryCreatesFor(state.selectedBudgetId) }
    val pendingBudgetMutations = rememberDerived(mobileSession, state) { budgetQueue.pendingBudgetMutationsFor(state.selectedBudgetId) }
    val categoryBudgetOverrides =
        rememberDerived(mobileSession, state) { budgetQueue.pendingCategoryBudgetOverrides(state.selectedBudgetId, state.selectedMonthId) }
    val categoryCarryoverOverrides =
        rememberDerived(
            mobileSession,
            state,
        ) { budgetQueue.pendingCategoryCarryoverOverrides(state.selectedBudgetId, state.selectedMonthId) }
    val activityOverlay = remember(state.selectedBudgetId) { PendingActivityOverlay() }
    LaunchedEffect(
        mobileSession.selectedBudgetMonthRecord,
        mobileSession.categoryRecords,
        mobileSession.categoryGroupRecords,
        categoryVisibilityOverrides,
        categoryGroupNameOverrides,
        categoryNameOverrides,
        categoryGroupIdOverrides,
        categoryGroupVisibilityOverrides,
        deletedCategoryIds,
        pendingCategoryGroups,
        pendingCategories,
        pendingBudgetMutations,
        categoryBudgetOverrides,
        categoryCarryoverOverrides,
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
                    categoryVisibilityOverrides,
                    categoryGroupNameOverrides,
                    categoryNameOverrides,
                    categoryGroupIdOverrides,
                    categoryGroupVisibilityOverrides,
                    deletedCategoryIds,
                    pendingCategoryGroups,
                    pendingCategories,
                    categoryBudgetOverrides,
                    categoryCarryoverOverrides,
                    pendingBudgetMutations,
                )?.withPendingActivity(activity)
            }
    }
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
