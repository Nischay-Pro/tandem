@file:Suppress("ktlint:standard:function-naming")

package app.tandemforactual.ui.feature.accounts

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material.DropdownMenu
import androidx.compose.material.DropdownMenuItem
import androidx.compose.material.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import app.tandemforactual.data.actual.CardPayment
import app.tandemforactual.data.actual.CardPaymentMatches
import app.tandemforactual.ui.core.format.displayTransactionDate
import app.tandemforactual.ui.core.format.maskedAccountMoney
import app.tandemforactual.ui.core.format.numberSeparators
import app.tandemforactual.ui.core.format.platformTodayIsoDate
import app.tandemforactual.ui.core.format.resolve
import app.tandemforactual.ui.core.session.TandemMobileSession
import app.tandemforactual.ui.core.session.budget.cardPaymentMatches
import app.tandemforactual.ui.core.session.budget.payCard
import app.tandemforactual.ui.core.state.AppState
import app.tandemforactual.ui.core.state.formatAmount
import app.tandemforactual.ui.core.state.formatCurrency
import app.tandemforactual.ui.core.state.parseAmountMinorUnits
import app.tandemforactual.ui.core.state.rememberAcrossPanes
import app.tandemforactual.ui.core.ui.AmountTextField
import app.tandemforactual.ui.core.ui.CardReadinessRow
import app.tandemforactual.ui.core.ui.DatePickerDialog
import app.tandemforactual.ui.core.ui.maskedName
import app.tandemforactual.ui.design.buttons.TandemActionButton
import app.tandemforactual.ui.design.buttons.TandemActionButtonTone
import app.tandemforactual.ui.design.buttons.TandemModalHeader
import app.tandemforactual.ui.design.feedback.BodyText
import app.tandemforactual.ui.design.feedback.InlineMessage
import app.tandemforactual.ui.design.feedback.InlineMessageKind
import app.tandemforactual.ui.design.icons.ConceptIcons
import app.tandemforactual.ui.design.rows.ListRow
import app.tandemforactual.ui.design.rows.RowLeading
import app.tandemforactual.ui.design.sheets.SheetCard
import app.tandemforactual.ui.design.sheets.TandemTaskSheet
import app.tandemforactual.ui.design.templates.ChoiceRow
import app.tandemforactual.ui.design.templates.NumberKeypadSlot
import app.tandemforactual.ui.design.templates.ProvideNumberKeypad
import app.tandemforactual.ui.design.templates.currentNumberKeypad
import app.tandemforactual.ui.design.theme.TandemTypography
import app.tandemforactual.ui.design.theme.tandemPalette
import app.tandemforactual.ui.generated.resources.Res
import app.tandemforactual.ui.generated.resources.card_pay_amount
import app.tandemforactual.ui.generated.resources.card_pay_balance
import app.tandemforactual.ui.generated.resources.card_pay_card
import app.tandemforactual.ui.generated.resources.card_pay_choose_account
import app.tandemforactual.ui.generated.resources.card_pay_confirm
import app.tandemforactual.ui.generated.resources.card_pay_date_choose
import app.tandemforactual.ui.generated.resources.card_pay_date_due
import app.tandemforactual.ui.generated.resources.card_pay_date_other
import app.tandemforactual.ui.generated.resources.card_pay_date_today
import app.tandemforactual.ui.generated.resources.card_pay_explainer
import app.tandemforactual.ui.generated.resources.card_pay_from
import app.tandemforactual.ui.generated.resources.card_pay_match
import app.tandemforactual.ui.generated.resources.card_pay_match_skip
import app.tandemforactual.ui.generated.resources.card_pay_match_use
import app.tandemforactual.ui.generated.resources.card_pay_new
import app.tandemforactual.ui.generated.resources.card_pay_no_sources
import app.tandemforactual.ui.generated.resources.card_pay_set_aside
import app.tandemforactual.ui.generated.resources.card_pay_statement
import app.tandemforactual.ui.generated.resources.card_pay_title
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import org.jetbrains.compose.resources.stringResource

/** Which card is being paid, from where, how much, and whether an existing payment is taken over. */
private class CardPaymentDraft {
    var cardId by mutableStateOf("")
    var fundingId by mutableStateOf("")
    var amountText by mutableStateOf("")
    var date by mutableStateOf("")
    var matches by mutableStateOf<CardPaymentMatches?>(null)
    var useMatches by mutableStateOf(true)
    var started = false

    fun start(
        cardId: String,
        sources: List<Pair<String, String>>,
        today: String,
    ) {
        this.cardId = cardId
        fundingId = sources.firstOrNull()?.first.orEmpty()
        amountText = ""
        date = today
        matches = null
        useMatches = true
    }
}

/**
 * Pays a credit card from another on-budget account as a transfer. It suggests the statement, the balance and what's set
 * aside, and takes over a payment that bank sync or an import already added instead of recording it twice.
 */
@Composable
internal fun CardPaymentSheet(
    visible: Boolean,
    cards: List<CardReadinessRow>,
    initialCardId: String,
    state: AppState,
    mobileSession: TandemMobileSession,
    onDismiss: () -> Unit,
) {
    val draft = state.paneMemory.rememberAcrossPanes("card-payment", initialCardId) { CardPaymentDraft() }
    val today = platformTodayIsoDate()
    LaunchedEffect(visible, initialCardId) {
        if (visible && !draft.started) {
            mobileSession.feedback.clearBudgetActionMessage()
            draft.start(initialCardId, paymentSources(mobileSession.accountRecords, initialCardId), today)
        }
        draft.started = visible
    }
    val card = cards.firstOrNull { it.account.id == draft.cardId } ?: return
    val sources = remember(mobileSession.accountRecords, draft.cardId) { paymentSources(mobileSession.accountRecords, draft.cardId) }
    val amount = state.parseAmountMinorUnits(draft.amountText)
    CardPaymentMatchLookup(visible, draft, amount, state, mobileSession)
    val payment = cardPayment(draft.cardId, draft.fundingId, amount, draft.date, draft.matches, draft.useMatches)
    ProvideNumberKeypad(state.budgetDisplaySettings.numberSeparators()) {
        TandemTaskSheet(visible = visible, onDismissRequest = onDismiss, onDismissed = {}) {
            SheetCard(
                header = { TandemModalHeader(stringResource(Res.string.card_pay_title), onClose = onDismiss) },
                actions = {
                    NumberKeypadSlot()
                    CardPaymentConfirmButton(state, mobileSession, card, amount, payment, onDismiss) {
                        cardPayment(
                            draft.cardId,
                            draft.fundingId,
                            state.parseAmountMinorUnits(draft.amountText),
                            draft.date,
                            draft.matches,
                            draft.useMatches,
                        )
                    }
                },
            ) {
                AccountPicker(stringResource(Res.string.card_pay_card), cards.map { it.account.id to it.account.name }, draft.cardId) {
                    draft.start(it, paymentSources(mobileSession.accountRecords, it), today)
                }
                CardPaymentAmounts(state, mobileSession, card, draft)
                if (sources.isEmpty()) {
                    InlineMessage(stringResource(Res.string.card_pay_no_sources), InlineMessageKind.WARNING)
                } else {
                    AccountPicker(stringResource(Res.string.card_pay_from), sources, draft.fundingId) { draft.fundingId = it }
                }
                CardPaymentDate(draft, cardPaymentDates(today, rememberCardDueDate(mobileSession, card)))
                CardPaymentMatchNotice(draft, cards.map { it.account.id to it.account.name } + sources, payment != null)
                BodyText(stringResource(Res.string.card_pay_explainer))
                mobileSession.budgetActionMessage?.let { InlineMessage(it.resolve(), InlineMessageKind.WARNING) }
            }
        }
    }
}

@Composable
private fun CardPaymentMatchLookup(
    visible: Boolean,
    draft: CardPaymentDraft,
    amount: Long?,
    state: AppState,
    mobileSession: TandemMobileSession,
) {
    val password = state.encryptedPassword.takeIf(String::isNotBlank)
    LaunchedEffect(visible, draft.cardId, draft.fundingId, amount, draft.date) {
        draft.matches = null
        val positive = amount?.takeIf { it > 0 }
        if (!visible || positive == null || !draft.hasFundingAndDate()) return@LaunchedEffect
        delay(MATCH_DELAY_MILLIS)
        draft.matches =
            mobileSession.budgetEdits.cardPaymentMatches(
                state.selectedBudgetId,
                draft.cardId,
                draft.fundingId,
                positive,
                draft.date,
                password,
            )
    }
}

private fun CardPaymentDraft.hasFundingAndDate(): Boolean = fundingId.isNotBlank() && date.isNotBlank()

@Composable
private fun CardPaymentConfirmButton(
    state: AppState,
    mobileSession: TandemMobileSession,
    card: CardReadinessRow,
    amount: Long?,
    payment: CardPayment?,
    onDismiss: () -> Unit,
    paymentNow: () -> CardPayment?,
) {
    val keypad = currentNumberKeypad()
    val busy = mobileSession.isPerformingBudgetAction
    val password = state.encryptedPassword.takeIf(String::isNotBlank)
    TandemActionButton(
        stringResource(Res.string.card_pay_confirm, state.maskedAccountMoney(amount ?: 0, currencyOf(mobileSession, card))),
        TandemActionButtonTone.PRIMARY,
        Modifier.fillMaxWidth(),
        enabled = (payment != null || keypad.sumWaiting) && !state.readOnlyMode && !busy,
        loading = busy,
    ) {
        if (!keypad.commit()) return@TandemActionButton
        val chosen = paymentNow() ?: return@TandemActionButton
        mobileSession.sessionScope.launch {
            if (mobileSession.budgetEdits.payCard(state.selectedBudgetId, chosen, password)) onDismiss()
        }
    }
}

private fun currencyOf(
    mobileSession: TandemMobileSession,
    card: CardReadinessRow,
): String? = mobileSession.planning.accountCurrencies[card.account.id]

@Composable
private fun CardPaymentAmounts(
    state: AppState,
    mobileSession: TandemMobileSession,
    card: CardReadinessRow,
    draft: CardPaymentDraft,
) {
    val currency = currencyOf(mobileSession, card)
    val owed = (-(card.account.balanceMinor ?: 0)).coerceAtLeast(0)
    val setAside = card.readiness?.coveredMinor?.takeIf { currency == null }
    val suggestions = cardPaymentSuggestions(rememberStatementOwed(mobileSession, card), owed, setAside)
    val entered = state.parseAmountMinorUnits(draft.amountText)
    val keypad = currentNumberKeypad()
    suggestions.forEach { suggestion ->
        val title =
            when (suggestion.choice) {
                CardPaymentChoice.STATEMENT -> stringResource(Res.string.card_pay_statement)
                CardPaymentChoice.BALANCE -> stringResource(Res.string.card_pay_balance)
                CardPaymentChoice.SET_ASIDE -> stringResource(Res.string.card_pay_set_aside)
            }
        ChoiceRow(
            title,
            state.maskedAccountMoney(suggestion.amountMinor, currency),
            selected = entered == suggestion.amountMinor,
            subtitleIsAmount = true,
        ) {
            keypad.close()
            draft.amountText = state.formatAmount(suggestion.amountMinor)
        }
    }
    AmountTextField(
        state.budgetDisplaySettings,
        "card.pay.amount",
        stringResource(Res.string.card_pay_amount),
        draft.amountText,
        { draft.amountText = it },
        placeholder = state.formatCurrency(0),
    )
}

/** What's left of the card's latest statement, when its terms give a closing day. */
@Composable
private fun rememberStatementOwed(
    mobileSession: TandemMobileSession,
    card: CardReadinessRow,
): Long? {
    val dated = rememberCardAmounts(mobileSession, card.account.id)
    val closeDay = card.terms?.statementCloseDay
    val dueDay = card.terms?.dueDay
    val balance = card.account.balanceMinor
    val today = platformTodayIsoDate()
    return remember(dated, closeDay, dueDay, balance, today) {
        if (closeDay == null || balance == null) {
            null
        } else {
            cardStatements(dated, balance, closeDay, dueDay, today, 1).firstOrNull()?.takeIf { !it.paid }?.stillOwedMinor
        }
    }
}

/** When the card's next payment is due, from its terms and statements, or null when it has no due day. */
@Composable
private fun rememberCardDueDate(
    mobileSession: TandemMobileSession,
    card: CardReadinessRow,
): String? {
    val dated = rememberCardAmounts(mobileSession, card.account.id)
    val terms = card.terms
    val balance = card.account.balanceMinor
    val today = platformTodayIsoDate()
    return remember(dated, terms, balance, today) {
        val closeDay = terms?.statementCloseDay
        val latest = if (closeDay == null || balance == null) null else cardStatements(dated, balance, closeDay, terms.dueDay, today, 1)
        cardPaymentDueDate(terms, latest?.firstOrNull(), closeDay?.let { currentCycle(dated, it, today) }, today)
    }
}

/** Today or the due date at a tap, or any other day from the calendar; matching looks around the chosen day. */
@Composable
private fun CardPaymentDate(
    draft: CardPaymentDraft,
    dates: List<Pair<CardPaymentDateChoice, String>>,
) {
    var picking by remember { mutableStateOf(false) }
    dates.forEach { (choice, date) ->
        val title =
            when (choice) {
                CardPaymentDateChoice.TODAY -> stringResource(Res.string.card_pay_date_today)
                CardPaymentDateChoice.DUE -> stringResource(Res.string.card_pay_date_due)
            }
        ChoiceRow(title, displayTransactionDate(date), selected = draft.date == date) { draft.date = date }
    }
    val other = draft.date.takeIf { chosen -> dates.none { it.second == chosen } }
    ChoiceRow(
        stringResource(Res.string.card_pay_date_other),
        other?.let(::displayTransactionDate) ?: stringResource(Res.string.card_pay_date_choose),
        selected = other != null,
    ) { picking = true }
    DatePickerDialog(
        visible = picking,
        initialDate = draft.date,
        onDismiss = { picking = false },
        onSelect = {
            picking = false
            draft.date = it
        },
    )
}

@Composable
private fun CardPaymentMatchNotice(
    draft: CardPaymentDraft,
    accounts: List<Pair<String, String>>,
    ready: Boolean,
) {
    val match = draft.matches?.shown()?.takeIf { ready } ?: return
    if (draft.useMatches) {
        val name = maskedName(accounts.firstOrNull { it.first == match.accountId }?.second.orEmpty())
        InlineMessage(
            stringResource(Res.string.card_pay_match, name, displayTransactionDate(match.date)),
            InlineMessageKind.INFO,
            actionLabel = stringResource(Res.string.card_pay_match_skip),
            onAction = { draft.useMatches = false },
        )
    } else {
        InlineMessage(
            stringResource(Res.string.card_pay_new),
            InlineMessageKind.INFO,
            actionLabel = stringResource(Res.string.card_pay_match_use),
            onAction = { draft.useMatches = true },
        )
    }
}

@Composable
private fun AccountPicker(
    title: String,
    options: List<Pair<String, String>>,
    selected: String,
    onSelect: (String) -> Unit,
) {
    var expanded by remember { mutableStateOf(false) }
    Box {
        val name = options.firstOrNull { it.first == selected }?.second?.let { maskedName(it) }
        ListRow(
            title,
            trailing = name ?: stringResource(Res.string.card_pay_choose_account),
            leading = RowLeading.Icon(ConceptIcons.account),
            onClick = { expanded = true },
        )
        DropdownMenu(expanded = expanded, onDismissRequest = { expanded = false }) {
            options.forEach { (id, option) ->
                DropdownMenuItem(onClick = {
                    onSelect(id)
                    expanded = false
                }) {
                    Text(maskedName(option), color = tandemPalette.text, fontSize = TandemTypography.compactBody)
                }
            }
        }
    }
}

private const val MATCH_DELAY_MILLIS = 400L
