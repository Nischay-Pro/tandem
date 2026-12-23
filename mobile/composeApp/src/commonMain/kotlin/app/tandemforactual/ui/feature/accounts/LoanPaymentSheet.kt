@file:Suppress("ktlint:standard:function-naming")

package app.tandemforactual.ui.feature.accounts

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material.DropdownMenu
import androidx.compose.material.DropdownMenuItem
import androidx.compose.material.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import app.tandemforactual.data.database.BudgetRecordEntity
import app.tandemforactual.data.planning.PlanningMath
import app.tandemforactual.ui.core.CLOSED_FIELD
import app.tandemforactual.ui.core.OFFBUDGET_FIELD
import app.tandemforactual.ui.core.OFF_BUDGET_FIELD
import app.tandemforactual.ui.core.TRANSFER_ACCT_COLUMN
import app.tandemforactual.ui.core.format.platformTodayIsoDate
import app.tandemforactual.ui.core.format.resolve
import app.tandemforactual.ui.core.session.TandemMobileSession
import app.tandemforactual.ui.core.session.transactions.createTransaction
import app.tandemforactual.ui.core.state.AppState
import app.tandemforactual.ui.core.state.LiveAccountSummary
import app.tandemforactual.ui.core.state.booleanValue
import app.tandemforactual.ui.core.state.formatAmount
import app.tandemforactual.ui.core.state.formatCurrency
import app.tandemforactual.ui.core.state.maskedCurrency
import app.tandemforactual.ui.core.state.parseAmountMinorUnits
import app.tandemforactual.ui.core.state.recordBody
import app.tandemforactual.ui.core.state.recordName
import app.tandemforactual.ui.core.state.rememberAcrossPanes
import app.tandemforactual.ui.core.state.stringValue
import app.tandemforactual.ui.core.state.transactionTakesCategory
import app.tandemforactual.ui.core.ui.AccountActionDropdown
import app.tandemforactual.ui.design.buttons.TandemActionButton
import app.tandemforactual.ui.design.buttons.TandemActionButtonTone
import app.tandemforactual.ui.design.buttons.TandemModalHeader
import app.tandemforactual.ui.design.feedback.BodyText
import app.tandemforactual.ui.design.feedback.InlineMessage
import app.tandemforactual.ui.design.feedback.InlineMessageKind
import app.tandemforactual.ui.design.icons.ConceptIcons
import app.tandemforactual.ui.design.rows.ListRow
import app.tandemforactual.ui.design.rows.ListRowOptions
import app.tandemforactual.ui.design.rows.RowLeading
import app.tandemforactual.ui.design.sheets.SheetActions
import app.tandemforactual.ui.design.sheets.SheetCard
import app.tandemforactual.ui.design.sheets.TandemTaskSheet
import app.tandemforactual.ui.design.templates.MoneyAmountInput
import app.tandemforactual.ui.design.theme.TandemTypography
import app.tandemforactual.ui.design.theme.tandemPalette
import app.tandemforactual.ui.generated.resources.Res
import app.tandemforactual.ui.generated.resources.accounts_close_category
import app.tandemforactual.ui.generated.resources.accounts_loan_choose_account
import app.tandemforactual.ui.generated.resources.accounts_loan_escrow
import app.tandemforactual.ui.generated.resources.accounts_loan_escrow_optional
import app.tandemforactual.ui.generated.resources.accounts_loan_interest
import app.tandemforactual.ui.generated.resources.accounts_loan_paid_from
import app.tandemforactual.ui.generated.resources.accounts_loan_payment_explainer
import app.tandemforactual.ui.generated.resources.accounts_loan_principal
import app.tandemforactual.ui.generated.resources.accounts_loan_record_amount
import app.tandemforactual.ui.generated.resources.accounts_loan_record_title
import app.tandemforactual.ui.generated.resources.accounts_uncategorized
import app.tandemforactual.ui.generated.resources.loan_payment_note_escrow
import app.tandemforactual.ui.generated.resources.loan_payment_note_interest
import app.tandemforactual.ui.generated.resources.loan_payment_note_transfer
import app.tandemforactual.ui.generated.resources.loan_payment_partly_recorded
import com.composables.icons.lucide.Landmark
import com.composables.icons.lucide.Lucide
import com.composables.icons.lucide.Percent
import com.composables.icons.lucide.ShieldCheck
import com.composables.icons.lucide.Wallet
import kotlinx.coroutines.launch
import org.jetbrains.compose.resources.getString
import org.jetbrains.compose.resources.stringResource

/** This month's loan payment: the part that reduces the loan, the interest, and any escrow paid with it. */
internal data class LoanPayment(
    val principalMinor: Long,
    val interestMinor: Long,
    val escrowMinor: Long,
) {
    val totalMinor: Long get() = principalMinor + interestMinor + escrowMinor
}

/** The next payment on a loan owing [owedMinor], split as its schedule's first month, plus [escrowMinor]. */
internal fun loanPayment(
    owedMinor: Long,
    aprBasisPoints: Int,
    paymentMinor: Long,
    escrowMinor: Long,
): LoanPayment? =
    PlanningMath
        .amortisation(owedMinor, aprBasisPoints, paymentMinor)
        ?.firstOrNull()
        ?.let { LoanPayment(it.principalMinor, it.interestMinor, escrowMinor.coerceAtLeast(0)) }

/** The payee that moves money into [accountId], which a transfer to it is written against. */
internal fun transferPayeeFor(
    payees: List<BudgetRecordEntity>,
    accountId: String,
): String? = payees.firstOrNull { !it.localDeleted && it.recordBody()?.stringValue(TRANSFER_ACCT_COLUMN) == accountId }?.recordId

/** Open on-budget accounts a loan payment can come from, as (id, name). */
internal fun paymentSources(
    accounts: List<BudgetRecordEntity>,
    loanId: String,
): List<Pair<String, String>> =
    accounts.mapNotNull { record ->
        val body = record.recordBody() ?: return@mapNotNull null
        val usable = record.recordId != loanId && !record.localDeleted && body.booleanValue(CLOSED_FIELD) != true
        val onBudget = body.booleanValue(OFFBUDGET_FIELD) != true && body.booleanValue(OFF_BUDGET_FIELD) != true
        record.recordName()?.takeIf { usable && onBudget }?.let { record.recordId to it }
    }

/** One write of a loan payment: the transfer into the loan, then the interest and escrow charged there. */
internal enum class LoanPaymentStep {
    TRANSFER,
    INTEREST,
    ESCROW,
}

/** The writes [this] payment needs, in order; charges of nothing are left out. */
internal fun LoanPayment.steps(): List<LoanPaymentStep> =
    listOfNotNull(
        LoanPaymentStep.TRANSFER,
        LoanPaymentStep.INTEREST.takeIf { interestMinor > 0 },
        LoanPaymentStep.ESCROW.takeIf { escrowMinor > 0 },
    )

/** A payment being recorded: what was chosen when it started, and the writes already made. */
internal data class LoanPaymentAttempt(
    val sourceId: String,
    val payment: LoanPayment,
    val done: Set<LoanPaymentStep> = emptySet(),
    val categoryId: String? = null,
) {
    val complete: Boolean get() = done.containsAll(payment.steps())
}

/** Makes the writes [attempt] still needs, stopping at the first that fails, so a retry never repeats one. */
internal suspend fun LoanPaymentAttempt.continueWith(write: suspend (LoanPaymentStep) -> Boolean): LoanPaymentAttempt {
    var written = done
    for (step in payment.steps().filterNot { it in done }) {
        if (!write(step)) break
        written = written + step
    }
    return copy(done = written)
}

/**
 * Loan payments being recorded, by budget and loan. They outlive the sheet and the loan's card, so closing the sheet or the
 * loan reaching zero mid-payment never loses which writes were made, and a retry never repeats one.
 */
internal object PendingLoanPayments {
    private val attempts = mutableStateMapOf<Pair<String, String>, LoanPaymentAttempt>()
    private val running = mutableStateListOf<Pair<String, String>>()

    /** The partly recorded payment on [loanId], when one is waiting to be finished. */
    fun attempt(
        budgetId: String,
        loanId: String,
    ): LoanPaymentAttempt? = attempts[budgetId to loanId]

    fun isRunning(
        budgetId: String,
        loanId: String,
    ): Boolean = (budgetId to loanId) in running

    /** Marks a payment on [loanId] as running and returns the one to continue, or null when one is already running. */
    fun start(
        budgetId: String,
        loanId: String,
        fresh: LoanPaymentAttempt,
    ): LoanPaymentAttempt? {
        val key = budgetId to loanId
        if (key in running) return null
        running += key
        return attempts[key] ?: fresh
    }

    /** Keeps [result] when it is partly recorded, forgets it once complete or when nothing was written. */
    fun finish(
        budgetId: String,
        loanId: String,
        result: LoanPaymentAttempt,
    ) {
        val key = budgetId to loanId
        if (result.complete || result.done.isEmpty()) attempts.remove(key) else attempts[key] = result
        running -= key
    }
}

/**
 * Records a loan payment: the whole amount moves from the chosen account into the loan, then the interest and escrow are
 * charged inside the loan, so its balance falls by the principal only.
 */
@Composable
internal fun LoanPaymentSheet(
    visible: Boolean,
    loan: LiveAccountSummary,
    split: LoanPayment,
    state: AppState,
    mobileSession: TandemMobileSession,
    onDismiss: () -> Unit,
) {
    val budgetId = state.selectedBudgetId
    val sources = remember(mobileSession.accountRecords, loan.id) { paymentSources(mobileSession.accountRecords, loan.id) }
    var sourceId by state.paneMemory.rememberAcrossPanes("loan-payment-source", loan.id, visible) {
        mutableStateOf(sources.firstOrNull()?.first.orEmpty())
    }
    var categoryId by state.paneMemory.rememberAcrossPanes("loan-payment-category", loan.id, visible) { mutableStateOf<String?>(null) }
    var escrowText by state.paneMemory.rememberAcrossPanes("loan-payment-escrow", loan.id, visible) { mutableStateOf("") }
    val started = PendingLoanPayments.attempt(budgetId, loan.id)
    val submitting = PendingLoanPayments.isRunning(budgetId, loan.id)
    val payment = started?.payment ?: split.copy(escrowMinor = state.parseAmountMinorUnits(escrowText)?.coerceAtLeast(0) ?: 0L)
    val transferPayee = transferPayeeFor(mobileSession.payeeRecords, loan.id)
    TandemTaskSheet(visible = visible, onDismissRequest = onDismiss, onDismissed = {}) {
        SheetCard(
            header = { TandemModalHeader(stringResource(Res.string.accounts_loan_record_title), onClose = onDismiss) },
            actions = {
                SheetActions(
                    label = stringResource(Res.string.accounts_loan_record_amount, state.maskedCurrency(payment.totalMinor)),
                    onClick = {
                        val attempt = LoanPaymentAttempt(sourceId, payment, categoryId = categoryId)
                        recordLoanPayment(state, mobileSession, loan.id, attempt, transferPayee.orEmpty(), onDismiss)
                    },
                    enabled = sourceId.isNotBlank() && transferPayee != null && !state.readOnlyMode && !mobileSession.isSavingTransaction,
                    loading = submitting,
                )
            },
        ) {
            if (started == null) {
                SourcePicker(sources, sourceId) { sourceId = it }
                LoanCategoryPicker(mobileSession, sourceId, transferPayee, categoryId) { categoryId = it }
            } else {
                PaymentRow(
                    stringResource(Res.string.accounts_loan_paid_from),
                    sources.firstOrNull { it.first == started.sourceId }?.second.orEmpty(),
                    ConceptIcons.account,
                )
            }
            PaymentRow(stringResource(Res.string.accounts_loan_principal), state.maskedCurrency(payment.principalMinor), Lucide.Landmark)
            PaymentRow(stringResource(Res.string.accounts_loan_interest), state.maskedCurrency(payment.interestMinor), Lucide.Percent)
            if (started == null) {
                MoneyAmountInput(
                    stringResource(Res.string.accounts_loan_escrow_optional),
                    escrowText,
                    state.formatCurrency(0),
                    { escrowText = it },
                )
            } else {
                PaymentRow(stringResource(Res.string.accounts_loan_escrow), state.maskedCurrency(payment.escrowMinor), Lucide.ShieldCheck)
            }
            BodyText(stringResource(Res.string.accounts_loan_payment_explainer, loan.name))
            if (started != null) {
                InlineMessage(stringResource(Res.string.loan_payment_partly_recorded, loan.name), InlineMessageKind.WARNING)
            }
            mobileSession.transactionWriteMessage?.let { BodyText(it.resolve()) }
        }
    }
}

internal suspend fun writeLoanPaymentStep(
    state: AppState,
    mobileSession: TandemMobileSession,
    budgetId: String,
    loanId: String,
    transferPayee: String,
    attempt: LoanPaymentAttempt,
    step: LoanPaymentStep,
    today: String = platformTodayIsoDate(),
): Boolean {
    val password = state.encryptedPassword.takeIf { it.isNotBlank() }
    val settings = state.budgetDisplaySettings
    val transactions = mobileSession.transactions
    val payment = attempt.payment
    return when (step) {
        LoanPaymentStep.TRANSFER -> {
            transactions.createTransaction(
                budgetId,
                attempt.sourceId,
                transferPayee,
                attempt.categoryId,
                state.formatAmount(-payment.totalMinor),
                today,
                getString(Res.string.loan_payment_note_transfer),
                password,
                settings,
                isTransfer = true,
            )
        }

        LoanPaymentStep.INTEREST -> {
            transactions.createTransaction(
                budgetId,
                loanId,
                null,
                null,
                state.formatAmount(-payment.interestMinor),
                today,
                getString(Res.string.loan_payment_note_interest),
                password,
                settings,
            )
        }

        LoanPaymentStep.ESCROW -> {
            transactions.createTransaction(
                budgetId,
                loanId,
                null,
                null,
                state.formatAmount(-payment.escrowMinor),
                today,
                getString(Res.string.loan_payment_note_escrow),
                password,
                settings,
            )
        }
    }
}

private fun recordLoanPayment(
    state: AppState,
    mobileSession: TandemMobileSession,
    loanId: String,
    attempt: LoanPaymentAttempt,
    transferPayee: String,
    onDismiss: () -> Unit,
) {
    val budgetId = state.selectedBudgetId
    val current = PendingLoanPayments.start(budgetId, loanId, attempt) ?: return
    mobileSession.sessionScope.launch {
        var next = current
        try {
            next =
                current.continueWith { step ->
                    writeLoanPaymentStep(state, mobileSession, budgetId, loanId, transferPayee, current, step)
                }
        } finally {
            PendingLoanPayments.finish(budgetId, loanId, next)
        }
        if (next.complete) onDismiss()
    }
}

/** The transfer's category, when the loan is off budget and the payment leaves the budget. */
@Composable
private fun LoanCategoryPicker(
    mobileSession: TandemMobileSession,
    sourceId: String,
    transferPayee: String?,
    selected: String?,
    onSelect: (String?) -> Unit,
) {
    if (!transactionTakesCategory(sourceId, transferPayee, mobileSession.accountRecords, mobileSession.payeeRecords)) return
    val categories = rememberTransferCategories(mobileSession)
    val uncategorized = stringResource(Res.string.accounts_uncategorized)
    AccountActionDropdown(
        title = stringResource(Res.string.accounts_close_category),
        selectedLabel = categories.firstOrNull { it.id == selected }?.label ?: uncategorized,
        options = listOf(uncategorized to null) + categories.map { it.label to it.id },
        onSelect = onSelect,
    )
}

@Composable
private fun PaymentRow(
    title: String,
    amount: String,
    icon: ImageVector,
) {
    ListRow(title, trailing = amount, leading = RowLeading.Icon(icon), options = ListRowOptions(showChevron = false))
}

@Composable
private fun SourcePicker(
    sources: List<Pair<String, String>>,
    selected: String,
    onSelect: (String) -> Unit,
) {
    var expanded by remember { mutableStateOf(false) }
    Box {
        val name = sources.firstOrNull { it.first == selected }?.second ?: stringResource(Res.string.accounts_loan_choose_account)
        ListRow(
            stringResource(Res.string.accounts_loan_paid_from),
            trailing = name,
            leading = RowLeading.Icon(ConceptIcons.account),
            onClick = { expanded = true },
        )
        DropdownMenu(expanded = expanded, onDismissRequest = { expanded = false }) {
            sources.forEach { (id, name) ->
                DropdownMenuItem(onClick = {
                    onSelect(id)
                    expanded = false
                }) {
                    Text(name, color = tandemPalette.text, fontSize = TandemTypography.compactBody)
                }
            }
        }
    }
}
