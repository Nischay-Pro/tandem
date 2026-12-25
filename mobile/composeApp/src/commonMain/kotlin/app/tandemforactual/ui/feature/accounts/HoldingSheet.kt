@file:Suppress("ktlint:standard:function-naming")

package app.tandemforactual.ui.feature.accounts

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.Saver
import androidx.compose.runtime.saveable.autoSaver
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.input.KeyboardCapitalization
import app.tandemforactual.data.planning.Holding
import app.tandemforactual.data.store.BudgetDisplaySettings
import app.tandemforactual.ui.core.CURRENCY_CODE_LENGTH
import app.tandemforactual.ui.core.UNITS_FRACTION_DIGITS
import app.tandemforactual.ui.core.format.canonicalNumber
import app.tandemforactual.ui.core.format.hundredthsText
import app.tandemforactual.ui.core.format.numberSeparators
import app.tandemforactual.ui.core.format.toHundredths
import app.tandemforactual.ui.core.state.AppState
import app.tandemforactual.ui.core.state.forBudget
import app.tandemforactual.ui.core.state.ofState
import app.tandemforactual.ui.core.state.readSaved
import app.tandemforactual.ui.core.state.rememberAcrossPanes
import app.tandemforactual.ui.core.ui.ChangedElsewhereNotice
import app.tandemforactual.ui.core.ui.DropWhenSourceChanged
import app.tandemforactual.ui.core.ui.SheetRestore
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
import app.tandemforactual.ui.design.templates.FieldProblem
import app.tandemforactual.ui.design.templates.FormNumberField
import app.tandemforactual.ui.design.templates.NumberKeypadSlot
import app.tandemforactual.ui.design.templates.ProblemField
import app.tandemforactual.ui.design.templates.ProvideNumberKeypad
import app.tandemforactual.ui.design.templates.TextFieldCard
import app.tandemforactual.ui.design.templates.TextFieldOptions
import app.tandemforactual.ui.design.templates.budgetMoneySpec
import app.tandemforactual.ui.design.templates.decimalSpec
import app.tandemforactual.ui.design.templates.rememberFieldProblem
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

internal val HoldingDraftSaver =
    Saver<HoldingDraft, Any>(
        save = { listOf(it.name, it.units, it.cost, it.price, it.currency) },
        restore = { saved -> readSaved(saved) { HoldingDraft(string(), string(), string(), string(), string()) } },
    )

private fun holdingDraft(holding: Holding?) =
    HoldingDraft(
        holding?.name.orEmpty(),
        holding?.units.orEmpty(),
        holding?.costBasisMinor?.hundredthsText().orEmpty(),
        holding?.priceMinor?.hundredthsText().orEmpty(),
        holding?.currency.orEmpty(),
    )

/** Units as typed, a plain decimal; null unless above zero. */
internal fun plainUnits(text: String): String? = text.canonicalNumber()?.takeIf { it != "0" && !it.startsWith("-") }

/** The holding the form describes, keeping [existing]'s id and price date, or the first thing to fix. */
internal fun holdingFrom(
    existing: Holding?,
    accountId: String,
    accountCurrency: String,
    draft: HoldingDraft,
    today: String,
): Result<Holding> {
    val name = draft.name.trim()
    val units = plainUnits(draft.units)
    val cost = draft.cost.toHundredths()
    val price = draft.price.takeIf { it.isNotBlank() }?.let { it.toHundredths() ?: -1L }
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
    restore: SheetRestore = SheetRestore.None,
    onDismiss: () -> Unit,
    onSave: suspend (Holding?) -> Boolean,
) {
    val settings = state.budgetDisplaySettings
    val panes = state.paneMemory
    val fresh = holdingDraft(holding)
    val draftSaver = HoldingDraftSaver.ofState().forBudget(restore.budgetId)
    var draft by panes.rememberAcrossPanes("holding-draft", accountId, restore.count, saver = draftSaver) { mutableStateOf(fresh) }
    var error by remember(holding?.id, visible) { mutableStateOf<StringResource?>(null) }
    val problem = rememberFieldProblem(visible)
    val submit = rememberSubmitOnce()
    val save: (Holding?) -> Unit = { saved ->
        submit.attempt { if (!onSave(saved)) error = Res.string.holding_sheet_change_failed }
    }
    val started = panes.rememberAcrossPanes("holding-started", accountId, restore.count, saver = autoSaver<String>()) { "$draft" }
    DropWhenSourceChanged(visible, restore, started, "$fresh")
    val close = rememberDiscardChangesGuard("$draft" != started, onDismiss)
    ProvideNumberKeypad(settings.numberSeparators()) { keypad ->
        TandemTaskSheet(visible = visible, onDismissRequest = close, onDismissed = {}) {
            SheetCard(
                header = { TandemModalHeader(holding?.name ?: stringResource(Res.string.holding_sheet_new), onClose = close) },
                actions = {
                    NumberKeypadSlot()
                    HoldingSheetActions(holding != null, submit.running, restore.recordsRead, onRemove = { save(null) }) {
                        if (!keypad.commit()) return@HoldingSheetActions
                        val result = holdingFrom(holding, accountId, accountCurrency, draft, today)
                        error = null
                        val refused = (result.exceptionOrNull() as? HoldingProblem)?.text
                        problem.settle(refused, refused?.let(::holdingProblemField))
                        result.getOrNull()?.let(save)
                    }
                },
            ) {
                ChangedElsewhereNotice(restore)
                HoldingFields(draft, accountCurrency, settings, problem) { draft = it }
                error?.let { InlineMessage(stringResource(it), InlineMessageKind.ERROR) }
            }
        }
    }
}

@Composable
private fun HoldingSheetActions(
    removable: Boolean,
    saving: Boolean,
    loaded: Boolean,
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
            enabled = loaded,
            loading = saving,
            onClick = onSave,
        )
    }
}

@Composable
private fun HoldingFields(
    draft: HoldingDraft,
    accountCurrency: String,
    settings: BudgetDisplaySettings?,
    problem: FieldProblem,
    onChange: (HoldingDraft) -> Unit,
) {
    ProblemField(problem, HOLDING_NAME) { edited ->
        TextFieldCard(
            stringResource(Res.string.holding_sheet_name),
            draft.name,
            {
                edited()
                onChange(draft.copy(name = it.take(NAME_LIMIT)))
            },
            TextFieldOptions(keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Characters)),
        )
    }
    FormNumberField(
        "holding.units",
        stringResource(Res.string.holding_sheet_units),
        decimalSpec(UNITS_FRACTION_DIGITS),
        draft.units.ifEmpty { null },
        { onChange(draft.copy(units = it.orEmpty())) },
        problem = problem,
    )
    FormNumberField(
        "holding.cost",
        stringResource(Res.string.holding_sheet_cost),
        budgetMoneySpec(settings),
        draft.cost.ifEmpty { null },
        { onChange(draft.copy(cost = it.orEmpty())) },
        problem = problem,
    )
    FormNumberField(
        "holding.price",
        stringResource(Res.string.holding_sheet_price),
        budgetMoneySpec(settings),
        draft.price.ifEmpty { null },
        { onChange(draft.copy(price = it.orEmpty())) },
        problem = problem,
    )
    ProblemField(problem, HOLDING_CURRENCY) { edited ->
        TextFieldCard(
            stringResource(Res.string.holding_sheet_currency),
            draft.currency,
            {
                edited()
                onChange(draft.copy(currency = it.take(CURRENCY_CODE_LENGTH).uppercase()))
            },
            TextFieldOptions(
                placeholder = accountCurrency,
                keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Characters, autoCorrectEnabled = false),
            ),
        )
    }
}

private const val HOLDING_NAME = "holding.name"
private const val HOLDING_CURRENCY = "holding.currency"

/** The field a refusal from [holdingFrom] is about. */
internal fun holdingProblemField(problem: StringResource): String =
    when (problem) {
        Res.string.holding_sheet_units_problem -> "holding.units"
        Res.string.holding_sheet_cost_problem -> "holding.cost"
        Res.string.holding_sheet_price_problem -> "holding.price"
        Res.string.holding_sheet_currency_problem -> HOLDING_CURRENCY
        else -> HOLDING_NAME
    }

private const val NAME_LIMIT = 40
