package app.tandemforactual.ui.core.automation

import app.tandemforactual.data.counting.CountedFlows
import app.tandemforactual.data.database.TandemDatabase
import app.tandemforactual.data.planning.CountingPlan
import app.tandemforactual.data.store.BudgetDisplaySettings
import app.tandemforactual.data.store.LocalBudgetRepository
import app.tandemforactual.data.store.ReadingOnly
import app.tandemforactual.data.store.findRecord
import app.tandemforactual.data.store.findRecords
import app.tandemforactual.data.store.readAccountBalance
import app.tandemforactual.data.store.readBudgetDisplaySettings
import app.tandemforactual.data.store.storedCounting
import app.tandemforactual.ui.core.ACCOUNT_RECORD
import app.tandemforactual.ui.core.BALANCE_FIELD
import app.tandemforactual.ui.core.BUDGETED_FIELD
import app.tandemforactual.ui.core.BUDGET_MONTH_RECORD
import app.tandemforactual.ui.core.CATEGORIES_FIELD
import app.tandemforactual.ui.core.CATEGORY_GROUPS_FIELD
import app.tandemforactual.ui.core.HUNDREDTHS_PER_UNIT
import app.tandemforactual.ui.core.ID_FIELD
import app.tandemforactual.ui.core.NAME_FIELD
import app.tandemforactual.ui.core.TOTAL_BALANCE_FIELD
import app.tandemforactual.ui.core.TOTAL_BUDGETED_FIELD
import app.tandemforactual.ui.core.TO_BUDGET_FIELD
import app.tandemforactual.ui.core.format.formatCurrency
import app.tandemforactual.ui.core.format.monthIdOf
import app.tandemforactual.ui.core.format.uiText
import app.tandemforactual.ui.core.session.budget.storedCategoryDeletes
import app.tandemforactual.ui.core.state.longValue
import app.tandemforactual.ui.core.state.recordBody
import app.tandemforactual.ui.core.state.stringValue
import app.tandemforactual.ui.generated.resources.Res
import app.tandemforactual.ui.generated.resources.automation_balance_has
import app.tandemforactual.ui.generated.resources.automation_balance_owes
import app.tandemforactual.ui.generated.resources.automation_category_unknown
import app.tandemforactual.ui.generated.resources.automation_left_category
import app.tandemforactual.ui.generated.resources.automation_left_category_over
import app.tandemforactual.ui.generated.resources.automation_left_detail
import app.tandemforactual.ui.generated.resources.automation_left_month
import app.tandemforactual.ui.generated.resources.automation_left_month_over
import app.tandemforactual.ui.generated.resources.automation_month_format
import app.tandemforactual.ui.generated.resources.automation_month_missing
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import org.jetbrains.compose.resources.getString

data class AutomationReadInput(
    val category: String? = null,
    val account: String? = null,
    val month: String? = null,
)

/** Budget numbers in minor units, for one category when one was asked for and otherwise for the whole month. */
data class AutomationBudgetNumbers(
    val leftToSpendMinor: Long?,
    val budgetedMinor: Long?,
    val spentMinor: Long?,
    val accountBalanceMinor: Long?,
    val toBudgetMinor: Long?,
    val displaySettings: BudgetDisplaySettings?,
) {
    /** Each number as plain decimal text that automation apps can do maths with, such as "-12.40"; blank when unknown. */
    fun text(minor: Long?): String = minor?.let { automationDecimal(it, displaySettings?.currencyFractionDigits ?: 2) }.orEmpty()

    /** Left to spend as Siri says and shows it, for [categoryName] or, without one, the whole month. */
    suspend fun leftToSpend(categoryName: String?): AutomationLeftToSpend {
        val left = leftToSpendMinor ?: 0L
        val amount = formatCurrency(kotlin.math.abs(left), displaySettings)
        val sentence =
            when {
                categoryName == null && left < 0 -> getString(Res.string.automation_left_month_over, amount)
                categoryName == null -> getString(Res.string.automation_left_month, amount)
                left < 0 -> getString(Res.string.automation_left_category_over, categoryName, amount)
                else -> getString(Res.string.automation_left_category, amount, categoryName)
            }
        val budgeted = formatCurrency(budgetedMinor ?: 0L, displaySettings)
        val spent = formatCurrency(spentMinor ?: 0L, displaySettings)
        return AutomationLeftToSpend(
            amountText = amount,
            overspent = left < 0,
            sentence = sentence,
            detail = getString(Res.string.automation_left_detail, budgeted, spent),
            value = text(left),
        )
    }
}

/** [value] is plain decimal text for Shortcuts to do maths with; [sentence] is what Siri says, such as "Checking has $1,240.00." */
data class AutomationAccountBalance(
    val amountText: String,
    val sentence: String,
    val value: String,
)

/** The account's balance as Siri says and shows it; a balance below zero reads as owed. */
suspend fun AutomationBudgetNumbers.accountBalance(accountName: String): AutomationAccountBalance {
    val balance = accountBalanceMinor ?: 0L
    val amount = formatCurrency(kotlin.math.abs(balance), displaySettings)
    val sentence =
        getString(if (balance < 0) Res.string.automation_balance_owes else Res.string.automation_balance_has, accountName, amount)
    return AutomationAccountBalance(formatCurrency(balance, displaySettings), sentence, text(balance))
}

/** [value] is plain decimal text for Shortcuts to do maths with; the rest is formatted the way Tandem shows amounts. */
data class AutomationLeftToSpend(
    val amountText: String,
    val overspent: Boolean,
    val sentence: String,
    val detail: String,
    val value: String,
)

private val MONTH = Regex("^[0-9]{4}-(0[1-9]|1[0-2])$")

/**
 * Reads this device's copy of the budget only; nothing is fetched. Spending is positive, refunds make it smaller, and it's
 * counted under [plan] as every screen counts it, over the period that goes with the month; what's left and budgeted
 * are the budget sheet's.
 */
suspend fun readAutomationBudget(
    database: TandemDatabase,
    budgetId: String,
    input: AutomationReadInput,
    todayIso: String,
    plan: CountingPlan,
): AutomationBudgetNumbers {
    val repository = LocalBudgetRepository(database, writeLock = ReadingOnly) { 0L }
    val month = automationInput(input.month) ?: monthIdOf(todayIso)
    if (!MONTH.matches(month)) {
        throw AutomationException(AutomationErrorCode.MONTH, uiText(Res.string.automation_month_format, monthIdOf(todayIso)))
    }
    val body =
        repository.findRecord(budgetId, BUDGET_MONTH_RECORD, month)?.recordBody()
            ?: throw AutomationException(AutomationErrorCode.NOT_ON_DEVICE, uiText(Res.string.automation_month_missing, month))
    val categoryText = automationInput(input.category)
    val scope = categoryText?.let { budgetMonthCategory(body, it) } ?: body
    val leftKey = if (categoryText == null) TOTAL_BALANCE_FIELD else BALANCE_FIELD
    val budgetedKey = if (categoryText == null) TOTAL_BUDGETED_FIELD else BUDGETED_FIELD
    val balance =
        automationInput(input.account)?.let { text ->
            val account = automationAccount(repository.findRecords(budgetId, ACCOUNT_RECORD), text)
            repository.readAccountBalance(budgetId, account.recordId, todayIso)
        }
    val counting = storedCounting(repository, budgetId, plan, repository.storedCategoryDeletes(budgetId))
    val flows = counting.flows(plan.monthStart.spendingPeriodOf(month, todayIso), todayIso)
    return AutomationBudgetNumbers(
        leftToSpendMinor = scope.longValue(leftKey),
        budgetedMinor = scope.longValue(budgetedKey),
        spentMinor = countedSpending(flows, categoryText?.let { scope.stringValue(ID_FIELD) }),
        accountBalanceMinor = balance,
        toBudgetMinor = body.longValue(TO_BUDGET_FIELD),
        displaySettings = repository.readBudgetDisplaySettings(budgetId),
    )
}

/** What [flows] count as spent in [categoryId], or in all of them without one. */
private fun countedSpending(
    flows: CountedFlows,
    categoryId: String?,
): Long = categoryId?.let { flows.spendingByCategory[it] ?: 0L } ?: flows.spendingMinor

private fun budgetMonthCategory(
    month: JsonObject,
    text: String,
): JsonObject {
    val categories =
        (month[CATEGORY_GROUPS_FIELD] as? JsonArray)
            .orEmpty()
            .mapNotNull { it as? JsonObject }
            .flatMap { group -> (group[CATEGORIES_FIELD] as? JsonArray).orEmpty().mapNotNull { it as? JsonObject } }
    return categories.firstOrNull { it.stringValue(ID_FIELD) == text }
        ?: categories.firstOrNull { it.stringValue(NAME_FIELD)?.trim().equals(text, ignoreCase = true) }
        ?: throw AutomationException(AutomationErrorCode.CATEGORY, uiText(Res.string.automation_category_unknown, text))
}

/** Hundredths as plain decimal text with a period and no grouping, rounded to the budget's [fractionDigits]. */
fun automationDecimal(
    hundredths: Long,
    fractionDigits: Int,
): String {
    val magnitude = kotlin.math.abs(hundredths)
    val text =
        if (fractionDigits <= 0) {
            ((magnitude + HUNDREDTHS_PER_UNIT / 2) / HUNDREDTHS_PER_UNIT).toString()
        } else {
            "${magnitude / HUNDREDTHS_PER_UNIT}.${(magnitude % HUNDREDTHS_PER_UNIT).toString().padStart(2, '0')}"
        }
    return if (hundredths < 0 && text.any { it in '1'..'9' }) "-$text" else text
}
