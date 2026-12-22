package app.tandemforactual.ui.core.session

import app.tandemforactual.data.planning.CustomPaymentFormat
import app.tandemforactual.data.planning.CustomReport
import app.tandemforactual.data.planning.DebtTerms
import app.tandemforactual.data.planning.DepositTerms
import app.tandemforactual.data.planning.Reimbursement
import app.tandemforactual.data.planning.RetirementProfile
import app.tandemforactual.data.planning.SavedSearch
import app.tandemforactual.data.planning.SavingsGoal
import app.tandemforactual.data.planning.SharedBill
import app.tandemforactual.data.planning.TransactionTemplate
import app.tandemforactual.data.planning.UnsyncedPlanningRecord
import app.tandemforactual.ui.core.format.UiText
import app.tandemforactual.ui.core.format.formatInteger
import app.tandemforactual.ui.core.format.pluralUiText
import app.tandemforactual.ui.core.format.uiText
import app.tandemforactual.ui.generated.resources.Res
import app.tandemforactual.ui.generated.resources.session_erase_loss
import app.tandemforactual.ui.generated.resources.session_erase_loss_debt_details
import app.tandemforactual.ui.generated.resources.session_erase_loss_deposits
import app.tandemforactual.ui.generated.resources.session_erase_loss_goals
import app.tandemforactual.ui.generated.resources.session_erase_loss_other
import app.tandemforactual.ui.generated.resources.session_erase_loss_other_budgets
import app.tandemforactual.ui.generated.resources.session_erase_loss_payment_formats
import app.tandemforactual.ui.generated.resources.session_erase_loss_reimbursements
import app.tandemforactual.ui.generated.resources.session_erase_loss_retirement_plans
import app.tandemforactual.ui.generated.resources.session_erase_loss_saved_reports
import app.tandemforactual.ui.generated.resources.session_erase_loss_saved_searches
import app.tandemforactual.ui.generated.resources.session_erase_loss_shared_bills
import app.tandemforactual.ui.generated.resources.session_erase_loss_transaction_templates
import app.tandemforactual.ui.generated.resources.session_list_and
import app.tandemforactual.ui.generated.resources.session_list_comma
import org.jetbrains.compose.resources.PluralStringResource

private val NAMED_KINDS =
    listOf(
        SavingsGoal.TYPE to Res.plurals.session_erase_loss_goals,
        SharedBill.TYPE to Res.plurals.session_erase_loss_shared_bills,
        CustomReport.TYPE to Res.plurals.session_erase_loss_saved_reports,
        SavedSearch.TYPE to Res.plurals.session_erase_loss_saved_searches,
        TransactionTemplate.TYPE to Res.plurals.session_erase_loss_transaction_templates,
        DepositTerms.TYPE to Res.plurals.session_erase_loss_deposits,
        CustomPaymentFormat.TYPE to Res.plurals.session_erase_loss_payment_formats,
        DebtTerms.TYPE to Res.plurals.session_erase_loss_debt_details,
        Reimbursement.TYPE to Res.plurals.session_erase_loss_reimbursements,
        RetirementProfile.TYPE to Res.plurals.session_erase_loss_retirement_plans,
    )

/** What erasing this device loses for good, or null when every planning record is also synced elsewhere. */
internal fun eraseLossSummary(
    records: List<UnsyncedPlanningRecord>,
    openBudgetId: String,
): UiText? {
    if (records.isEmpty()) return null
    val list = planList(records)
    return if (records.any { it.budgetId != openBudgetId }) {
        uiText(Res.string.session_erase_loss_other_budgets, list)
    } else {
        uiText(Res.string.session_erase_loss, list)
    }
}

/** Counts [records], at least one, by kind, such as "2 goals and 1 shared bill". */
internal fun planList(records: List<UnsyncedPlanningRecord>): UiText {
    val counts = records.groupingBy { it.recordType }.eachCount()
    val named = NAMED_KINDS.mapNotNull { (type, nouns) -> counts[type]?.let { phrase(it, nouns) } }
    val other = counts.filterKeys { type -> NAMED_KINDS.none { it.first == type } }.values.sum()
    val parts = named + listOfNotNull(other.takeIf { it > 0 }?.let { phrase(it, Res.plurals.session_erase_loss_other) })
    if (parts.size == 1) return parts.single()
    val head = parts.dropLast(1).reduce { first, next -> uiText(Res.string.session_list_comma, first, next) }
    return uiText(Res.string.session_list_and, head, parts.last())
}

private fun phrase(
    count: Int,
    nouns: PluralStringResource,
): UiText = pluralUiText(nouns, count, formatInteger(count))
