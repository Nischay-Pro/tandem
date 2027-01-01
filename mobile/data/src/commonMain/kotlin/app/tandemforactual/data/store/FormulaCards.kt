package app.tandemforactual.data.store

import app.tandemforactual.data.actual.ACCOUNT_GROUP_RECORD
import app.tandemforactual.data.actual.ActualRelease
import app.tandemforactual.data.actual.formatNumber
import app.tandemforactual.data.database.BudgetRecordEntity
import app.tandemforactual.data.formula.FormulaBudget
import app.tandemforactual.data.formula.FormulaBudgetReader
import app.tandemforactual.data.formula.FormulaEvaluator
import app.tandemforactual.data.formula.FormulaNumberFormat
import app.tandemforactual.data.formula.FormulaOutcome
import app.tandemforactual.data.formula.FormulaValue
import app.tandemforactual.data.queued.BUDGET_MONTH_RECORD
import app.tandemforactual.data.queued.IS_PARENT_FIELD
import app.tandemforactual.data.queued.WaitingEdits
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.booleanOrNull
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.doubleOrNull

internal const val FORMULA_CARD = "formula-card"
private const val DEFAULT_FONT_SIZE = 32.0
private const val MIN_FONT_SIZE = 8.0
private const val MAX_FONT_SIZE = 128.0

private val FORMULA_RECORD_TYPES = listOf("category", "category-group", "payee", "account", ACCOUNT_GROUP_RECORD)

/** A formula card's settings as Actual saves them in the card, with Actual's defaults filled in; [name] is empty when unset. */
data class FormulaCardMeta(
    val name: String,
    val formula: String,
    val colorFormula: String,
    val showTitle: Boolean,
    val staticFontSize: Double?,
    val queries: JsonObject?,
)

/** What a formula card shows: the result, and the colour its colour formula picks, such as `#ff0000` or `theme:errorText`. */
data class FormulaCardResult(
    val outcome: FormulaOutcome,
    val color: String?,
)

internal fun formulaCardMeta(meta: JsonObject?): FormulaCardMeta {
    fun text(key: String) = (meta?.get(key) as? JsonPrimitive)?.contentOrNull?.takeIf(String::isNotEmpty)

    return FormulaCardMeta(
        name = text("name").orEmpty(),
        formula = text("formula") ?: "=SUM(1, 2, 3)",
        colorFormula = text("colorFormula").orEmpty(),
        showTitle = (meta?.get("showTitle") as? JsonPrimitive)?.booleanOrNull ?: true,
        staticFontSize = staticFontSize(meta),
        queries = meta?.get("queries") as? JsonObject,
    )
}

/** The number size a card fixes, or null when it leaves the size to fit. */
internal fun staticFontSize(meta: JsonObject?): Double? {
    if ((meta?.get("fontSizeMode") as? JsonPrimitive)?.contentOrNull != "static") return null
    val size = (meta["staticFontSize"] as? JsonPrimitive)?.doubleOrNull?.takeIf { it.isFinite() && it > 0.0 } ?: return DEFAULT_FONT_SIZE
    return size.coerceIn(MIN_FONT_SIZE, MAX_FONT_SIZE)
}

/** [formulaBudget], read off the main thread. */
suspend fun LocalBudgetRepository.readFormulaBudget(
    budgetId: String,
    todayIso: String,
    waiting: WaitingEdits,
    release: ActualRelease,
): FormulaBudget = withContext(Dispatchers.Default) { formulaBudget(budgetId, todayIso, waiting, release) }

/** The budget data formula cards read, from the records on this device with the [waiting] edits, for [todayIso] and [release]. */
private suspend fun LocalBudgetRepository.formulaBudget(
    budgetId: String,
    todayIso: String,
    waiting: WaitingEdits,
    release: ActualRelease,
): FormulaBudget {
    val records = FORMULA_RECORD_TYPES.associateWith { type -> findRecords(budgetId, type) }
    val bodies = records.mapValues { (_, found) -> found.mapNotNull { it.countedBody() } }
    val months = findRecords(budgetId, BUDGET_MONTH_RECORD).mapNotNull { record -> record.body()?.let { record.recordId to it } }
    val reader =
        FormulaBudgetReader(
            categories = waiting.categoryBodies(bodies.getValue("category")),
            categoryGroups = waiting.groupBodies(bodies.getValue("category-group")),
            payees = bodies.getValue("payee"),
            accounts = bodies.getValue("account"),
            accountGroups = bodies.getValue(ACCOUNT_GROUP_RECORD),
            budgetMonths = waiting.months(months).map { it.second },
            today = todayIso,
            release = release,
        )
    forEachVisibleRecord(budgetId, "transaction") { record ->
        countedBody(bodyOf(record.localJson, record.remoteJson), record.isParent)
            ?.let { reader.add(waiting.transactionBody(it), (record.transfer == true).takeIf { record.localJson != null }) }
    }
    return reader.finish()
}

/** This record's body, as one transaction when it is a split whose parts are all waiting to be deleted. */
private fun BudgetRecordEntity.countedBody(): JsonObject? = countedBody(body(), isParent)

private fun countedBody(
    body: JsonObject?,
    isParent: Boolean,
): JsonObject? {
    if (body == null) return null
    val stoppedSplitting = !isParent && body.displayBoolean(IS_PARENT_FIELD)
    return if (stoppedSplitting) JsonObject(body + (IS_PARENT_FIELD to JsonPrimitive(false)) - "subtransactions") else body
}

/** Evaluates a formula card and its colour formula as Actual does, reading `RESULT` and `theme_…` names in the colour. */
fun evaluateFormulaCard(
    meta: FormulaCardMeta,
    budget: FormulaBudget,
    format: FormulaNumberFormat,
): FormulaCardResult {
    val data = budget.card(meta.queries)
    val outcome = FormulaEvaluator(data, format) { null }.evaluate(meta.formula)
    if (meta.colorFormula.isEmpty()) return FormulaCardResult(outcome, null)
    val result =
        when (val value = (outcome as? FormulaOutcome.Value)?.value) {
            is FormulaValue.Number, is FormulaValue.Text -> value
            is FormulaValue.Bool -> FormulaValue.Text(value.value.toString())
            else -> FormulaValue.Number(0.0)
        }
    val names: (String) -> FormulaValue? = { name ->
        when {
            name.equals("RESULT", ignoreCase = true) -> result
            name.startsWith("theme_", ignoreCase = true) -> FormulaValue.Text("theme:" + name.drop(6))
            else -> null
        }
    }
    val color =
        when (val value = (FormulaEvaluator(data, format, names).evaluate(meta.colorFormula) as? FormulaOutcome.Value)?.value) {
            is FormulaValue.Text -> value.value.takeIf(String::isNotEmpty)
            is FormulaValue.Number -> value.value.takeIf { it != 0.0 }?.let(::formatNumber)
            is FormulaValue.Bool -> "true".takeIf { value.value }
            else -> null
        }
    return FormulaCardResult(outcome, color)
}

/** FORMATNUMBER and FORMATCURRENCY defaults from the budget's settings, as Actual derives them. */
fun formulaNumberFormat(settings: BudgetDisplaySettings?): FormulaNumberFormat {
    val (thousands, decimal) =
        when (settings?.numberFormat) {
            "dot-comma" -> "." to ","
            "space-comma" -> "\u202F" to ","
            "apostrophe-dot" -> "\u2019" to "."
            "comma-dot-in" -> "," to "."
            else -> "," to "."
        }
    val digits = settings?.currencyFractionDigits ?: 2
    return FormulaNumberFormat(
        decimals = if (settings?.hideFraction == true) 0 else digits,
        thousandsSeparator = thousands,
        decimalSeparator = decimal,
        currencySymbol = settings?.currencySymbol ?: "$",
        currencyDecimals = digits,
        symbolAfter = settings?.currencySymbolPosition == "after",
        spaceBetween = settings?.currencySpaceBetweenAmountAndSymbol == true,
    )
}
