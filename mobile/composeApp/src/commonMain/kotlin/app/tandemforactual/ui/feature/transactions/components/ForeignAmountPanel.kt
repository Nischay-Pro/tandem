@file:Suppress("ktlint:standard:function-naming")

package app.tandemforactual.ui.feature.transactions.components

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.Icon
import androidx.compose.material.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import app.tandemforactual.ui.core.RATE_FRACTION_DIGITS
import app.tandemforactual.ui.core.RATE_INTEGER_DIGITS
import app.tandemforactual.ui.core.format.displayTransactionDate
import app.tandemforactual.ui.core.format.numberSeparators
import app.tandemforactual.ui.core.state.AppState
import app.tandemforactual.ui.core.ui.AmountTextField
import app.tandemforactual.ui.design.buttons.MIN_TOUCH_TARGET
import app.tandemforactual.ui.design.buttons.TandemActionButton
import app.tandemforactual.ui.design.buttons.TandemActionButtonTone
import app.tandemforactual.ui.design.buttons.TandemModalHeader
import app.tandemforactual.ui.design.feedback.AnimatedReveal
import app.tandemforactual.ui.design.feedback.InlineMessage
import app.tandemforactual.ui.design.feedback.InlineMessageKind
import app.tandemforactual.ui.design.inputs.pointerHighlight
import app.tandemforactual.ui.design.rows.SectionCard
import app.tandemforactual.ui.design.rows.SectionCardBody
import app.tandemforactual.ui.design.sheets.SheetCard
import app.tandemforactual.ui.design.sheets.TandemChoiceDialog
import app.tandemforactual.ui.design.templates.FormNumberField
import app.tandemforactual.ui.design.templates.NumberKeypadSlot
import app.tandemforactual.ui.design.templates.ProvideNumberKeypad
import app.tandemforactual.ui.design.templates.decimalSpec
import app.tandemforactual.ui.design.theme.TandemIconSize
import app.tandemforactual.ui.design.theme.TandemSpacing
import app.tandemforactual.ui.design.theme.TandemTypography
import app.tandemforactual.ui.design.theme.tandemPalette
import app.tandemforactual.ui.design.theme.tandemReduceMotion
import app.tandemforactual.ui.generated.resources.Res
import app.tandemforactual.ui.generated.resources.budget_pref_currency
import app.tandemforactual.ui.generated.resources.exchange_rate_field
import app.tandemforactual.ui.generated.resources.session_fx_name_frankfurter
import app.tandemforactual.ui.generated.resources.session_fx_name_server
import app.tandemforactual.ui.generated.resources.transactions_fx_charged
import app.tandemforactual.ui.generated.resources.transactions_fx_currency_description
import app.tandemforactual.ui.generated.resources.transactions_fx_failed
import app.tandemforactual.ui.generated.resources.transactions_fx_kept
import app.tandemforactual.ui.generated.resources.transactions_fx_look_up
import app.tandemforactual.ui.generated.resources.transactions_fx_looking_up
import app.tandemforactual.ui.generated.resources.transactions_fx_no_currency_description
import app.tandemforactual.ui.generated.resources.transactions_fx_off
import app.tandemforactual.ui.generated.resources.transactions_fx_offline
import app.tandemforactual.ui.generated.resources.transactions_fx_prompt_later
import app.tandemforactual.ui.generated.resources.transactions_fx_prompt_title
import app.tandemforactual.ui.generated.resources.transactions_fx_prompt_use
import app.tandemforactual.ui.generated.resources.transactions_fx_save_needs_rate
import app.tandemforactual.ui.generated.resources.transactions_fx_title
import app.tandemforactual.ui.generated.resources.transactions_fx_type_rate
import com.composables.icons.lucide.ChevronDown
import com.composables.icons.lucide.Coins
import com.composables.icons.lucide.Lucide
import com.composables.icons.lucide.RefreshCw
import org.jetbrains.compose.resources.stringResource

/** The currency the amount is typed in, next to the transaction type; tapping it opens the currency list. */
@Composable
internal fun AmountCurrencyChip(
    form: ForeignAmountForm,
    onBeforeOpen: () -> Unit,
) {
    val palette = tandemPalette
    val code = form.shownCurrency
    val description =
        code?.let { stringResource(Res.string.transactions_fx_currency_description, it) }
            ?: stringResource(Res.string.transactions_fx_no_currency_description)
    Row(
        modifier =
            Modifier
                .heightIn(min = MIN_TOUCH_TARGET)
                .clip(CircleShape)
                .background(palette.raised)
                .border(1.dp, palette.outline, CircleShape)
                .pointerHighlight(palette.text, CircleShape, tandemReduceMotion)
                .clickable(role = Role.Button) {
                    onBeforeOpen()
                    form.entry.pickerOpen = true
                }.semantics { contentDescription = description }
                .padding(horizontal = TandemSpacing.screen, vertical = TandemSpacing.medium),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(TandemSpacing.small),
    ) {
        Icon(Lucide.Coins, contentDescription = null, modifier = Modifier.size(TandemIconSize.medium), tint = palette.text)
        Text(
            code ?: stringResource(Res.string.budget_pref_currency),
            color = palette.text,
            fontSize = TandemTypography.body,
            fontWeight = FontWeight.SemiBold,
        )
        Icon(Lucide.ChevronDown, contentDescription = null, modifier = Modifier.size(TandemIconSize.medium), tint = palette.muted)
    }
}

/** The rate and the amount charged, either of which the person can type, and how the rate was found. */
@Composable
internal fun ForeignAmountDetails(
    state: AppState,
    form: ForeignAmountForm,
) {
    val last = remember { mutableStateOf<String?>(null) }
    SideEffect { form.foreign?.let { last.value = it } }
    AnimatedReveal(visible = form.foreign != null) {
        val foreign = form.foreign ?: last.value ?: return@AnimatedReveal
        val entry = form.entry
        val account = form.account
        SectionCard(stringResource(Res.string.transactions_fx_title)) {
            SectionCardBody {
                ForeignRateFields(state, entry, account, foreign, "fx")
                ForeignRateSource(state, form)
                ForeignRateStatus(state, entry)
                ForeignFeeFields(state, form)
            }
        }
    }
}

/** Asks for the rate when none could be found, with the rate field ready to type in. */
@Composable
internal fun ForeignRatePrompt(
    state: AppState,
    form: ForeignAmountForm,
) {
    val entry = form.entry
    val account = form.account
    val foreign = form.foreign
    val close = { entry.rateRequested = false }
    ProvideNumberKeypad(state.budgetDisplaySettings.numberSeparators()) { keypad ->
        TandemChoiceDialog(visible = entry.rateRequested && foreign != null, onDismissRequest = close) {
            val code = foreign ?: return@TandemChoiceDialog
            SheetCard(
                header = {
                    TandemModalHeader(stringResource(Res.string.transactions_fx_prompt_title), onClose = close)
                },
                actions = {
                    NumberKeypadSlot()
                    TandemActionButton(
                        stringResource(Res.string.transactions_fx_prompt_use),
                        TandemActionButtonTone.PRIMARY,
                        Modifier.fillMaxWidth(),
                        enabled = !form.needsRate,
                    ) {
                        if (!keypad.commit()) return@TandemActionButton
                        entry.saveBlocked = false
                        close()
                    }
                    TandemActionButton(
                        stringResource(Res.string.transactions_fx_prompt_later),
                        TandemActionButtonTone.NEUTRAL,
                        Modifier.fillMaxWidth(),
                    ) {
                        close()
                    }
                },
            ) {
                val why = rateLookupReason(entry, rateSourceName(state))
                Text(
                    listOfNotNull(why, stringResource(Res.string.transactions_fx_type_rate)).joinToString(" "),
                    color = tandemPalette.muted,
                    fontSize = TandemTypography.compactBody,
                )
                if (entry.saveBlocked) InlineMessage(stringResource(Res.string.transactions_fx_save_needs_rate), InlineMessageKind.WARNING)
                ForeignRateFields(state, entry, account, code, "fxprompt")
            }
        }
    }
}

/** The rate, and the amount the account was charged, which follow each other. */
@Composable
private fun ForeignRateFields(
    state: AppState,
    entry: ForeignAmountEntry,
    account: TransactionCurrency,
    foreign: String,
    idPrefix: String,
) {
    FormNumberField(
        "$idPrefix.rate",
        stringResource(Res.string.exchange_rate_field, foreign, account.code),
        decimalSpec(RATE_FRACTION_DIGITS, RATE_INTEGER_DIGITS),
        entry.rateText.ifEmpty { null },
        { entry.typeRate(it.orEmpty(), state, account) },
        placeholder = "1.08",
    )
    AmountTextField(
        state.budgetDisplaySettings,
        "$idPrefix.charged",
        stringResource(Res.string.transactions_fx_charged, account.code),
        state.transactionAmount,
        { entry.typeCharged(it, state, account) },
    )
}

@Composable
internal fun rateSourceName(state: AppState): String =
    stringResource(
        if (state.exchangeRateFetching.server.isBlank()) Res.string.session_fx_name_frankfurter else Res.string.session_fx_name_server,
    )

/** Why Tandem has no rate of its own: fetching off, offline, or the lookup failed; null otherwise. */
@Composable
private fun rateLookupReason(
    entry: ForeignAmountEntry,
    source: String,
): String? =
    when (entry.lookup) {
        RateLookup.OFF -> stringResource(Res.string.transactions_fx_off)
        RateLookup.OFFLINE -> stringResource(Res.string.transactions_fx_offline)
        RateLookup.FAILED -> stringResource(Res.string.transactions_fx_failed, source)
        RateLookup.IDLE, RateLookup.LOADING -> null
    }

@Composable
private fun ForeignRateStatus(
    state: AppState,
    entry: ForeignAmountEntry,
) {
    val fetching = state.exchangeRateFetching
    val source = rateSourceName(state)
    val text = rateStatusText(entry, source, state.transactionDate)
    val warning = entry.origin == RateOrigin.NONE && entry.lookup in setOf(RateLookup.OFF, RateLookup.OFFLINE, RateLookup.FAILED)
    if (text.isNotEmpty()) InlineMessage(text, if (warning) InlineMessageKind.WARNING else InlineMessageKind.INFO)
    val chosen = entry.origin == RateOrigin.TYPED || entry.origin == RateOrigin.CHARGED || entry.origin == RateOrigin.KEPT
    val canLookUp = fetching.enabled && entry.lookup != RateLookup.OFFLINE && entry.lookup != RateLookup.LOADING
    val canGoBack = entry.origin != RateOrigin.KEPT && entry.foundOrigin != RateOrigin.NONE
    val wantsLookUp = chosen || entry.lookup == RateLookup.FAILED
    if (canLookUp && !canGoBack && wantsLookUp) {
        TandemActionButton(stringResource(Res.string.transactions_fx_look_up), TandemActionButtonTone.NEUTRAL, icon = Lucide.RefreshCw) {
            entry.lookUpAgain()
        }
    }
}

@Composable
private fun rateStatusText(
    entry: ForeignAmountEntry,
    source: String,
    date: String,
): String {
    val why =
        if (entry.lookup == RateLookup.LOADING) {
            stringResource(Res.string.transactions_fx_looking_up, displayTransactionDate(date))
        } else {
            rateLookupReason(entry, source)
        }
    val rate =
        when (entry.origin) {
            RateOrigin.KEPT -> {
                stringResource(Res.string.transactions_fx_kept)
            }

            RateOrigin.NONE -> {
                why
                    ?.let {
                        stringResource(
                            Res.string.transactions_fx_type_rate,
                        )
                    }.takeIf { entry.lookup != RateLookup.LOADING }
            }

            RateOrigin.FETCHED, RateOrigin.SAVED, RateOrigin.TYPED, RateOrigin.CHARGED -> {
                null
            }
        }
    return listOfNotNull(why, rate).joinToString(" ")
}
