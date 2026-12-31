@file:Suppress("ktlint:standard:function-naming")

package app.tandemforactual.ui.feature.sharedbills

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Modifier
import app.tandemforactual.data.planning.SharedBill
import app.tandemforactual.data.planning.SharedBillMember
import app.tandemforactual.data.planning.SharedBills
import app.tandemforactual.data.planning.sharedBills
import app.tandemforactual.ui.core.format.pluralUiText
import app.tandemforactual.ui.core.session.TandemMobileSession
import app.tandemforactual.ui.core.session.budget.createBudgetRule
import app.tandemforactual.ui.core.session.finishing
import app.tandemforactual.ui.core.session.taggingWork
import app.tandemforactual.ui.core.state.AppState
import app.tandemforactual.ui.core.ui.maskedName
import app.tandemforactual.ui.design.buttons.TandemActionButton
import app.tandemforactual.ui.design.buttons.TandemActionButtonTone
import app.tandemforactual.ui.design.feedback.InlineMessage
import app.tandemforactual.ui.design.feedback.InlineMessageKind
import app.tandemforactual.ui.design.rows.SectionCard
import app.tandemforactual.ui.design.theme.TandemSpacing
import app.tandemforactual.ui.generated.resources.Res
import app.tandemforactual.ui.generated.resources.shared_bills_edit_bill
import app.tandemforactual.ui.generated.resources.shared_bills_tagging
import app.tandemforactual.ui.generated.resources.shared_bills_tagging_create
import app.tandemforactual.ui.generated.resources.shared_bills_tagging_created
import app.tandemforactual.ui.generated.resources.shared_bills_tagging_detail
import app.tandemforactual.ui.generated.resources.shared_bills_tagging_needs_text
import app.tandemforactual.ui.generated.resources.shared_bills_tagging_partial
import app.tandemforactual.ui.generated.resources.shared_bills_tagging_pending
import app.tandemforactual.ui.generated.resources.shared_bills_tagging_ready
import com.composables.icons.lucide.Lucide
import com.composables.icons.lucide.Pencil
import com.composables.icons.lucide.Wand
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.serialization.json.JsonObject
import org.jetbrains.compose.resources.getPluralString
import org.jetbrains.compose.resources.getString
import org.jetbrains.compose.resources.pluralStringResource
import org.jetbrains.compose.resources.stringResource

/** Creates the Actual rules that tag each person's payments, once per person and payment text. */
@Composable
internal fun TaggingRulesCard(
    state: AppState,
    session: TandemMobileSession,
    bill: SharedBill,
    report: (Pair<String, InlineMessageKind>) -> Unit,
    onEdit: () -> Unit,
) {
    val scope = rememberCoroutineScope()
    val running by session.runningWork.keys.collectAsState()
    val working = taggingWork(state.selectedBudgetId, bill.id) in running
    val pending = bill.members.filter { it.matchText.isNotBlank() && !it.ruleCreated }
    val noText = bill.members.filter { it.matchText.isBlank() }.map { it.name }
    SectionCard(
        stringResource(Res.string.shared_bills_tagging),
        stringResource(Res.string.shared_bills_tagging_detail, maskedName(bill.tag)),
    ) {
        Column(Modifier.padding(TandemSpacing.large), verticalArrangement = Arrangement.spacedBy(TandemSpacing.medium)) {
            InlineMessage(
                when {
                    noText.isNotEmpty() -> stringResource(Res.string.shared_bills_tagging_needs_text, noText.joinToString(", "))
                    pending.isEmpty() -> stringResource(Res.string.shared_bills_tagging_ready)
                    else -> pluralStringResource(Res.plurals.shared_bills_tagging_pending, pending.size, pending.size)
                },
                InlineMessageKind.INFO,
            )
            if (pending.isNotEmpty()) {
                TandemActionButton(
                    stringResource(Res.string.shared_bills_tagging_create),
                    TandemActionButtonTone.PRIMARY,
                    Modifier.fillMaxWidth(),
                    icon = Lucide.Wand,
                    enabled = !state.readOnlyMode && !working,
                    loading = working,
                ) {
                    val budgetId = state.selectedBudgetId
                    val password = state.encryptedPassword.takeIf { it.isNotBlank() }
                    var made = 0
                    val failure = { pluralUiText(Res.plurals.shared_bills_tagging_partial, pending.size, made, pending.size) }
                    scope.launch {
                        val done =
                            session.finishing(
                                budgetId,
                                failed = { marked: List<SharedBillMember>? -> marked != null && marked.size < pending.size },
                                notice = failure,
                            ) { budget ->
                                val create: suspend (JsonObject) -> Boolean = { rule ->
                                    session.budgetEdits.createBudgetRule(budget, rule, password).also { if (it) made++ }
                                }
                                session.runningWork.once(taggingWork(budget, bill.id)) {
                                    createTaggingRules(session, budget, bill, pending, create)
                                }
                            }
                        if (done != null) report(taggingOutcome(done.size, pending.size))
                    }
                }
            }
            TandemActionButton(
                stringResource(Res.string.shared_bills_edit_bill),
                TandemActionButtonTone.NEUTRAL,
                Modifier.fillMaxWidth(),
                icon = Lucide.Pencil,
                onClick = onEdit,
            )
        }
    }
}

/**
 * Creates the tagging rule of each of [pending], marking each member as soon as their rule is made, so another try makes
 * no second one; returns the members who are marked.
 */
private suspend fun createTaggingRules(
    session: TandemMobileSession,
    budgetId: String,
    bill: SharedBill,
    pending: List<SharedBillMember>,
    create: suspend (JsonObject) -> Boolean,
): List<SharedBillMember> =
    pending.filter { member ->
        create(SharedBills.rule(bill, member)) &&
            markRuleCreated(session, budgetId, bill.id, member)
    }

/** False when the bill couldn't be marked. A payment text changed meanwhile has no rule yet, so it stays unmarked. */
private suspend fun markRuleCreated(
    session: TandemMobileSession,
    budgetId: String,
    billId: String,
    made: SharedBillMember,
): Boolean {
    val store = session.planning.writableStore(budgetId) ?: return false
    val current = store.sharedBills().first().firstOrNull { it.id == billId } ?: return true
    val members =
        current.members.map { member ->
            if (member.tag == made.tag && member.matchText == made.matchText) member.copy(ruleCreated = true) else member
        }
    return session.planning.saveSharedBill(budgetId, current.copy(members = members))
}

private suspend fun taggingOutcome(
    created: Int,
    pending: Int,
): Pair<String, InlineMessageKind> =
    if (created == pending) {
        getString(Res.string.shared_bills_tagging_created) to InlineMessageKind.SUCCESS
    } else {
        getPluralString(
            Res.plurals.shared_bills_tagging_partial,
            pending,
            created,
            pending,
        ) to InlineMessageKind.WARNING
    }
