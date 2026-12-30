@file:Suppress("ktlint:standard:function-naming")

package app.tandemforactual.ui.feature.rules

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.Icon
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.unit.dp
import app.tandemforactual.data.store.PayeeDuplicateGroup
import app.tandemforactual.data.store.PayeeUsage
import app.tandemforactual.data.store.payeeDuplicateGroups
import app.tandemforactual.data.store.payeeTransactionCounts
import app.tandemforactual.ui.core.DELETE_ACTION
import app.tandemforactual.ui.core.MERGE_ACTION
import app.tandemforactual.ui.core.RENAME_ACTION
import app.tandemforactual.ui.core.format.formatInteger
import app.tandemforactual.ui.core.session.TandemMobileSession
import app.tandemforactual.ui.core.session.budget.BudgetEdits
import app.tandemforactual.ui.core.session.budget.manageBudgetPayee
import app.tandemforactual.ui.core.session.budgetActionFeedbackMessage
import app.tandemforactual.ui.core.state.AppState
import app.tandemforactual.ui.core.ui.LocalMaskNames
import app.tandemforactual.ui.core.ui.maskedName
import app.tandemforactual.ui.design.buttons.TandemActionButton
import app.tandemforactual.ui.design.buttons.TandemActionButtonTone
import app.tandemforactual.ui.design.buttons.TandemModalHeader
import app.tandemforactual.ui.design.feedback.BodyText
import app.tandemforactual.ui.design.rows.SectionCard
import app.tandemforactual.ui.design.rows.SectionCardBody
import app.tandemforactual.ui.design.sheets.DestructiveConfirmationDialog
import app.tandemforactual.ui.design.sheets.SheetCard
import app.tandemforactual.ui.design.sheets.TandemTaskSheet
import app.tandemforactual.ui.design.theme.TandemMotion
import app.tandemforactual.ui.design.theme.TandemSpacing
import app.tandemforactual.ui.design.theme.tandemBreathing
import app.tandemforactual.ui.design.theme.tandemPalette
import app.tandemforactual.ui.generated.resources.Res
import app.tandemforactual.ui.generated.resources.payee_cleanup_merge_confirm
import app.tandemforactual.ui.generated.resources.payee_cleanup_merge_dismiss
import app.tandemforactual.ui.generated.resources.payee_cleanup_merge_many_title
import app.tandemforactual.ui.generated.resources.payee_cleanup_merge_message
import app.tandemforactual.ui.generated.resources.payee_cleanup_merge_one_title
import app.tandemforactual.ui.generated.resources.payee_cleanup_remove_unused_confirm
import app.tandemforactual.ui.generated.resources.payee_cleanup_remove_unused_dismiss
import app.tandemforactual.ui.generated.resources.payee_cleanup_remove_unused_message
import app.tandemforactual.ui.generated.resources.payee_cleanup_remove_unused_title
import app.tandemforactual.ui.generated.resources.rules_clean_up_payees
import app.tandemforactual.ui.generated.resources.rules_cleanup_checking
import app.tandemforactual.ui.generated.resources.rules_cleanup_intro
import app.tandemforactual.ui.generated.resources.rules_cleanup_merge_all_safe
import app.tandemforactual.ui.generated.resources.rules_cleanup_no_transactions
import app.tandemforactual.ui.generated.resources.rules_cleanup_none_alike
import app.tandemforactual.ui.generated.resources.rules_cleanup_remove_unused
import app.tandemforactual.ui.generated.resources.rules_cleanup_show_hidden
import app.tandemforactual.ui.generated.resources.rules_cleanup_unused_more
import app.tandemforactual.ui.generated.resources.session_bulk_transaction_count
import com.composables.icons.lucide.CircleCheck
import com.composables.icons.lucide.Lucide
import com.composables.icons.lucide.Merge
import com.composables.icons.lucide.Trash2
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.launch
import org.jetbrains.compose.resources.pluralStringResource
import org.jetbrains.compose.resources.stringResource

/** Payees that look like the same merchant, each group merged into its most used payee with Actual's own merge. */
@Composable
internal fun PayeeCleanupSheet(
    visible: Boolean,
    payees: List<Pair<String, String>>,
    inRules: Set<String>,
    state: AppState,
    mobileSession: TandemMobileSession,
    scope: CoroutineScope,
    onClose: () -> Unit,
) {
    val budgetId = state.selectedBudgetId
    val counts by produceState<Map<String, Long>?>(null, visible, budgetId, payees, mobileSession.databaseGeneration) {
        value = if (visible) mobileSession.repository?.payeeTransactionCounts(budgetId) else null
    }
    var dismissed by remember(budgetId) { mutableStateOf<Set<String>?>(null) }
    LaunchedEffect(visible, budgetId) {
        if (visible) dismissed = decodePayeeGroupKeys(mobileSession.preferencesStore?.read()?.get(notDuplicatesKey(budgetId)))
    }
    val usages =
        remember(payees, counts) {
            counts?.let { used -> payees.map { (id, name) -> PayeeUsage(id, name, (used[id] ?: 0L).toInt()) } }
        }
    val groups =
        remember(usages, dismissed) {
            val hidden = dismissed ?: return@remember null
            usages?.let(::payeeDuplicateGroups)?.filter { payeeGroupKey(it) !in hidden }
        }
    val busy = mobileSession.isPerformingBudgetAction
    val enabled = !state.readOnlyMode && !busy
    var confirmMerge by remember(budgetId) { mutableStateOf<List<PayeeDuplicateGroup>?>(null) }
    val saveHidden: (Set<String>) -> Unit = { kept ->
        dismissed = kept
        scope.launch { mobileSession.preferencesStore?.putValue(notDuplicatesKey(budgetId), encodePayeeGroupKeys(kept)) }
    }
    val title = stringResource(Res.string.rules_clean_up_payees)
    TandemTaskSheet(visible = visible, onDismissRequest = { if (!busy) onClose() }, onDismissed = {}) {
        SheetCard(
            maxWidth = 560.dp,
            header = { TandemModalHeader(title = title, enabled = !busy, onClose = { if (!busy) onClose() }) },
        ) {
            BodyText(stringResource(Res.string.rules_cleanup_intro))
            DuplicateGroups(groups, usages.orEmpty(), enabled, { confirmMerge = it }) { group ->
                saveHidden((dismissed ?: emptySet()) + payeeGroupKey(group))
            }
            dismissed?.takeIf { it.isNotEmpty() }?.let { hidden -> ShowHiddenGroupsButton(hidden.size, enabled) { saveHidden(emptySet()) } }
            counts?.let { used ->
                UnusedPayeesCard(unusedPayees(payees, used, inRules), enabled) { unused ->
                    runPayeeCleanupSteps(unused.map { PayeeCleanupStep.Delete(it.first) }, state, mobileSession, scope)
                }
            }
            PayeeRuleSuggestionsCard(payees, inRules, enabled, state, mobileSession, scope)
            budgetActionFeedbackMessage(mobileSession)
        }
    }
    confirmMerge?.let { chosen ->
        MergeGroupsDialog(chosen, enabled, onDismiss = { confirmMerge = null }) {
            if (confirmMerge != null) {
                confirmMerge = null
                mergePayeeGroups(chosen, state, mobileSession, scope)
            }
        }
    }
}

@Composable
private fun ShowHiddenGroupsButton(
    hiddenCount: Int,
    enabled: Boolean,
    onClick: () -> Unit,
) {
    TandemActionButton(
        pluralStringResource(Res.plurals.rules_cleanup_show_hidden, hiddenCount, hiddenCount),
        TandemActionButtonTone.NEUTRAL,
        enabled = enabled,
        onClick = onClick,
    )
}

@Composable
private fun DuplicateGroups(
    groups: List<PayeeDuplicateGroup>?,
    usages: List<PayeeUsage>,
    enabled: Boolean,
    onMerge: (List<PayeeDuplicateGroup>) -> Unit,
    onNotDuplicates: (PayeeDuplicateGroup) -> Unit,
) {
    if (groups.isNullOrEmpty()) {
        PayeeCleanupStatusBadge(checking = groups == null)
        return
    }
    val safe = groups.filter { it.safe }
    if (safe.size > 1) {
        TandemActionButton(
            pluralStringResource(Res.plurals.rules_cleanup_merge_all_safe, safe.size, safe.size),
            TandemActionButtonTone.PRIMARY,
            icon = Lucide.Merge,
            enabled = enabled,
            onClick = { onMerge(safe) },
        )
    }
    groups.forEach { group ->
        PayeeGroupCard(group, usages, enabled, { onMerge(listOf(it)) }) { onNotDuplicates(group) }
    }
}

/** Asks before merging payee groups. */
@Composable
internal fun MergeGroupsDialog(
    groups: List<PayeeDuplicateGroup>,
    enabled: Boolean,
    onDismiss: () -> Unit,
    onConfirm: () -> Unit,
) {
    val merged = groups.sumOf { it.members.size - 1 }
    DestructiveConfirmationDialog(
        title =
            groups.singleOrNull()?.let { stringResource(Res.string.payee_cleanup_merge_one_title, maskedName(it.name)) }
                ?: pluralStringResource(Res.plurals.payee_cleanup_merge_many_title, groups.size, groups.size),
        message = pluralStringResource(Res.plurals.payee_cleanup_merge_message, merged, merged),
        confirmLabel = stringResource(Res.string.payee_cleanup_merge_confirm),
        dismissLabel = stringResource(Res.string.payee_cleanup_merge_dismiss),
        enabled = enabled,
        content = { if (LocalMaskNames.current) MovedTransactionCount(groups) },
        onDismissRequest = onDismiss,
        onConfirm = onConfirm,
    )
}

@Composable
private fun MovedTransactionCount(groups: List<PayeeDuplicateGroup>) {
    val moved = groups.sumOf { group -> group.members.filter { it.id != group.keepId }.sumOf { it.transactions } }
    BodyText(pluralStringResource(Res.plurals.session_bulk_transaction_count, moved, formatInteger(moved)))
}

@Composable
internal fun PayeeCleanupStatusBadge(checking: Boolean) {
    val palette = tandemPalette
    val tint = if (checking) palette.accent else palette.positive
    val icon = if (checking) Lucide.Merge else Lucide.CircleCheck
    val message = stringResource(if (checking) Res.string.rules_cleanup_checking else Res.string.rules_cleanup_none_alike)
    Column(
        Modifier.fillMaxWidth().padding(vertical = TandemSpacing.large),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(TandemSpacing.medium),
    ) {
        Box(
            Modifier
                .size(64.dp)
                .tandemBreathing(
                    minScale = if (checking) 0.92f else 0.94f,
                    minAlpha = if (checking) 0.65f else 0.78f,
                    durationMillis = if (checking) 1_200 else TandemMotion.CALM_BREATH_MILLIS,
                    label = if (checking) "payee-checking-breath" else "payee-clear-breath",
                    breaths = if (checking) null else TandemMotion.RESTING_BREATHS,
                ).clip(CircleShape)
                .background(tint.copy(alpha = 0.12f)),
            contentAlignment = Alignment.Center,
        ) {
            Icon(icon, contentDescription = null, modifier = Modifier.size(28.dp), tint = tint)
        }
        BodyText(message)
    }
}

/** Payees with no transactions that no rule or schedule mentions. */
internal fun unusedPayees(
    payees: List<Pair<String, String>>,
    counts: Map<String, Long>,
    inRules: Set<String>,
): List<Pair<String, String>> = payees.filter { (id, _) -> (counts[id] ?: 0L) == 0L && id !in inRules }

@Composable
internal fun UnusedPayeesCard(
    unused: List<Pair<String, String>>,
    enabled: Boolean,
    onRemove: (List<Pair<String, String>>) -> Unit,
) {
    if (unused.isEmpty()) return
    var confirming by remember(unused) { mutableStateOf(false) }
    val names = unused.take(MAX_UNUSED_SHOWN).joinToString(", ") { it.second }
    val hiddenCount = unused.size - MAX_UNUSED_SHOWN
    val listed =
        if (hiddenCount > 0) pluralStringResource(Res.plurals.rules_cleanup_unused_more, hiddenCount, names, hiddenCount) else names
    // Payees nothing uses can't be told apart once masked; the button counts them.
    val detail = listed.takeUnless { LocalMaskNames.current }
    SectionCard(stringResource(Res.string.rules_cleanup_no_transactions), detail = detail) {
        SectionCardBody {
            TandemActionButton(
                pluralStringResource(Res.plurals.rules_cleanup_remove_unused, unused.size, unused.size),
                TandemActionButtonTone.DESTRUCTIVE,
                Modifier.fillMaxWidth(),
                icon = Lucide.Trash2,
                enabled = enabled,
            ) { confirming = true }
        }
    }
    if (confirming) {
        DestructiveConfirmationDialog(
            title = pluralStringResource(Res.plurals.payee_cleanup_remove_unused_title, unused.size, unused.size),
            message = stringResource(Res.string.payee_cleanup_remove_unused_message),
            confirmLabel = stringResource(Res.string.payee_cleanup_remove_unused_confirm),
            dismissLabel = stringResource(Res.string.payee_cleanup_remove_unused_dismiss),
            enabled = enabled,
            onDismissRequest = { confirming = false },
        ) {
            if (confirming) {
                confirming = false
                onRemove(unused)
            }
        }
    }
}

private const val MAX_UNUSED_SHOWN = 5
