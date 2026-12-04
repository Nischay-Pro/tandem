@file:Suppress("ktlint:standard:function-naming")

package app.tandemforactual.ui.feature.accounts

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import app.tandemforactual.data.database.BudgetRecordEntity
import app.tandemforactual.data.store.IMPORT_REVIEW_OFF
import app.tandemforactual.data.store.automationReviewKey
import app.tandemforactual.data.store.decodeHeldTransactions
import app.tandemforactual.data.store.importReviewKey
import app.tandemforactual.ui.core.automation.releaseHeldTransactions
import app.tandemforactual.ui.core.navigation.openTransaction
import app.tandemforactual.ui.core.session.TandemMobileSession
import app.tandemforactual.ui.core.session.transactions.deleteTransactionsWithUndo
import app.tandemforactual.ui.core.state.AppNavigation
import app.tandemforactual.ui.core.state.AppState
import app.tandemforactual.ui.core.state.TransactionItem
import app.tandemforactual.ui.core.state.recordBody
import app.tandemforactual.ui.core.state.stringValue
import app.tandemforactual.ui.core.ui.TransactionRow
import app.tandemforactual.ui.design.buttons.TandemActionButton
import app.tandemforactual.ui.design.buttons.TandemActionButtonTone
import app.tandemforactual.ui.design.cards.SurfaceCard
import app.tandemforactual.ui.design.rows.DividerLine
import app.tandemforactual.ui.design.rows.SectionCard
import app.tandemforactual.ui.design.rows.SectionCardBody
import app.tandemforactual.ui.design.templates.ToggleRow
import app.tandemforactual.ui.design.theme.TandemSpacing
import app.tandemforactual.ui.generated.resources.Res
import app.tandemforactual.ui.generated.resources.accounts_import_approve
import app.tandemforactual.ui.generated.resources.accounts_import_approve_all
import app.tandemforactual.ui.generated.resources.accounts_import_reject
import app.tandemforactual.ui.generated.resources.accounts_import_review_first
import app.tandemforactual.ui.generated.resources.accounts_import_review_first_detail
import app.tandemforactual.ui.generated.resources.accounts_import_to_approve
import app.tandemforactual.ui.generated.resources.accounts_import_waiting
import com.composables.icons.lucide.Check
import com.composables.icons.lucide.CircleCheck
import com.composables.icons.lucide.Lucide
import com.composables.icons.lucide.Trash2
import kotlinx.coroutines.launch
import org.jetbrains.compose.resources.pluralStringResource
import org.jetbrains.compose.resources.stringResource

/** The imported transactions already let into the register, or null when the account doesn't hold imports for review. */
internal fun decodeSettledImports(stored: String?): Set<String>? =
    stored?.takeIf { it != IMPORT_REVIEW_OFF }?.let { text -> text.split(',').filter { it.isNotBlank() }.toSet() }

internal fun encodeSettledImports(ids: Set<String>): String = ids.sorted().joinToString(",")

/** Live transactions in [accountId] that came from a bank or file import. */
internal fun importedTransactionIds(
    records: List<BudgetRecordEntity>,
    accountId: String,
): Set<String> =
    records
        .filter { it.accountId == accountId && !it.localDeleted && !it.remoteDeleted }
        .filter { record -> record.recordBody()?.stringValue("importedId")?.isNotBlank() == true }
        .mapTo(HashSet()) { it.recordId }

/** Live transactions in [accountId], whatever added them. */
internal fun accountTransactionIds(
    records: List<BudgetRecordEntity>,
    accountId: String,
): Set<String> =
    records
        .filter { it.accountId == accountId && !it.localDeleted && !it.remoteDeleted }
        .mapTo(HashSet()) { it.recordId }

/** Whether an account holds imports for review, which ones wait (imports and held automation adds), and how to change either. */
internal class ImportReview(
    val enabled: Boolean,
    val waiting: Set<String>,
    val setEnabled: (Boolean) -> Unit,
    val approve: (Set<String>) -> Unit,
)

@Composable
internal fun rememberImportReview(
    state: AppState,
    mobileSession: TandemMobileSession,
    accountId: String?,
): ImportReview {
    val budgetId = state.selectedBudgetId
    val key = accountId?.let { importReviewKey(budgetId, it) }
    var settled by remember(key) { mutableStateOf<Set<String>?>(null) }
    LaunchedEffect(key) { settled = key?.let { decodeSettledImports(mobileSession.preferencesStore?.read()?.get(it)) } }
    val records = mobileSession.transactionRecords
    val imported = remember(records, accountId) { accountId?.let { importedTransactionIds(records, it) }.orEmpty() }
    val inAccount = remember(records, accountId) { accountId?.let { accountTransactionIds(records, it) }.orEmpty() }
    val heldKey = automationReviewKey(budgetId)
    var held by remember(heldKey) { mutableStateOf(emptySet<String>()) }
    LaunchedEffect(heldKey, records) { held = decodeHeldTransactions(mobileSession.preferencesStore?.read()?.get(heldKey)) }
    val scope = rememberCoroutineScope()

    fun save(next: Set<String>?) {
        settled = next
        if (key == null) return
        scope.launch { mobileSession.preferencesStore?.putValue(key, next?.let(::encodeSettledImports) ?: IMPORT_REVIEW_OFF) }
    }

    fun release(ids: Set<String>) {
        held = held - ids
        scope.launch {
            mobileSession.preferencesStore?.let { releaseHeldTransactions(it, budgetId, ids) }
        }
    }
    val current = settled?.takeIf { key != null }
    return ImportReview(
        enabled = current != null,
        waiting = current?.let { imported - it }.orEmpty() + (held intersect inAccount),
        setEnabled = { on -> save(if (on) imported else null) },
        approve = { ids ->
            current?.let { save(it + ids) }
            if (ids.any(held::contains)) release(ids)
        },
    )
}

@Composable
internal fun ImportReviewToggle(
    state: AppState,
    mobileSession: TandemMobileSession,
    accountId: String,
) {
    val review = rememberImportReview(state, mobileSession, accountId)
    SurfaceCard {
        ToggleRow(
            stringResource(Res.string.accounts_import_review_first),
            stringResource(Res.string.accounts_import_review_first_detail),
            checked = review.enabled,
            enabled = !state.readOnlyMode,
        ) { review.setEnabled(it) }
    }
}

/** Imported transactions waiting for a look: each can be opened to edit, approved or rejected, or all approved at once. */
@Composable
internal fun ImportApprovalCard(
    review: ImportReview,
    waiting: List<TransactionItem>,
    state: AppState,
    navigation: AppNavigation,
    mobileSession: TandemMobileSession,
) {
    if (review.waiting.isEmpty()) return
    val scope = rememberCoroutineScope()
    val enabled = !state.readOnlyMode && !mobileSession.isPerformingBudgetAction
    SectionCard(
        stringResource(Res.string.accounts_import_to_approve),
        detail = pluralStringResource(Res.plurals.accounts_import_waiting, review.waiting.size, review.waiting.size),
    ) {
        SectionCardBody {
            TandemActionButton(
                stringResource(Res.string.accounts_import_approve_all),
                TandemActionButtonTone.PRIMARY,
                Modifier.fillMaxWidth(),
                icon = Lucide.CircleCheck,
                enabled = enabled,
            ) {
                review.approve(review.waiting)
            }
        }
        waiting.forEach { item ->
            val id = item.recordId ?: return@forEach
            DividerLine()
            TransactionRow(item, state.privacyModeEnabled) { openTransaction(state, navigation, item, isLive = true) }
            Row(
                Modifier.padding(start = TandemSpacing.large, end = TandemSpacing.large, bottom = TandemSpacing.medium),
                horizontalArrangement = Arrangement.spacedBy(TandemSpacing.small),
            ) {
                TandemActionButton(
                    stringResource(Res.string.accounts_import_approve),
                    TandemActionButtonTone.NEUTRAL,
                    Modifier.weight(1f),
                    icon = Lucide.Check,
                    enabled = enabled,
                ) {
                    review.approve(setOf(id))
                }
                TandemActionButton(
                    stringResource(Res.string.accounts_import_reject),
                    TandemActionButtonTone.DESTRUCTIVE,
                    Modifier.weight(1f),
                    icon = Lucide.Trash2,
                    enabled = enabled,
                ) {
                    scope.launch { mobileSession.transactions.deleteTransactionsWithUndo(state.selectedBudgetId, setOf(id)) }
                }
            }
        }
    }
}
