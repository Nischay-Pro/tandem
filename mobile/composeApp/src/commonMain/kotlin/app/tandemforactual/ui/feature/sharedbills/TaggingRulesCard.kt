@file:Suppress("ktlint:standard:function-naming")

package app.tandemforactual.ui.feature.sharedbills

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import app.tandemforactual.data.planning.SharedBill
import app.tandemforactual.data.planning.SharedBillMember
import app.tandemforactual.data.planning.SharedBills
import app.tandemforactual.data.planning.sharedBills
import app.tandemforactual.ui.core.session.TandemMobileSession
import app.tandemforactual.ui.core.session.budget.createBudgetRule
import app.tandemforactual.ui.core.session.finishing
import app.tandemforactual.ui.core.state.AppState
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
    var working by remember { mutableStateOf(false) }
    val pending = bill.members.filter { it.matchText.isNotBlank() && !it.ruleCreated }
    val noText = bill.members.filter { it.matchText.isBlank() }.map { it.name }
    SectionCard(
        stringResource(Res.string.shared_bills_tagging),
        stringResource(Res.string.shared_bills_tagging_detail, bill.tag),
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
                    working = true
                    scope.launch {
                        val password = state.encryptedPassword.takeIf { it.isNotBlank() }
                        val done =
                            session.finishing(state.selectedBudgetId, failed = { it.size < pending.size }) { budget ->
                                createTaggingRules(session, budget, password, bill, pending)
                            }
                        working = false
                        report(taggingOutcome(done.size, pending.size))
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

/** Creates the tagging rule of each of [pending] and marks the members whose rule was made; returns those members. */
private suspend fun createTaggingRules(
    session: TandemMobileSession,
    budgetId: String,
    password: String?,
    bill: SharedBill,
    pending: List<SharedBillMember>,
): List<SharedBillMember> {
    val done = pending.filter { session.budgetEdits.createBudgetRule(budgetId, SharedBills.rule(bill, it), password) }
    val saved =
        session.planning
            .planningStore(budgetId)
            ?.sharedBills()
            ?.first()
    val current = saved?.firstOrNull { it.id == bill.id } ?: return done
    val tags = done.map { it.tag }.toSet()
    val members = current.members.map { member -> if (member.tag in tags) member.copy(ruleCreated = true) else member }
    session.planning.saveSharedBill(budgetId, current.copy(members = members))
    return done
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
