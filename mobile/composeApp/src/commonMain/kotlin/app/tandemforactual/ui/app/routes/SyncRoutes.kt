@file:Suppress("ktlint:standard:function-naming")

package app.tandemforactual.ui.app.routes

import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import app.tandemforactual.data.database.OutboxOperationEntity
import app.tandemforactual.ui.app.AppMenuItem
import app.tandemforactual.ui.app.MenuEntry
import app.tandemforactual.ui.app.ScreenContext
import app.tandemforactual.ui.core.BUDGET_MUTATION_RECORD
import app.tandemforactual.ui.core.REJECTED_STATUS
import app.tandemforactual.ui.core.SCHEDULE_ACTION_RECORD
import app.tandemforactual.ui.core.UNCERTAIN_STATUS
import app.tandemforactual.ui.core.format.pluralUiText
import app.tandemforactual.ui.core.format.uiText
import app.tandemforactual.ui.core.session.waitsForNewerChoice
import app.tandemforactual.ui.core.state.AppRoute
import app.tandemforactual.ui.feature.sync.BudgetMutationReviewScreen
import app.tandemforactual.ui.feature.sync.ChangeHistoryScreen
import app.tandemforactual.ui.feature.sync.ConflictInboxScreen
import app.tandemforactual.ui.feature.sync.ConflictReviewScreen
import app.tandemforactual.ui.feature.sync.NewerScheduleChangeScreen
import app.tandemforactual.ui.feature.sync.PendingChangesScreen
import app.tandemforactual.ui.feature.sync.RejectedWriteScreen
import app.tandemforactual.ui.feature.sync.ReplacedBudgetWriteScreen
import app.tandemforactual.ui.feature.sync.ScheduleChangeReviewScreen
import app.tandemforactual.ui.feature.sync.SyncCenterScreen
import app.tandemforactual.ui.feature.sync.UncertainWriteScreen
import app.tandemforactual.ui.feature.sync.WaitingRowSources
import app.tandemforactual.ui.feature.sync.selectedReplacedBudgetWrite
import app.tandemforactual.ui.generated.resources.Res
import app.tandemforactual.ui.generated.resources.menu_change_history
import app.tandemforactual.ui.generated.resources.menu_change_history_hint
import app.tandemforactual.ui.generated.resources.menu_needs_review
import app.tandemforactual.ui.generated.resources.menu_needs_review_hint
import app.tandemforactual.ui.generated.resources.menu_sync_center
import app.tandemforactual.ui.generated.resources.menu_sync_center_hint
import com.composables.icons.lucide.CloudSync
import com.composables.icons.lucide.GitMerge
import com.composables.icons.lucide.History
import com.composables.icons.lucide.Lucide

/** Screens for the sync routes. */
internal val syncScreens: Map<AppRoute, @Composable (ScreenContext) -> Unit> =
    mapOf(
        AppRoute.SYNC_CENTER to
            @Composable { ctx ->
                with(ctx) {
                    SyncCenterScreen(
                        state,
                        mobileSession,
                        navigation,
                        liveTransactions,
                        liveBudgetMonth,
                        liveSchedules,
                        onSyncNow,
                        onOpenSelectedBudget,
                    )
                }
            },
        AppRoute.PENDING_CHANGES to
            @Composable { ctx ->
                with(ctx) {
                    PendingChangesScreen(
                        state,
                        mobileSession,
                        navigation,
                        liveTransactions,
                        liveBudgetMonth,
                        liveSchedules,
                        onSyncNow,
                    )
                }
            },
        AppRoute.CONFLICT_INBOX to
            @Composable { ctx ->
                with(ctx) {
                    ConflictInboxScreen(state, mobileSession, navigation, liveTransactions, merchantIconMatcher)
                }
            },
        AppRoute.CONFLICT_REVIEW to
            @Composable { ctx ->
                with(ctx) {
                    val stranded = selectedReplacedBudgetWrite(state, mobileSession)
                    if (stranded == null) {
                        ConflictReviewScreen(state, mobileSession, navigation, onResolveConflict, liveTransactions, merchantIconMatcher)
                    } else {
                        ReplacedBudgetWrite(stranded)
                    }
                }
            },
        AppRoute.UNCERTAIN_WRITE to
            @Composable { ctx ->
                with(ctx) {
                    val selectedWrite =
                        mobileSession.pendingWrites
                            .firstOrNull { it.operationId == state.selectedConflictOperationId }
                    val stranded = selectedReplacedBudgetWrite(state, mobileSession)
                    if (stranded != null) {
                        ReplacedBudgetWrite(stranded)
                    } else if (selectedWrite?.recordType == BUDGET_MUTATION_RECORD) {
                        BudgetMutationReviewScreen(state, mobileSession, navigation, onDiscardWrite)
                    } else if (selectedWrite?.recordType == SCHEDULE_ACTION_RECORD && selectedWrite.waitsForNewerChoice()) {
                        NewerScheduleChangeScreen(selectedWrite, state, mobileSession, navigation, liveSchedules, onDiscardWrite)
                    } else if (selectedWrite?.recordType == SCHEDULE_ACTION_RECORD && selectedWrite.status in reviewedScheduleStatuses) {
                        ScheduleChangeReviewScreen(selectedWrite, state, mobileSession, navigation, onDiscardWrite)
                    } else if (selectedWrite?.status == REJECTED_STATUS) {
                        RejectedWriteScreen(state, mobileSession, navigation, onRetryUncertainWrite, onDiscardWrite, liveTransactions)
                    } else {
                        UncertainWriteScreen(
                            state,
                            mobileSession,
                            navigation,
                            onCheckUncertainWriteStatus,
                            onRetryUncertainWrite,
                            onDiscardWrite,
                            liveTransactions,
                        )
                    }
                }
            },
        AppRoute.CHANGE_HISTORY to
            @Composable { ctx ->
                with(ctx) {
                    val sources = WaitingRowSources(navigation, liveTransactions, liveBudgetMonth, liveSchedules)
                    ChangeHistoryScreen(state, mobileSession, sources)
                }
            },
    )

private val reviewedScheduleStatuses = setOf(REJECTED_STATUS, UNCERTAIN_STATUS)

@Composable
private fun ScreenContext.ReplacedBudgetWrite(operation: OutboxOperationEntity): Unit =
    ReplacedBudgetWriteScreen(operation, state, mobileSession, navigation, liveTransactions, liveSchedules, onDiscardWrite)

/** This feature's entries in the full-screen menu. */
internal val syncMenu: List<MenuEntry> =
    listOf(
        MenuEntry(30) { ctx ->
            with(ctx) {
                if (conflictCount > 0) {
                    AppMenuItem(
                        Lucide.GitMerge,
                        uiText(Res.string.menu_needs_review),
                        pluralUiText(Res.plurals.menu_needs_review_hint, conflictCount, conflictCount),
                        hintIsAlert = true,
                    ) { open(AppRoute.CONFLICT_INBOX) }
                } else {
                    null
                }
            }
        },
        MenuEntry(40) { ctx ->
            with(ctx) {
                AppMenuItem(
                    Lucide.CloudSync,
                    uiText(Res.string.menu_sync_center),
                    uiText(Res.string.menu_sync_center_hint),
                ) { open(AppRoute.SYNC_CENTER) }
            }
        },
        MenuEntry(
            240,
        ) { ctx ->
            with(ctx) {
                AppMenuItem(Lucide.History, uiText(Res.string.menu_change_history), uiText(Res.string.menu_change_history_hint)) {
                    open(AppRoute.CHANGE_HISTORY)
                }
            }
        },
    )
