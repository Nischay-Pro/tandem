@file:Suppress("ktlint:standard:function-naming")

package app.tandemforactual.ui.feature.about
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.size
import androidx.compose.material.Icon
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import app.tandemforactual.ui.core.CONFLICT_STATUS
import app.tandemforactual.ui.core.REJECTED_STATUS
import app.tandemforactual.ui.core.UNCERTAIN_STATUS
import app.tandemforactual.ui.core.format.UiText
import app.tandemforactual.ui.core.format.formatInteger
import app.tandemforactual.ui.core.format.load
import app.tandemforactual.ui.core.format.resolve
import app.tandemforactual.ui.core.format.uiText
import app.tandemforactual.ui.core.security.DeviceAuthenticator
import app.tandemforactual.ui.core.security.LocalBackgroundBudgetKeyStore
import app.tandemforactual.ui.core.security.LocalDeviceAuthenticator
import app.tandemforactual.ui.core.security.LocalEncryptedBudgetVault
import app.tandemforactual.ui.core.security.budgetPasswordSecretId
import app.tandemforactual.ui.core.session.BackgroundBudgetKey
import app.tandemforactual.ui.core.session.DeviceCredentialStore
import app.tandemforactual.ui.core.session.TandemMobileSession
import app.tandemforactual.ui.core.session.UnsentRead
import app.tandemforactual.ui.core.session.earlierCopiesWithChanges
import app.tandemforactual.ui.core.session.eraseLossSummary
import app.tandemforactual.ui.core.session.finishing
import app.tandemforactual.ui.core.session.lockedSealedCount
import app.tandemforactual.ui.core.session.mayLoseChanges
import app.tandemforactual.ui.core.session.planLossFor
import app.tandemforactual.ui.core.session.removeBudgetBlocker
import app.tandemforactual.ui.core.session.removeBudgetFromDevice
import app.tandemforactual.ui.core.session.unsentRead
import app.tandemforactual.ui.core.session.unsyncedPlanningRecords
import app.tandemforactual.ui.core.session.waitingEditCount
import app.tandemforactual.ui.core.state.AppNavigation
import app.tandemforactual.ui.core.state.AppRoute
import app.tandemforactual.ui.core.state.AppState
import app.tandemforactual.ui.core.state.chooseBiometrics
import app.tandemforactual.ui.core.state.decodeCachedBudgetCatalog
import app.tandemforactual.ui.core.state.encodeCachedBudgetCatalog
import app.tandemforactual.ui.core.state.unsentWrites
import app.tandemforactual.ui.core.ui.namesHidden
import app.tandemforactual.ui.design.feedback.AnimatedReveal
import app.tandemforactual.ui.design.feedback.InlineMessage
import app.tandemforactual.ui.design.feedback.InlineMessageKind
import app.tandemforactual.ui.design.icons.ConceptIcons
import app.tandemforactual.ui.design.rows.DividerLine
import app.tandemforactual.ui.design.rows.ListRow
import app.tandemforactual.ui.design.rows.ListRowOptions
import app.tandemforactual.ui.design.rows.RowLeading
import app.tandemforactual.ui.design.rows.SectionCard
import app.tandemforactual.ui.design.sheets.DestructiveConfirmationDialog
import app.tandemforactual.ui.design.templates.AmountHero
import app.tandemforactual.ui.design.templates.AnimatedErrorMessage
import app.tandemforactual.ui.design.templates.InfoBubble
import app.tandemforactual.ui.design.templates.PageColumn
import app.tandemforactual.ui.design.theme.tandemPalette
import app.tandemforactual.ui.generated.resources.Res
import app.tandemforactual.ui.generated.resources.local_data_available_offline
import app.tandemforactual.ui.generated.resources.local_data_budget_months
import app.tandemforactual.ui.generated.resources.local_data_cached_records
import app.tandemforactual.ui.generated.resources.local_data_categories_and_groups
import app.tandemforactual.ui.generated.resources.local_data_choose_budget
import app.tandemforactual.ui.generated.resources.local_data_detail
import app.tandemforactual.ui.generated.resources.local_data_needs_review_detail
import app.tandemforactual.ui.generated.resources.local_data_no_budget
import app.tandemforactual.ui.generated.resources.local_data_not_synced
import app.tandemforactual.ui.generated.resources.local_data_on_device
import app.tandemforactual.ui.generated.resources.local_data_other_attention
import app.tandemforactual.ui.generated.resources.local_data_other_attention_detail
import app.tandemforactual.ui.generated.resources.local_data_pending_note
import app.tandemforactual.ui.generated.resources.local_data_ready
import app.tandemforactual.ui.generated.resources.local_data_remove
import app.tandemforactual.ui.generated.resources.local_data_remove_confirm
import app.tandemforactual.ui.generated.resources.local_data_remove_detail
import app.tandemforactual.ui.generated.resources.local_data_remove_message
import app.tandemforactual.ui.generated.resources.local_data_remove_message_replaced
import app.tandemforactual.ui.generated.resources.local_data_remove_title
import app.tandemforactual.ui.generated.resources.local_data_storage
import app.tandemforactual.ui.generated.resources.local_data_this_budget
import app.tandemforactual.ui.generated.resources.menu_payees
import app.tandemforactual.ui.generated.resources.nav_accounts
import app.tandemforactual.ui.generated.resources.plans_at_risk_earlier_copy
import app.tandemforactual.ui.generated.resources.plans_at_risk_old_copy
import app.tandemforactual.ui.generated.resources.plans_at_risk_sealed
import app.tandemforactual.ui.generated.resources.plans_at_risk_some_changes
import app.tandemforactual.ui.generated.resources.server_back_up_first
import app.tandemforactual.ui.generated.resources.session_change_save_failed
import app.tandemforactual.ui.generated.resources.setup_cancel
import app.tandemforactual.ui.generated.resources.sync_conflict_checking
import app.tandemforactual.ui.generated.resources.sync_history_filter_transactions
import app.tandemforactual.ui.generated.resources.sync_needs_attention
import app.tandemforactual.ui.generated.resources.sync_needs_review
import app.tandemforactual.ui.generated.resources.sync_pending_unreadable
import app.tandemforactual.ui.generated.resources.sync_summary_pending
import app.tandemforactual.ui.generated.resources.sync_uncertain_heading_sending
import com.composables.icons.lucide.CalendarDays
import com.composables.icons.lucide.CloudAlert
import com.composables.icons.lucide.CloudSync
import com.composables.icons.lucide.Lucide
import com.composables.icons.lucide.Trash2
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.launch
import org.jetbrains.compose.resources.StringResource
import org.jetbrains.compose.resources.pluralStringResource
import org.jetbrains.compose.resources.stringResource

@Composable
internal fun LocalDataScreen(
    state: AppState,
    mobileSession: TandemMobileSession,
    navigation: AppNavigation,
) {
    val scope = rememberCoroutineScope()
    var confirmRemove by rememberSaveable { mutableStateOf(false) }
    var removing by remember { mutableStateOf(false) }
    var removeError by remember { mutableStateOf<String?>(null) }
    val hasSelectedBudget = state.selectedBudgetId.isNotBlank()
    PageColumn {
        InlineMessage(
            stringResource(if (hasSelectedBudget) Res.string.local_data_detail else Res.string.local_data_choose_budget),
            InlineMessageKind.INFO,
        )
        AmountHero(
            stringResource(Res.string.local_data_cached_records),
            formatInteger(localRecordCount(mobileSession)),
            if (hasSelectedBudget) stringResource(Res.string.local_data_available_offline) else null,
        )
        LocalDataDeviceSection(state, mobileSession, localSyncStatus(mobileSession, hasSelectedBudget))
        if (hasSelectedBudget) {
            LocalStorageSection {
                if (!removing) {
                    removeError = null
                    confirmRemove = true
                }
            }
            // The server holds nothing to delete for a copy it replaced.
            val onServer = state.selectedBudgetId !in mobileSession.replacedBudgets
            if (mobileSession.isAuthenticated && !state.readOnlyMode && onServer) DeleteFromServerCard(state, mobileSession, navigation)
            removeError?.let { InlineMessage(it, InlineMessageKind.ERROR) }
        }
        AnimatedErrorMessage(mobileSession.syncError?.resolve())
        if (mobileSession.pendingWrites.unsentWrites().isNotEmpty()) InfoBubble(stringResource(Res.string.local_data_pending_note))
    }
    if (confirmRemove) {
        RemoveBudgetFromDeviceDialog(
            state,
            mobileSession,
            navigation,
            scope,
            removing = removing,
            onRemovingChange = { removing = it },
            onDismiss = { confirmRemove = false },
            onError = { removeError = it },
        )
    }
}

private fun localRecordCount(mobileSession: TandemMobileSession): Int =
    mobileSession.cachedTransactionCount +
        mobileSession.accountRecords.size +
        mobileSession.payeeRecords.size +
        mobileSession.categoryRecords.size +
        mobileSession.categoryGroupRecords.size +
        mobileSession.budgetMonthIds.size

private fun localSyncStatus(
    mobileSession: TandemMobileSession,
    hasSelectedBudget: Boolean,
): StringResource =
    when {
        !hasSelectedBudget -> Res.string.local_data_no_budget
        mobileSession.isSyncing -> Res.string.sync_uncertain_heading_sending
        mobileSession.syncError != null -> Res.string.sync_needs_attention
        mobileSession.localSyncState?.lastSyncedAtEpochMs != null -> Res.string.local_data_ready
        else -> Res.string.local_data_not_synced
    }

@Composable
private fun LocalStorageSection(onRemove: () -> Unit) {
    SectionCard(stringResource(Res.string.local_data_storage)) {
        ListRow(
            stringResource(Res.string.local_data_remove),
            stringResource(Res.string.local_data_remove_detail),
            leading = RowLeading.Icon(Lucide.Trash2, tint = tandemPalette.negative),
            options = ListRowOptions(titleColor = tandemPalette.negative),
            onClick = onRemove,
        )
    }
}

/** Each kind of cached record, adding up to the cached records total. */
@Composable
private fun LocalRecordRows(mobileSession: TandemMobileSession) {
    val rows =
        listOf(
            Triple(Res.string.sync_history_filter_transactions, ConceptIcons.transaction, mobileSession.cachedTransactionCount),
            Triple(Res.string.nav_accounts, ConceptIcons.account, mobileSession.accountRecords.size),
            Triple(Res.string.menu_payees, ConceptIcons.payee, mobileSession.payeeRecords.size),
            Triple(
                Res.string.local_data_categories_and_groups,
                ConceptIcons.category,
                mobileSession.categoryRecords.size + mobileSession.categoryGroupRecords.size,
            ),
            Triple(Res.string.local_data_budget_months, Lucide.CalendarDays, mobileSession.budgetMonthIds.size),
        )
    rows.forEachIndexed { index, (label, icon, count) ->
        if (index > 0) DividerLine()
        ListRow(stringResource(label), trailing = formatInteger(count), leading = RowLeading.Icon(icon))
    }
}

/** Counts of what this device holds for the open budget. */
@Composable
private fun LocalDataDeviceSection(
    state: AppState,
    mobileSession: TandemMobileSession,
    syncStatus: StringResource,
) {
    val queuedCount = mobileSession.waitingEditCount(state.selectedBudgetId)
    val conflictCount = mobileSession.pendingWrites.count { it.status == CONFLICT_STATUS }
    val attentionCount = mobileSession.pendingWrites.count { it.status == UNCERTAIN_STATUS || it.status == REJECTED_STATUS }
    SectionCard(stringResource(Res.string.local_data_on_device), stringResource(syncStatus), animateDetail = true) {
        LocalRecordRows(mobileSession)
        DividerLine()
        val read = mobileSession.unsentRead(state.selectedBudgetId)
        val counted = queuedCount > 0 || read == UnsentRead.DONE
        ListRow(
            stringResource(Res.string.sync_summary_pending),
            subtitle = stringResource(Res.string.sync_pending_unreadable).takeIf { !counted && read == UnsentRead.FAILED },
            leading = RowLeading.Icon(Lucide.CloudSync),
            trailing =
                when {
                    counted -> formatInteger(queuedCount)
                    read == UnsentRead.UNDER_WAY -> stringResource(Res.string.sync_conflict_checking)
                    else -> null
                },
        )
        DividerLine()
        ListRow(
            stringResource(Res.string.sync_needs_review),
            stringResource(Res.string.local_data_needs_review_detail),
            formatInteger(conflictCount),
            leading = RowLeading.Icon(Lucide.CloudAlert),
        )
        AnimatedReveal(visible = attentionCount > 0, animateHeight = false) {
            Column {
                DividerLine()
                ListRow(
                    stringResource(Res.string.local_data_other_attention),
                    stringResource(Res.string.local_data_other_attention_detail),
                    formatInteger(attentionCount),
                    leading = RowLeading.Icon(Lucide.CloudSync),
                )
            }
        }
    }
}

/** Confirms removing the open budget's local copy, then removes it and returns to the budget chooser. */
@Composable
private fun RemoveBudgetFromDeviceDialog(
    state: AppState,
    mobileSession: TandemMobileSession,
    navigation: AppNavigation,
    scope: CoroutineScope,
    removing: Boolean,
    onRemovingChange: (Boolean) -> Unit,
    onDismiss: () -> Unit,
    onError: (String) -> Unit,
) {
    val vault = LocalEncryptedBudgetVault.current
    val authenticator = LocalDeviceAuthenticator.current
    val budgetName = state.selectedBudget.ifBlank { stringResource(Res.string.local_data_this_budget) }
    val keyStore = LocalBackgroundBudgetKeyStore.current
    val removalCheck = removeBudgetCheck(state, mobileSession)
    val blocker = removalCheck?.blocker
    DestructiveConfirmationDialog(
        title = stringResource(Res.string.local_data_remove_title, budgetName),
        message =
            stringResource(
                if (state.selectedBudgetId in mobileSession.replacedBudgets) {
                    Res.string.local_data_remove_message_replaced
                } else {
                    Res.string.local_data_remove_message
                },
            ),
        confirmLabel = stringResource(Res.string.local_data_remove_confirm),
        dismissLabel = stringResource(Res.string.setup_cancel),
        enabled = !removing && removalCheck != null && blocker == null,
        content = {
            RemovalWarnings(removalCheck, budgetName) {
                onDismiss()
                navigation.open(AppRoute.EXPORT)
            }
        },
        dismissEnabled = !removing,
        onDismissRequest = { if (!removing) onDismiss() },
        onConfirm = {
            onRemovingChange(true)
            val budgetId = state.selectedBudgetId
            val forget: suspend () -> Unit = { forgetBudgetHere(state, budgetId, authenticator, keyStore) }
            scope.launch {
                var error: UiText? = null
                mobileSession.finishing(budgetId, notice = { error ?: uiText(Res.string.session_change_save_failed) }) { budget ->
                    error = mobileSession.removeBudgetFromDevice(budget, vault)
                    if (error == null) forget()
                    error == null
                }
                onRemovingChange(false)
                onDismiss()
                error?.let {
                    onError(it.load(state.namesHidden))
                    return@launch
                }
                navigation.reset(AppRoute.BUDGET_CHOOSER)
            }
        },
    )
}

@Composable
private fun removeBudgetCheck(
    state: AppState,
    mobileSession: TandemMobileSession,
): RemoveBudgetCheck? =
    produceState<RemoveBudgetCheck?>(null, state.selectedBudgetId) {
        val budgetId = state.selectedBudgetId
        val unsyncedPlanning = mobileSession.unsyncedPlanningRecords().filter { it.budgetId == budgetId }
        value =
            RemoveBudgetCheck(
                mobileSession.removeBudgetBlocker(budgetId),
                eraseLossSummary(unsyncedPlanning, budgetId),
                mobileSession.planLossFor(budgetId).setAside,
                mobileSession.mayLoseChanges(budgetId),
                mobileSession.earlierCopiesWithChanges(setOf(budgetId)).isNotEmpty(),
                mobileSession.lockedSealedCount(setOf(budgetId)),
            )
    }.value

@Composable
private fun RemovalWarnings(
    check: RemoveBudgetCheck?,
    budgetName: String,
    onBackUpFirst: () -> Unit,
) {
    if (check == null) return
    check.blocker?.let { InlineMessage(it.resolve(), InlineMessageKind.WARNING) }
    if (check.lockedEntries > 0) {
        val waiting = pluralStringResource(Res.plurals.plans_at_risk_sealed, check.lockedEntries, check.lockedEntries)
        InlineMessage(waiting, InlineMessageKind.WARNING)
    }
    if (check.blocker == null && check.mayLoseChanges) {
        InlineMessage(stringResource(Res.string.plans_at_risk_some_changes), InlineMessageKind.WARNING)
    }
    if (check.hasOldCopy) {
        InlineMessage(stringResource(Res.string.plans_at_risk_old_copy, budgetName), InlineMessageKind.WARNING)
    }
    if (check.losesEarlierCopy) {
        InlineMessage(stringResource(Res.string.plans_at_risk_earlier_copy, budgetName), InlineMessageKind.WARNING)
    }
    check.planningLoss?.let {
        InlineMessage(
            it.resolve(),
            InlineMessageKind.WARNING,
            actionLabel = stringResource(Res.string.server_back_up_first),
            onAction = onBackUpFirst,
        )
    }
}

private data class RemoveBudgetCheck(
    val blocker: UiText?,
    val planningLoss: UiText?,
    val hasOldCopy: Boolean,
    val mayLoseChanges: Boolean,
    val losesEarlierCopy: Boolean,
    val lockedEntries: Int,
)

/** Drops what this device keeps for [budgetId] outside its copy: saved password, background key, planning inputs and catalog entry. */
internal suspend fun forgetBudgetHere(
    state: AppState,
    budgetId: String,
    authenticator: DeviceAuthenticator?,
    keyStore: DeviceCredentialStore?,
) {
    authenticator?.deleteSecret(budgetPasswordSecretId(budgetId))
    authenticator?.forgetPasswordCheck(budgetPasswordSecretId(budgetId))
    state.chooseBiometrics(budgetId, on = false)
    if (BackgroundBudgetKey.budgetIn(keyStore) == budgetId) runCatching { keyStore?.clear() }
    state.cachedBudgetCatalogJson =
        encodeCachedBudgetCatalog(decodeCachedBudgetCatalog(state.cachedBudgetCatalogJson).filterNot { it.budgetId == budgetId })
    state.planningInputsByBudget = state.planningInputsByBudget - budgetId
    // Another budget may have been opened while this one was being removed.
    if (state.selectedBudgetId != budgetId) return
    state.encryptedPassword = ""
    state.selectedBudget = ""
    state.selectedBudgetId = ""
    state.selectedBudgetEncrypted = false
}
