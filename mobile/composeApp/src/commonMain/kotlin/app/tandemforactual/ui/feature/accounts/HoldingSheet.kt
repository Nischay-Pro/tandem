@file:Suppress("ktlint:standard:function-naming")

package app.tandemforactual.ui.feature.accounts

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.autoSaver
import androidx.compose.runtime.saveable.listSaver
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.input.KeyboardType
import app.tandemforactual.data.planning.Holding
import app.tandemforactual.data.store.BudgetDisplaySettings
import app.tandemforactual.ui.core.CURRENCY_CODE_LENGTH
import app.tandemforactual.ui.core.format.budgetCurrencyCode
import app.tandemforactual.ui.core.format.formatAmount
import app.tandemforactual.ui.core.format.parseAmountMinorUnits
import app.tandemforactual.ui.core.state.AppState
import app.tandemforactual.ui.core.state.ofState
import app.tandemforactual.ui.core.state.rememberAcrossPanes
import app.tandemforactual.ui.core.ui.amountOptions
import app.tandemforactual.ui.core.ui.rememberSubmitOnce
import app.tandemforactual.ui.design.buttons.TandemActionButton
import app.tandemforactual.ui.design.buttons.TandemActionButtonTone
import app.tandemforactual.ui.design.buttons.TandemModalHeader
import app.tandemforactual.ui.design.feedback.InlineMessage
import app.tandemforactual.ui.design.feedback.InlineMessageKind
import app.tandemforactual.ui.design.sheets.ConfirmedDestructiveButton
import app.tandemforactual.ui.design.sheets.DestructiveConfirmation
import app.tandemforactual.ui.design.sheets.SheetCard
import app.tandemforactual.ui.design.sheets.TandemTaskSheet
import app.tandemforactual.ui.design.sheets.rememberDiscardChangesGuard
import app.tandemforactual.ui.design.templates.TextFieldCard
import app.tandemforactual.ui.design.templates.TextFieldOptions
import app.tandemforactual.ui.design.theme.TandemSpacing
import app.tandemforactual.ui.generated.resources.Res
import app.tandemforactual.ui.generated.resources.holding_sheet_change_failed
import app.tandemforactual.ui.generated.resources.holding_sheet_cost
import app.tandemforactual.ui.generated.resources.holding_sheet_cost_problem
import app.tandemforactual.ui.generated.resources.holding_sheet_currency
import app.tandemforactual.ui.generated.resources.holding_sheet_currency_problem
import app.tandemforactual.ui.generated.resources.holding_sheet_name
import app.tandemforactual.ui.generated.resources.holding_sheet_name_problem
import app.tandemforactual.ui.generated.resources.holding_sheet_new
import app.tandemforactual.ui.generated.resources.holding_sheet_price
import app.tandemforactual.ui.generated.resources.holding_sheet_price_problem
import app.tandemforactual.ui.generated.resources.holding_sheet_remove
import app.tandemforactual.ui.generated.resources.holding_sheet_remove_confirm
import app.tandemforactual.ui.generated.resources.holding_sheet_remove_dismiss
import app.tandemforactual.ui.generated.resources.holding_sheet_remove_message
import app.tandemforactual.ui.generated.resources.holding_sheet_remove_title
import app.tandemforactual.ui.generated.resources.holding_sheet_save
import app.tandemforactual.ui.generated.resources.holding_sheet_units
import app.tandemforactual.ui.generated.resources.holding_sheet_units_problem
import kotlin.uuid.Uuid
import org.jetbrains.compose.resources.StringResource
import org.jetbrains.compose.resources.stringResource

private val CURRENCY_CODE = Regex("^[A-Z]{3}$")

/** A holding form field that needs fixing, and what to say about it. */
internal class HoldingProblem(
    val text: StringResource,
) : IllegalArgumentException()

/** What the holding form holds, as typed. */
internal data class HoldingDraft(
    val name: String,
    val units: String,
    val cost: String,
    val price: String,
    val currency: String,
)

private val HoldingDraftSaver =
    listSaver<HoldingDraft, String>(
        save = { listOf(it.name, it.units, it.cost, it.price, it.currency) },
        restore = { HoldingDraft(it[0], it[1], it[2], it[3], it[4]) },
    )

private val THOUSANDS_COMMA_GROUP = Regex("""^[1-9]\d{0,2}(,\d{3})+$""")
private val COMMA_DECIMAL_FORMATS = setOf("dot-comma", "space-comma", "apostrophe-comma")

/** Units as a plain decimal, handling thousands separators and locale decimal commas; null unless above zero. */
internal fun parseUnits(
    text: String,
    settings: BudgetDisplaySettings? = null,
): String? {
    val compact = text.trim().replace(" ", "").replace("\u00A0", "")
    if (compact.isEmpty()) return null
    val hasDot = '.' in compact
    val hasComma = ',' in compact
    val normalized =
        when {
            hasDot && hasComma -> {
                if (compact.lastIndexOf(',') > compact.lastIndexOf('.')) {
                    compact.replace(".", "").replace(',', '.')
                } else {
                    compact.replace(",", "")
                }
            }

            hasComma -> {
                val commaCount = compact.count { it == ',' }
                val commaDecimal = settings?.numberFormat in COMMA_DECIMAL_FORMATS
                when {
                    commaCount > 1 -> if (THOUSANDS_COMMA_GROUP.matches(compact)) compact.replace(",", "") else return null
                    !commaDecimal && THOUSANDS_COMMA_GROUP.matches(compact) -> compact.replace(",", "")
                    else -> compact.replace(',', '.')
                }
            }

            else -> {
                compact
            }
        }
    val value = normalized.toDoubleOrNull() ?: return null
    return normalized.takeIf { value > 0 && value.isFinite() }
}

/** The holding the form describes, keeping [existing]'s id and price date, or the first thing to fix. */
internal fun holdingFrom(
    existing: Holding?,
    accountId: String,
    accountCurrency: String,
    draft: HoldingDraft,
    settings: BudgetDisplaySettings?,
    today: String,
): Result<Holding> {
    val name = draft.name.trim()
    val units = parseUnits(draft.units, settings)
    val cost = parseAmountMinorUnits(draft.cost, settings)
    val price = draft.price.takeIf { it.isNotBlank() }?.let { parseAmountMinorUnits(it, settings) ?: -1L }
    val currency = draft.currency.trim().uppercase()
    val problem = holdingDraftProblem(name, units, cost, price, currency)
    if (problem != null || units == null ||
        cost == null
    ) {
        return Result.failure(HoldingProblem(problem ?: Res.string.holding_sheet_name_problem))
    }
    val priceCurrency = currency.takeIf { it.isNotEmpty() && it != accountCurrency }
    val samePrice = existing != null && existing.priceMinor == price && existing.currency == priceCurrency
    return Result.success(
        Holding(
            id = existing?.id ?: Uuid.random().toString(),
            accountId = accountId,
            name = name,
            units = units,
            costBasisMinor = cost,
            priceMinor = price,
            currency = priceCurrency,
            pricedOn = if (samePrice) existing.pricedOn else price?.let { today },
            priceFetched = samePrice && existing.priceFetched,
        ),
    )
}

private fun holdingDraftProblem(
    name: String,
    units: String?,
    cost: Long?,
    price: Long?,
    currency: String,
): StringResource? =
    when {
        name.isEmpty() -> Res.string.holding_sheet_name_problem
        units == null -> Res.string.holding_sheet_units_problem
        cost == null || cost < 0 -> Res.string.holding_sheet_cost_problem
        price != null && price <= 0 -> Res.string.holding_sheet_price_problem
        currency.isNotEmpty() && !CURRENCY_CODE.matches(currency) -> Res.string.holding_sheet_currency_problem
        else -> null
    }

/** Adds or edits one holding; saving null removes [holding]. */
@Composable
internal fun HoldingSheet(
    visible: Boolean,
    holding: Holding?,
    accountId: String,
    accountCurrency: String,
    state: AppState,
    today: String,
    onDismiss: () -> Unit,
    onSave: suspend (Holding?) -> Boolean,
) {
    val settings = state.budgetDisplaySettings
    val panes = state.paneMemory
    var draft by panes.rememberAcrossPanes("holding-draft", accountId, holding?.id, visible, saver = HoldingDraftSaver.ofState()) {
        mutableStateOf(
            HoldingDraft(
                holding?.name.orEmpty(),
                holding?.units.orEmpty(),
                holding?.costBasisMinor?.let { formatAmount(it, settings) }.orEmpty(),
                holding?.priceMinor?.let { formatAmount(it, settings) }.orEmpty(),
                holding?.currency.orEmpty(),
            ),
        )
    }
    var error by remember(holding?.id, visible) { mutableStateOf<StringResource?>(null) }
    val submit = rememberSubmitOnce()
    val save: (Holding?) -> Unit = { saved ->
        submit.attempt { if (!onSave(saved)) error = Res.string.holding_sheet_change_failed }
    }
    val started = panes.rememberAcrossPanes("holding-started", accountId, holding?.id, visible, saver = autoSaver<String>()) { "$draft" }
    val close = rememberDiscardChangesGuard("$draft" != started, onDismiss)
    TandemTaskSheet(visible = visible, onDismissRequest = close, onDismissed = {}) {
        SheetCard(
            header = { TandemModalHeader(holding?.name ?: stringResource(Res.string.holding_sheet_new), onClose = close) },
            actions = {
                HoldingSheetActions(removable = holding != null, submit.running, onRemove = { save(null) }) {
                    val result = holdingFrom(holding, accountId, accountCurrency, draft, state.budgetDisplaySettings, today)
                    error = (result.exceptionOrNull() as? HoldingProblem)?.text
                    result.getOrNull()?.let(save)
                }
            },
        ) {
            HoldingFields(draft, accountCurrency, state) { draft = it }
            error?.let { InlineMessage(stringResource(it), InlineMessageKind.ERROR) }
        }
    }
}

@Composable
private fun HoldingSheetActions(
    removable: Boolean,
    saving: Boolean,
    onRemove: () -> Unit,
    onSave: () -> Unit,
) {
    Row(horizontalArrangement = Arrangement.spacedBy(TandemSpacing.small)) {
        if (removable) {
            ConfirmedDestructiveButton(
                stringResource(Res.string.holding_sheet_remove),
                DestructiveConfirmation(
                    stringResource(Res.string.holding_sheet_remove_title),
                    stringResource(Res.string.holding_sheet_remove_message),
                    stringResource(Res.string.holding_sheet_remove_confirm),
                    stringResource(Res.string.holding_sheet_remove_dismiss),
                ),
                Modifier.weight(1f),
                enabled = !saving,
                onConfirm = onRemove,
            )
        }
        TandemActionButton(
            stringResource(Res.string.holding_sheet_save),
            TandemActionButtonTone.PRIMARY,
            Modifier.weight(1f),
            loading = saving,
            onClick = onSave,
        )
    }
}

@Composable
private fun HoldingFields(
    draft: HoldingDraft,
    accountCurrency: String,
    state: AppState,
    onChange: (HoldingDraft) -> Unit,
) {
    val decimal = TextFieldOptions(placeholder = "0", keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal))
    TextFieldCard(
        stringResource(Res.string.holding_sheet_name),
        draft.name,
        { onChange(draft.copy(name = it.take(NAME_LIMIT))) },
        TextFieldOptions(keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Characters)),
    )
    TextFieldCard(stringResource(Res.string.holding_sheet_units), draft.units, { onChange(draft.copy(units = it)) }, decimal)
    TextFieldCard(
        stringResource(Res.string.holding_sheet_cost),
        draft.cost,
        { onChange(draft.copy(cost = it)) },
        if (accountCurrency == state.budgetCurrencyCode) state.budgetDisplaySettings.amountOptions() else decimal,
    )
    TextFieldCard(stringResource(Res.string.holding_sheet_price), draft.price, { onChange(draft.copy(price = it)) }, decimal)
    TextFieldCard(
        stringResource(Res.string.holding_sheet_currency),
        draft.currency,
        { onChange(draft.copy(currency = it.take(CURRENCY_CODE_LENGTH).uppercase())) },
        TextFieldOptions(
            placeholder = accountCurrency,
            keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Characters, autoCorrectEnabled = false),
        ),
    )
}

private const val NAME_LIMIT = 40
