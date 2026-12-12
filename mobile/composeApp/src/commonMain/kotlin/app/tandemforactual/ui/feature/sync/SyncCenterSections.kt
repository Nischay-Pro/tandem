@file:Suppress("ktlint:standard:function-naming")

package app.tandemforactual.ui.feature.sync

import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import app.tandemforactual.data.actual.LinkedAccount
import app.tandemforactual.data.regions.global.bank.BankProviders
import app.tandemforactual.ui.core.format.bankFailureLabel
import app.tandemforactual.ui.core.format.formatInteger
import app.tandemforactual.ui.core.format.formatMomentAtEpochMilliseconds
import app.tandemforactual.ui.core.format.resolve
import app.tandemforactual.ui.core.format.syncMomentFormatTemplates
import app.tandemforactual.ui.core.session.BudgetSyncOverview
import app.tandemforactual.ui.core.session.TandemMobileSession
import app.tandemforactual.ui.core.session.formatRecoveryKey
import app.tandemforactual.ui.core.session.planning.PlanningStartOverState
import app.tandemforactual.ui.core.session.planning.PlanningSyncBackend
import app.tandemforactual.ui.core.state.AppState
import app.tandemforactual.ui.core.state.PlanningSyncStatus
import app.tandemforactual.ui.core.state.RecoveryKeyRequest
import app.tandemforactual.ui.core.state.folderProblem
import app.tandemforactual.ui.core.ui.PlanningStartOverAction
import app.tandemforactual.ui.core.ui.RecoveryKeyEntryActions
import app.tandemforactual.ui.core.ui.SaveRecoveryKeySheet
import app.tandemforactual.ui.core.ui.accountTypeIcon
import app.tandemforactual.ui.core.ui.bankLinkBadge
import app.tandemforactual.ui.core.ui.planningSyncDetail
import app.tandemforactual.ui.core.ui.rememberPlanningStartOver
import app.tandemforactual.ui.design.rows.DividerLine
import app.tandemforactual.ui.design.rows.ListRow
import app.tandemforactual.ui.design.rows.ListRowOptions
import app.tandemforactual.ui.design.rows.RowBadge
import app.tandemforactual.ui.design.rows.RowLeading
import app.tandemforactual.ui.design.rows.SectionCard
import app.tandemforactual.ui.design.theme.tandemPalette
import app.tandemforactual.ui.generated.resources.Res
import app.tandemforactual.ui.generated.resources.planning_sync_folder_waiting_detail
import app.tandemforactual.ui.generated.resources.planning_sync_webdav_waiting_detail
import app.tandemforactual.ui.generated.resources.sync_center_bank_failed
import app.tandemforactual.ui.generated.resources.sync_center_bank_links
import app.tandemforactual.ui.generated.resources.sync_center_bank_links_failing
import app.tandemforactual.ui.generated.resources.sync_center_bank_links_healthy
import app.tandemforactual.ui.generated.resources.sync_center_budget_locked
import app.tandemforactual.ui.generated.resources.sync_center_budget_not_on_device
import app.tandemforactual.ui.generated.resources.sync_center_budgets
import app.tandemforactual.ui.generated.resources.sync_center_budgets_count
import app.tandemforactual.ui.generated.resources.sync_center_extension
import app.tandemforactual.ui.generated.resources.sync_center_extension_busy
import app.tandemforactual.ui.generated.resources.sync_center_extension_detail
import app.tandemforactual.ui.generated.resources.sync_center_extension_needs_budget_password
import app.tandemforactual.ui.generated.resources.sync_center_extension_needs_key_move
import app.tandemforactual.ui.generated.resources.sync_center_extension_needs_recovery_key
import app.tandemforactual.ui.generated.resources.sync_center_extension_no_access
import app.tandemforactual.ui.generated.resources.sync_center_extension_off
import app.tandemforactual.ui.generated.resources.sync_center_extension_off_detail
import app.tandemforactual.ui.generated.resources.sync_center_extension_sign_in_expired
import app.tandemforactual.ui.generated.resources.sync_center_extension_storage_full
import app.tandemforactual.ui.generated.resources.sync_center_extension_synced
import app.tandemforactual.ui.generated.resources.sync_center_extension_turned_off
import app.tandemforactual.ui.generated.resources.sync_center_extension_turned_off_detail
import app.tandemforactual.ui.generated.resources.sync_center_extension_waiting
import app.tandemforactual.ui.generated.resources.sync_center_extension_waiting_folder
import app.tandemforactual.ui.generated.resources.sync_center_extension_waiting_webdav
import app.tandemforactual.ui.generated.resources.sync_center_fix_problems
import app.tandemforactual.ui.generated.resources.sync_center_folder_access_lost
import app.tandemforactual.ui.generated.resources.sync_center_folder_missing
import app.tandemforactual.ui.generated.resources.sync_center_folder_rejected
import app.tandemforactual.ui.generated.resources.sync_center_manage
import app.tandemforactual.ui.generated.resources.sync_center_not_synced_yet
import app.tandemforactual.ui.generated.resources.sync_center_reset
import app.tandemforactual.ui.generated.resources.sync_center_reset_detail
import app.tandemforactual.ui.generated.resources.sync_center_resolve_conflicts
import app.tandemforactual.ui.generated.resources.sync_center_resolve_detail
import app.tandemforactual.ui.generated.resources.sync_center_retry_detail
import app.tandemforactual.ui.generated.resources.sync_center_start_over
import app.tandemforactual.ui.generated.resources.sync_center_start_over_detail
import app.tandemforactual.ui.generated.resources.sync_changes_waiting
import app.tandemforactual.ui.generated.resources.sync_needs_attention
import app.tandemforactual.ui.generated.resources.sync_open_label
import app.tandemforactual.ui.generated.resources.sync_synced
import app.tandemforactual.ui.generated.resources.sync_synced_at
import app.tandemforactual.ui.generated.resources.sync_to_review_count
import app.tandemforactual.ui.generated.resources.sync_try_again
import app.tandemforactual.ui.generated.resources.sync_trying_again
import app.tandemforactual.ui.generated.resources.sync_waiting_count
import com.composables.icons.lucide.CloudCheck
import com.composables.icons.lucide.CloudOff
import com.composables.icons.lucide.Download
import com.composables.icons.lucide.GitMerge
import com.composables.icons.lucide.KeyRound
import com.composables.icons.lucide.Lock
import com.composables.icons.lucide.Lucide
import com.composables.icons.lucide.Puzzle
import com.composables.icons.lucide.RotateCcw
import org.jetbrains.compose.resources.StringResource
import org.jetbrains.compose.resources.pluralStringResource
import org.jetbrains.compose.resources.stringResource

/** Every budget on this device and where its sync stands, so a quiet second budget doesn't fall behind unnoticed. */
@Composable
internal fun SyncCenterBudgets(
    overview: List<BudgetSyncOverview>,
    mobileSession: TandemMobileSession,
    onOpenOther: () -> Unit,
) {
    val palette = tandemPalette
    val now = mobileSession.nowEpochMillis()
    val momentTemplates = syncMomentFormatTemplates()
    SectionCard(stringResource(Res.string.sync_center_budgets), stringResource(Res.string.sync_center_budgets_count, overview.size)) {
        overview.forEachIndexed { index, budget ->
            if (index > 0) DividerLine()
            val subtitle =
                when {
                    budget.locked -> {
                        stringResource(Res.string.sync_center_budget_locked)
                    }

                    budget.lastSyncedAtEpochMs == null -> {
                        stringResource(Res.string.sync_center_budget_not_on_device)
                    }

                    else -> {
                        listOfNotNull(
                            stringResource(
                                Res.string.sync_synced_at,
                                formatMomentAtEpochMilliseconds(budget.lastSyncedAtEpochMs, now, momentTemplates),
                            ),
                            budget.waiting.takeIf { it > 0 }?.let { stringResource(Res.string.sync_waiting_count, it) },
                            budget.needsReview.takeIf { it > 0 }?.let { stringResource(Res.string.sync_to_review_count, it) },
                        ).joinToString(" · ")
                    }
                }
            ListRow(
                budget.name,
                subtitle,
                if (budget.open) stringResource(Res.string.sync_open_label) else null,
                leading =
                    RowLeading.Icon(
                        when {
                            budget.locked -> Lucide.Lock
                            budget.lastSyncedAtEpochMs == null -> Lucide.CloudOff
                            else -> Lucide.CloudCheck
                        },
                    ),
                options =
                    ListRowOptions(
                        dense = true,
                        showChevron = !budget.open,
                        trailingColor = palette.muted,
                        badge =
                            when {
                                budget.failed || budget.needsReview > 0 -> {
                                    RowBadge(null, palette.warning, stringResource(Res.string.sync_needs_attention))
                                }

                                budget.waiting > 0 -> {
                                    RowBadge(null, palette.syncing, stringResource(Res.string.sync_changes_waiting))
                                }

                                else -> {
                                    null
                                }
                            },
                    ),
                onClick = if (budget.open) null else onOpenOther,
            )
        }
    }
}

/** Each bank link's health: when it last synced and whether its last sync failed. */
@Composable
internal fun SyncCenterBankLinks(
    links: List<LinkedAccount>,
    mobileSession: TandemMobileSession,
    onManage: () -> Unit,
) {
    val failing = links.count { it.failure != null }
    val now = mobileSession.nowEpochMillis()
    val momentTemplates = syncMomentFormatTemplates()
    SectionCard(
        stringResource(Res.string.sync_center_bank_links),
        if (failing > 0) {
            pluralStringResource(Res.plurals.sync_center_bank_links_failing, failing, failing)
        } else {
            stringResource(Res.string.sync_center_bank_links_healthy)
        },
        stringResource(Res.string.sync_center_manage),
        onClick = onManage,
    ) {
        links.forEachIndexed { index, link ->
            if (index > 0) DividerLine()
            ListRow(
                link.name,
                listOfNotNull(
                    BankProviders.forSource(link.source).displayName,
                    link.failure?.let { stringResource(Res.string.sync_center_bank_failed, bankFailureLabel(it).resolve()) }
                        ?: link.lastSyncMillis?.let {
                            stringResource(Res.string.sync_synced_at, formatMomentAtEpochMilliseconds(it, now, momentTemplates))
                        }
                        ?: stringResource(Res.string.sync_center_not_synced_yet),
                ).joinToString(" · "),
                leading = RowLeading.Account(link.name, fallback = accountTypeIcon(link.name)),
                options = ListRowOptions(dense = true, badge = bankLinkBadge(link, now)),
                onClick = onManage,
            )
        }
    }
}

/** Where Tandem's optional extension service stands for this budget's planning details. */
@Composable
internal fun SyncCenterServices(
    state: AppState,
    mobileSession: TandemMobileSession,
    onRecoveryKey: (RecoveryKeyRequest?) -> Unit,
    onSyncPreferences: () -> Unit,
    onReceiptPhotos: () -> Unit,
    onBudgetPassword: () -> Unit,
) {
    val palette = tandemPalette
    val status = mobileSession.planning.syncStatus
    val startOver = rememberPlanningStartOver(mobileSession, state.selectedBudgetId)
    val backend = mobileSession.planning.syncAccess.backend
    val needsKey = status == PlanningSyncStatus.NEEDS_RECOVERY_KEY
    val keyStuck = needsKey || status == PlanningSyncStatus.NEEDS_KEY_MOVE
    val fix =
        when {
            needsKey -> ({ onRecoveryKey(null) })
            status == PlanningSyncStatus.NEEDS_BUDGET_PASSWORD -> onBudgetPassword.takeIf { canDownloadAgain(state, mobileSession) }
            status == PlanningSyncStatus.STORAGE_FULL -> onReceiptPhotos
            else -> onSyncPreferences.takeIf { status.folderProblem }
        }
    SectionCard(stringResource(Res.string.sync_center_extension), stringResource(Res.string.sync_center_extension_detail)) {
        ListRow(
            stringResource(
                when (status) {
                    PlanningSyncStatus.OFF -> planningSyncOffTitle(backend)
                    PlanningSyncStatus.SYNCED -> Res.string.sync_center_extension_synced
                    PlanningSyncStatus.WAITING -> planningSyncWaitingTitle(backend)
                    PlanningSyncStatus.SIGN_IN_EXPIRED -> Res.string.sync_center_extension_sign_in_expired
                    PlanningSyncStatus.NO_ACCESS -> Res.string.sync_center_extension_no_access
                    PlanningSyncStatus.BUSY -> Res.string.sync_center_extension_busy
                    PlanningSyncStatus.STORAGE_FULL -> Res.string.sync_center_extension_storage_full
                    PlanningSyncStatus.NEEDS_RECOVERY_KEY -> Res.string.sync_center_extension_needs_recovery_key
                    PlanningSyncStatus.NEEDS_BUDGET_PASSWORD -> Res.string.sync_center_extension_needs_budget_password
                    PlanningSyncStatus.NEEDS_KEY_MOVE -> Res.string.sync_center_extension_needs_key_move
                    PlanningSyncStatus.FOLDER_REJECTED -> Res.string.sync_center_folder_rejected
                    PlanningSyncStatus.FOLDER_ACCESS_LOST -> Res.string.sync_center_folder_access_lost
                    PlanningSyncStatus.FOLDER_MISSING -> Res.string.sync_center_folder_missing
                },
            ),
            planningSyncRowDetail(status, backend)?.let { stringResource(it) },
            leading =
                RowLeading.Icon(
                    if (keyStuck ||
                        status == PlanningSyncStatus.NEEDS_BUDGET_PASSWORD
                    ) {
                        Lucide.KeyRound
                    } else {
                        Lucide.Puzzle
                    },
                ),
            options =
                ListRowOptions(
                    showChevron = fix != null,
                    badge =
                        when (status) {
                            PlanningSyncStatus.SYNCED -> {
                                RowBadge(null, palette.positive, stringResource(Res.string.sync_synced))
                            }

                            PlanningSyncStatus.OFF -> {
                                null
                            }

                            else -> {
                                RowBadge(
                                    null,
                                    palette.warning,
                                    stringResource(Res.string.sync_needs_attention),
                                )
                            }
                        },
                ),
            onClick = fix,
        )
        if (needsKey && !state.readOnlyMode) {
            DividerLine()
            RecoveryKeyEntryActions(
                null,
                onScan = { onRecoveryKey(RecoveryKeyRequest.SCAN) },
                onEnter = { onRecoveryKey(RecoveryKeyRequest.ENTER) },
            )
        }
        if (startOver.offered && (!state.selectedBudgetEncrypted || keyStuck) && !state.readOnlyMode) {
            DividerLine()
            PlanningStartOverAction(startOver)
        }
    }
    NewRecoveryKeySheet(state, mobileSession, startOver)
}

/** The new recovery key once planning sync started over here, to save before anything else. */
@Composable
private fun NewRecoveryKeySheet(
    state: AppState,
    mobileSession: TandemMobileSession,
    startOver: PlanningStartOverState,
) {
    val keyring = mobileSession.planning.keyring
    val budgetId = state.selectedBudgetId
    val encrypted = state.selectedBudgetEncrypted
    SaveRecoveryKeySheet(
        startOver.showingNewKey,
        remember(budgetId, encrypted, startOver.showingNewKey) { if (encrypted) "" else formatRecoveryKey(keyring.recoveryKey(budgetId)) },
        state.biometricLockEnabled,
        onSaved = {
            keyring.markRecoveryKeySaved(budgetId)
            startOver.showingNewKey = false
        },
        onDismiss = { startOver.showingNewKey = false },
    )
}

/** Whether downloading the budget again can start now: signed in, writable and not mid-sync, as the start-over row asks. */
internal fun canDownloadAgain(
    state: AppState,
    mobileSession: TandemMobileSession,
): Boolean = mobileSession.isAuthenticated && !state.readOnlyMode && !mobileSession.isSyncing

/** A fresh copy from Actual for when sync can't sort itself out; this device's copy is set aside as a backup first. */
@Composable
internal fun SyncCenterStartOver(
    enabled: Boolean,
    onReset: () -> Unit,
) {
    SectionCard(stringResource(Res.string.sync_center_start_over), stringResource(Res.string.sync_center_start_over_detail)) {
        ListRow(
            stringResource(Res.string.sync_center_reset),
            stringResource(Res.string.sync_center_reset_detail),
            leading = RowLeading.Icon(Lucide.Download),
            onClick = onReset.takeIf { enabled },
        )
    }
}

/** Safe fixes in one place: send unconfirmed edits again, and open what needs a decision. */
@Composable
internal fun SyncCenterActions(
    retryableCount: Int,
    conflictCount: Int,
    busy: Boolean,
    onRetry: () -> Unit,
    onResolve: () -> Unit,
) {
    SectionCard(stringResource(Res.string.sync_center_fix_problems)) {
        if (retryableCount > 0) {
            ListRow(
                stringResource(if (busy) Res.string.sync_trying_again else Res.string.sync_try_again),
                stringResource(Res.string.sync_center_retry_detail),
                formatInteger(retryableCount),
                leading = RowLeading.Icon(Lucide.RotateCcw),
                onClick = onRetry.takeIf { !busy },
            )
        }
        if (retryableCount > 0 && conflictCount > 0) DividerLine()
        if (conflictCount > 0) {
            ListRow(
                stringResource(Res.string.sync_center_resolve_conflicts),
                stringResource(Res.string.sync_center_resolve_detail),
                formatInteger(conflictCount),
                leading = RowLeading.Icon(Lucide.GitMerge),
                options = ListRowOptions(trailingColor = tandemPalette.warning),
                onClick = onResolve,
            )
        }
    }
}

private fun planningSyncOffTitle(backend: PlanningSyncBackend): StringResource =
    if (backend == PlanningSyncBackend.OFF) Res.string.sync_center_extension_turned_off else Res.string.sync_center_extension_off

private fun planningSyncWaitingTitle(backend: PlanningSyncBackend): StringResource =
    when (backend) {
        PlanningSyncBackend.WEBDAV -> Res.string.sync_center_extension_waiting_webdav
        PlanningSyncBackend.FOLDER -> Res.string.sync_center_extension_waiting_folder
        else -> Res.string.sync_center_extension_waiting
    }

/** What the planning sync row adds under its status, which depends on the backend this device chose. */
internal fun planningSyncRowDetail(
    status: PlanningSyncStatus,
    backend: PlanningSyncBackend,
): StringResource? =
    when {
        status == PlanningSyncStatus.OFF && backend == PlanningSyncBackend.OFF -> Res.string.sync_center_extension_turned_off_detail
        status == PlanningSyncStatus.OFF -> Res.string.sync_center_extension_off_detail
        status == PlanningSyncStatus.WAITING && backend == PlanningSyncBackend.WEBDAV -> Res.string.planning_sync_webdav_waiting_detail
        status == PlanningSyncStatus.WAITING && backend == PlanningSyncBackend.FOLDER -> Res.string.planning_sync_folder_waiting_detail
        else -> planningSyncDetail(status)
    }
