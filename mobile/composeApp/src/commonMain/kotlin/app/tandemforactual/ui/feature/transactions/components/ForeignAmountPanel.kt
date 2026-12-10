@file:Suppress("ktlint:standard:function-naming")

package app.tandemforactual.ui.feature.transactions.components

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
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
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import app.tandemforactual.data.planning.exchangeRate
import app.tandemforactual.ui.core.format.COMMON_CURRENCIES
import app.tandemforactual.ui.core.format.displayTransactionDate
import app.tandemforactual.ui.core.session.TandemMobileSession
import app.tandemforactual.ui.core.state.AppState
import app.tandemforactual.ui.core.state.formatAmount
import app.tandemforactual.ui.design.buttons.TandemActionButton
import app.tandemforactual.ui.design.buttons.TandemActionButtonTone
import app.tandemforactual.ui.design.buttons.TandemModalHeader
import app.tandemforactual.ui.design.feedback.AnimatedReveal
import app.tandemforactual.ui.design.feedback.InlineMessage
import app.tandemforactual.ui.design.feedback.InlineMessageKind
import app.tandemforactual.ui.design.rows.DividerLine
import app.tandemforactual.ui.design.rows.ListRow
import app.tandemforactual.ui.design.rows.ListRowOptions
import app.tandemforactual.ui.design.rows.RowLeading
import app.tandemforactual.ui.design.rows.SectionCard
import app.tandemforactual.ui.design.rows.SectionCardBody
import app.tandemforactual.ui.design.sheets.SheetCard
import app.tandemforactual.ui.design.sheets.TandemChoiceDialog
import app.tandemforactual.ui.design.templates.TextFieldCard
import app.tandemforactual.ui.design.templates.TextFieldOptions
import app.tandemforactual.ui.design.theme.TandemIconSize
import app.tandemforactual.ui.design.theme.TandemSpacing
import app.tandemforactual.ui.design.theme.TandemTypography
import app.tandemforactual.ui.design.theme.tandemPalette
import app.tandemforactual.ui.generated.resources.Res
import app.tandemforactual.ui.generated.resources.currency_current
import app.tandemforactual.ui.generated.resources.exchange_rate_field
import app.tandemforactual.ui.generated.resources.session_fx_name_frankfurter
import app.tandemforactual.ui.generated.resources.session_fx_name_server
import app.tandemforactual.ui.generated.resources.transactions_fx_account_currency
import app.tandemforactual.ui.generated.resources.transactions_fx_charged
import app.tandemforactual.ui.generated.resources.transactions_fx_choose_currency
import app.tandemforactual.ui.generated.resources.transactions_fx_currency_description
import app.tandemforactual.ui.generated.resources.transactions_fx_failed
import app.tandemforactual.ui.generated.resources.transactions_fx_fetched
import app.tandemforactual.ui.generated.resources.transactions_fx_from_charged
import app.tandemforactual.ui.generated.resources.transactions_fx_kept
import app.tandemforactual.ui.generated.resources.transactions_fx_look_up
import app.tandemforactual.ui.generated.resources.transactions_fx_looking_up
import app.tandemforactual.ui.generated.resources.transactions_fx_off
import app.tandemforactual.ui.generated.resources.transactions_fx_offline
import app.tandemforactual.ui.generated.resources.transactions_fx_prompt_later
import app.tandemforactual.ui.generated.resources.transactions_fx_prompt_title
import app.tandemforactual.ui.generated.resources.transactions_fx_prompt_use
import app.tandemforactual.ui.generated.resources.transactions_fx_recent
import app.tandemforactual.ui.generated.resources.transactions_fx_save_needs_rate
import app.tandemforactual.ui.generated.resources.transactions_fx_saved
import app.tandemforactual.ui.generated.resources.transactions_fx_title
import app.tandemforactual.ui.generated.resources.transactions_fx_type_rate
import com.composables.icons.lucide.ChevronDown
import com.composables.icons.lucide.Coins
import com.composables.icons.lucide.Lucide
import com.composables.icons.lucide.RefreshCw
import org.jetbrains.compose.resources.stringResource

/** The amount's currency and what it's converted with: everything the editor needs to show and change it. */
internal class ForeignAmountForm(
    val entry: ForeignAmountEntry,
    val account: TransactionCurrency,
    val amountEntry: TransactionAmountEntryState,
) {
    val foreign: String? get() = entry.foreignTo(account)

    /** True while the amount is in another currency and there's no rate to convert it with. */
    val needsRate: Boolean get() = foreign != null && exchangeRate(entry.rateText) == null

    /** Runs [save], or asks for the rate first when there's none. */
    fun unlessRateMissing(save: () -> Unit) {
        if (!needsRate) return save()
        entry.saveBlocked = true
        entry.rateRequested = true
    }

    /** The amount keypad, typing into the foreign amount while there is one. */
    fun keypad(
        state: AppState,
        layout: TransactionFormLayout,
        editing: Boolean,
        onDone: () -> Unit,
    ): @Composable (Modifier) -> Unit =
        { modifier ->
            val typingForeign = foreign != null
            val actions =
                if (typingForeign) {
                    amountEntry.keypadActions(entry.amountTarget(state, account), onDone)
                } else {
                    amountEntry.keypadActions(state, editing, onDone)
                }
            TransactionFormKeypad(state, layout, actions, modifier, if (typingForeign) entry.digits else state.amountFractionDigits)
        }
}

/** The editor's foreign amount for the transaction being added or edited under [key], looking its rate up as needed. */
@Composable
internal fun rememberForeignAmountForm(
    state: AppState,
    mobileSession: TandemMobileSession,
    amountEntry: TransactionAmountEntryState,
    key: Any?,
): ForeignAmountForm {
    val form = ForeignAmountForm(rememberForeignAmountEntry(state, key), mobileSession.transactionCurrency(state), amountEntry)
    ForeignRateLookupEffect(state, mobileSession, form.entry, form.account)
    return form
}

/** The currency the amount is typed in, next to the transaction type; tapping it opens the currency list. */
@Composable
internal fun AmountCurrencyChip(
    form: ForeignAmountForm,
    onBeforeOpen: () -> Unit,
) {
    val palette = tandemPalette
    val code = form.foreign ?: form.account.code
    val description = stringResource(Res.string.transactions_fx_currency_description, code)
    Row(
        modifier =
            Modifier
                .clip(CircleShape)
                .background(palette.raised)
                .border(1.dp, palette.outline, CircleShape)
                .clickable(role = Role.Button) {
                    onBeforeOpen()
                    form.entry.pickerOpen = true
                }.semantics { contentDescription = description }
                .padding(horizontal = TandemSpacing.screen, vertical = TandemSpacing.medium),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(TandemSpacing.small),
    ) {
        Icon(Lucide.Coins, contentDescription = null, modifier = Modifier.size(TandemIconSize.medium), tint = palette.text)
        Text(code, color = palette.text, fontSize = TandemTypography.body, fontWeight = FontWeight.SemiBold)
        Icon(Lucide.ChevronDown, contentDescription = null, modifier = Modifier.size(TandemIconSize.medium), tint = palette.muted)
    }
}

/** The account's currency first, then recently used ones, then common currencies. */
@Composable
internal fun AmountCurrencyPicker(
    state: AppState,
    form: ForeignAmountForm,
) {
    val entry = form.entry
    val account = form.account.code
    val recent = state.recentTransactionCurrencies.split(',').filter { it.isNotBlank() && it != account }
    val codes = (listOf(account) + recent + COMMON_CURRENCIES).distinct()
    val current = form.foreign ?: account
    TandemChoiceDialog(visible = entry.pickerOpen, onDismissRequest = { entry.pickerOpen = false }) {
        SheetCard(
            scrollBody = false,
            spacing = TandemSpacing.small,
            header = {
                TandemModalHeader(
                    stringResource(Res.string.transactions_fx_choose_currency),
                    onClose = { entry.pickerOpen = false },
                    leadingIcon = Lucide.Coins,
                )
            },
        ) {
            Column(Modifier.weight(1f, fill = false).heightIn(max = 420.dp).verticalScroll(rememberScrollState())) {
                codes.forEachIndexed { index, code ->
                    if (index > 0) DividerLine()
                    ListRow(
                        code,
                        when (code) {
                            account -> stringResource(Res.string.transactions_fx_account_currency)
                            in recent -> stringResource(Res.string.transactions_fx_recent)
                            else -> null
                        },
                        if (code == current) stringResource(Res.string.currency_current) else null,
                        leading = RowLeading.None,
                        options = ListRowOptions(dense = true, showChevron = false),
                        onClick = {
                            entry.choose(code, state, form.account)
                            form.amountEntry.resetCalculator()
                        },
                    )
                }
            }
        }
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
        val focus: (Boolean) -> Unit = { if (it) form.amountEntry.keypadVisible = false }
        SectionCard(stringResource(Res.string.transactions_fx_title)) {
            SectionCardBody {
                TextFieldCard(
                    stringResource(Res.string.exchange_rate_field, foreign, account.code),
                    entry.rateText,
                    { entry.typeRate(it, state, account) },
                    TextFieldOptions(placeholder = "1.08", keyboardOptions = DECIMAL_KEYBOARD, onFocusedChange = focus),
                )
                TextFieldCard(
                    stringResource(Res.string.transactions_fx_charged, account.code),
                    state.transactionAmount,
                    { entry.typeCharged(it, state, account) },
                    TextFieldOptions(placeholder = state.formatAmount(0), keyboardOptions = DECIMAL_KEYBOARD, onFocusedChange = focus),
                )
                ForeignRateStatus(state, entry)
            }
        }
    }
}

/** Asks for the rate when none could be found, with the rate field focused and ready to type in. */
@Composable
internal fun ForeignRatePrompt(
    state: AppState,
    form: ForeignAmountForm,
) {
    val entry = form.entry
    val account = form.account
    val foreign = form.foreign
    val close = { entry.rateRequested = false }
    TandemChoiceDialog(visible = entry.rateRequested && foreign != null, onDismissRequest = close) {
        val code = foreign ?: return@TandemChoiceDialog
        SheetCard(
            header = {
                TandemModalHeader(stringResource(Res.string.transactions_fx_prompt_title), onClose = close, leadingIcon = Lucide.Coins)
            },
            actions = {
                TandemActionButton(
                    stringResource(Res.string.transactions_fx_prompt_use),
                    TandemActionButtonTone.PRIMARY,
                    Modifier.fillMaxWidth(),
                    enabled = !form.needsRate,
                ) {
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
            TextFieldCard(
                stringResource(Res.string.exchange_rate_field, code, account.code),
                entry.rateText,
                { entry.typeRate(it, state, account) },
                TextFieldOptions(placeholder = "1.08", keyboardOptions = DECIMAL_KEYBOARD, autoFocus = true),
            )
            TextFieldCard(
                stringResource(Res.string.transactions_fx_charged, account.code),
                state.transactionAmount,
                { entry.typeCharged(it, state, account) },
                TextFieldOptions(placeholder = state.formatAmount(0), keyboardOptions = DECIMAL_KEYBOARD),
            )
        }
    }
}

@Composable
private fun rateSourceName(state: AppState): String =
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
    if (canLookUp && (chosen || entry.lookup == RateLookup.FAILED)) {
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
            RateOrigin.FETCHED -> {
                stringResource(Res.string.transactions_fx_fetched, displayTransactionDate(entry.rateDate), source)
            }

            RateOrigin.SAVED -> {
                stringResource(Res.string.transactions_fx_saved, displayTransactionDate(entry.rateDate))
            }

            RateOrigin.CHARGED -> {
                stringResource(Res.string.transactions_fx_from_charged)
            }

            RateOrigin.KEPT -> {
                stringResource(Res.string.transactions_fx_kept)
            }

            RateOrigin.TYPED -> {
                null
            }

            RateOrigin.NONE -> {
                why
                    ?.let {
                        stringResource(
                            Res.string.transactions_fx_type_rate,
                        )
                    }.takeIf { entry.lookup != RateLookup.LOADING }
            }
        }
    return listOfNotNull(why, rate).joinToString(" ")
}

private val DECIMAL_KEYBOARD = KeyboardOptions(keyboardType = KeyboardType.Decimal)
