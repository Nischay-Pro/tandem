@file:Suppress("ktlint:standard:function-naming")

package app.tandemforactual.ui.feature.retirement

import androidx.compose.material.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.Saver
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import app.tandemforactual.data.planning.RetirementOutlook
import app.tandemforactual.data.store.BudgetDisplaySettings
import app.tandemforactual.ui.core.MAX_AGE_DIGITS
import app.tandemforactual.ui.core.format.hundredthsText
import app.tandemforactual.ui.core.format.numberSeparators
import app.tandemforactual.ui.core.format.toHundredths
import app.tandemforactual.ui.core.state.forBudget
import app.tandemforactual.ui.core.state.readSaved
import app.tandemforactual.ui.core.ui.OnOpened
import app.tandemforactual.ui.core.ui.toRateBasisPoints
import app.tandemforactual.ui.design.buttons.TandemModalHeader
import app.tandemforactual.ui.design.sheets.SheetActions
import app.tandemforactual.ui.design.sheets.SheetCard
import app.tandemforactual.ui.design.sheets.TandemTaskSheet
import app.tandemforactual.ui.design.templates.FieldProblem
import app.tandemforactual.ui.design.templates.FormNumberField
import app.tandemforactual.ui.design.templates.NumberKeypadSlot
import app.tandemforactual.ui.design.templates.ProvideNumberKeypad
import app.tandemforactual.ui.design.templates.budgetMoneySpec
import app.tandemforactual.ui.design.templates.percentSpec
import app.tandemforactual.ui.design.templates.rememberFieldProblem
import app.tandemforactual.ui.design.templates.wholeSpec
import app.tandemforactual.ui.design.theme.TandemTypography
import app.tandemforactual.ui.design.theme.tandemPalette
import app.tandemforactual.ui.generated.resources.Res
import app.tandemforactual.ui.generated.resources.retirement_outlook_contribution
import app.tandemforactual.ui.generated.resources.retirement_outlook_error_age_passed
import app.tandemforactual.ui.generated.resources.retirement_outlook_error_ages
import app.tandemforactual.ui.generated.resources.retirement_outlook_error_rates
import app.tandemforactual.ui.generated.resources.retirement_outlook_error_spending
import app.tandemforactual.ui.generated.resources.retirement_outlook_inflation
import app.tandemforactual.ui.generated.resources.retirement_outlook_plan_to
import app.tandemforactual.ui.generated.resources.retirement_outlook_private
import app.tandemforactual.ui.generated.resources.retirement_outlook_retire_at
import app.tandemforactual.ui.generated.resources.retirement_outlook_return
import app.tandemforactual.ui.generated.resources.retirement_outlook_save
import app.tandemforactual.ui.generated.resources.retirement_outlook_sheet_title
import app.tandemforactual.ui.generated.resources.retirement_outlook_spending
import app.tandemforactual.ui.generated.resources.retirement_outlook_spending_hint
import app.tandemforactual.ui.generated.resources.retirement_outlook_volatility
import org.jetbrains.compose.resources.StringResource
import org.jetbrains.compose.resources.stringResource

private const val OLDEST_AGE = 120

/** The fields of the assumptions sheet as typed. */
internal class OutlookFields(
    outlook: RetirementOutlook?,
    val currentAge: Int,
) {
    var retirementAge by mutableStateOf<String?>(
        (outlook?.retirementAge ?: RetirementOutlook.DEFAULT_RETIREMENT_AGE).coerceAtLeast(currentAge).toString(),
    )
    var targetAge by mutableStateOf<String?>((outlook?.targetAge ?: RetirementOutlook.DEFAULT_TARGET_AGE).toString())
    var spending by mutableStateOf(outlook?.yearlySpendingMinor?.hundredthsText())
    var contribution by mutableStateOf(outlook?.yearlyContributionMinor?.takeIf { it > 0 }?.hundredthsText())
    var returnRate by mutableStateOf<String?>(rateText(outlook?.returnBasisPoints ?: RetirementOutlook.DEFAULT_RETURN_BASIS_POINTS))
    var volatility by mutableStateOf<String?>(rateText(outlook?.volatilityBasisPoints ?: RetirementOutlook.DEFAULT_VOLATILITY_BASIS_POINTS))
    var inflation by mutableStateOf<String?>(rateText(outlook?.inflationBasisPoints ?: RetirementOutlook.DEFAULT_INFLATION_BASIS_POINTS))
}

/** The assumptions as typed, for the system to restore; the saved list is read back safely and for [currentAge] only. */
internal fun outlookFieldsSaver(currentAge: Int): Saver<OutlookFields, Any> =
    Saver(
        save = { with(it) { listOf(retirementAge, targetAge, spending, contribution, returnRate, volatility, inflation) } },
        restore = { saved ->
            readSaved(saved) {
                OutlookFields(null, currentAge).also {
                    it.retirementAge = nullableString()
                    it.targetAge = nullableString()
                    it.spending = nullableString()
                    it.contribution = nullableString()
                    it.returnRate = nullableString()
                    it.volatility = nullableString()
                    it.inflation = nullableString()
                }
            }
        },
    )

/** Puts every field back to the saved outlook's. */
internal fun OutlookFields.resetTo(outlook: RetirementOutlook?) {
    val fresh = OutlookFields(outlook, currentAge)
    retirementAge = fresh.retirementAge
    targetAge = fresh.targetAge
    spending = fresh.spending
    contribution = fresh.contribution
    returnRate = fresh.returnRate
    volatility = fresh.volatility
    inflation = fresh.inflation
}

/** Whether the sheet's save can run now, and whether one is running. */
internal class SaveState(
    val enabled: Boolean,
    val running: Boolean,
    val budgetId: String = "",
)

private fun rateText(basisPoints: Int): String = basisPoints.toLong().hundredthsText()

private fun agesProblem(
    retirementAge: Int?,
    targetAge: Int?,
    currentAge: Int,
): StringResource? =
    when {
        retirementAge == null || targetAge == null -> Res.string.retirement_outlook_error_ages
        targetAge !in retirementAge + 1..OLDEST_AGE -> Res.string.retirement_outlook_error_ages
        retirementAge < currentAge -> Res.string.retirement_outlook_error_age_passed
        else -> null
    }

private const val OUTLOOK_RETIRE_AT = "outlook.retireAt"
private const val OUTLOOK_PLAN_TO = "outlook.planTo"
private const val OUTLOOK_SPENDING = "outlook.spending"
private const val OUTLOOK_CONTRIBUTION = "outlook.contribution"
private const val OUTLOOK_RETURN = "outlook.return"
private const val OUTLOOK_VOLATILITY = "outlook.volatility"
private const val OUTLOOK_INFLATION = "outlook.inflation"

/** The field a [problem] from [outlookOrProblem] is about, down to which rate or amount is wrong. */
internal fun outlookProblemField(
    problem: StringResource,
    fields: OutlookFields,
): String =
    when (problem) {
        Res.string.retirement_outlook_error_age_passed -> {
            OUTLOOK_RETIRE_AT
        }

        Res.string.retirement_outlook_error_ages -> {
            if (fields.retirementAge?.toIntOrNull() == null) OUTLOOK_RETIRE_AT else OUTLOOK_PLAN_TO
        }

        Res.string.retirement_outlook_error_spending -> {
            if (fields.spending.toHundredths()?.let { it > 0 } ==
                true
            ) {
                OUTLOOK_CONTRIBUTION
            } else {
                OUTLOOK_SPENDING
            }
        }

        else -> {
            listOf(OUTLOOK_RETURN to fields.returnRate, OUTLOOK_VOLATILITY to fields.volatility, OUTLOOK_INFLATION to fields.inflation)
                .firstOrNull { it.second.toRateBasisPoints() == null }
                ?.first ?: OUTLOOK_RETURN
        }
    }

/** The assumptions [fields] describe, or the first thing to fix. */
internal fun outlookOrProblem(fields: OutlookFields): Pair<RetirementOutlook?, StringResource?> {
    val retirementAge = fields.retirementAge?.toIntOrNull()
    val targetAge = fields.targetAge?.toIntOrNull()
    val spending = fields.spending.toHundredths()
    val contribution = if (fields.contribution == null) 0 else fields.contribution.toHundredths() ?: -1
    val rates = listOf(fields.returnRate, fields.volatility, fields.inflation).map { it.toRateBasisPoints() }
    val ages = agesProblem(retirementAge, targetAge, fields.currentAge)
    return when {
        retirementAge == null || targetAge == null || ages != null -> {
            null to (ages ?: Res.string.retirement_outlook_error_ages)
        }

        spending == null || spending <= 0 || contribution < 0 -> {
            null to Res.string.retirement_outlook_error_spending
        }

        rates.any { it == null } -> {
            null to Res.string.retirement_outlook_error_rates
        }

        else -> {
            RetirementOutlook(retirementAge, targetAge, spending, contribution, rates[0]!!, rates[1]!!, rates[2]!!) to null
        }
    }
}

/** Edits the retirement simulation's assumptions; they're kept in Tandem's encrypted planning records only. */
@Composable
internal fun RetirementOutlookSheet(
    visible: Boolean,
    outlook: RetirementOutlook?,
    currentAge: Int,
    settings: BudgetDisplaySettings?,
    saving: SaveState,
    onDismiss: () -> Unit,
    onSave: (RetirementOutlook) -> Unit,
) {
    val budgetId = saving.budgetId
    val fields = rememberSaveable(saver = outlookFieldsSaver(currentAge).forBudget(budgetId)) { OutlookFields(outlook, currentAge) }
    OnOpened(visible, budgetId, "outlook-open") { fields.resetTo(outlook) }
    val problem = rememberFieldProblem(visible)
    ProvideNumberKeypad(settings.numberSeparators()) { keypad ->
        TandemTaskSheet(visible = visible, onDismissRequest = onDismiss, onDismissed = {}) {
            SheetCard(
                header = { TandemModalHeader(stringResource(Res.string.retirement_outlook_sheet_title), onClose = onDismiss) },
                actions = {
                    NumberKeypadSlot()
                    SheetActions(
                        label = stringResource(Res.string.retirement_outlook_save),
                        onClick = {
                            if (!keypad.commit()) return@SheetActions
                            val (saved, refused) = outlookOrProblem(fields)
                            problem.settle(refused, refused?.let { outlookProblemField(it, fields) })
                            saved?.let(onSave)
                        },
                        enabled = saving.enabled,
                        loading = saving.running,
                    )
                },
            ) {
                OutlookFieldRows(fields, settings, problem)
                Text(stringResource(Res.string.retirement_outlook_private), color = tandemPalette.muted, fontSize = TandemTypography.label)
            }
        }
    }
}

@Composable
private fun OutlookFieldRows(
    fields: OutlookFields,
    settings: BudgetDisplaySettings?,
    problem: FieldProblem,
) {
    FormNumberField(
        OUTLOOK_RETIRE_AT,
        stringResource(Res.string.retirement_outlook_retire_at),
        wholeSpec(MAX_AGE_DIGITS),
        fields.retirementAge,
        { fields.retirementAge = it },
        problem = problem,
    )
    FormNumberField(
        OUTLOOK_PLAN_TO,
        stringResource(Res.string.retirement_outlook_plan_to),
        wholeSpec(MAX_AGE_DIGITS),
        fields.targetAge,
        { fields.targetAge = it },
        problem = problem,
    )
    FormNumberField(
        OUTLOOK_SPENDING,
        stringResource(Res.string.retirement_outlook_spending),
        budgetMoneySpec(settings),
        fields.spending,
        { fields.spending = it },
        problem = problem,
    )
    Text(
        stringResource(Res.string.retirement_outlook_spending_hint),
        color = tandemPalette.muted,
        fontSize = TandemTypography.label,
    )
    OutlookAssumptionFields(fields, settings, problem)
}

@Composable
private fun OutlookAssumptionFields(
    fields: OutlookFields,
    settings: BudgetDisplaySettings?,
    problem: FieldProblem,
) {
    FormNumberField(
        OUTLOOK_CONTRIBUTION,
        stringResource(Res.string.retirement_outlook_contribution),
        budgetMoneySpec(settings),
        fields.contribution,
        { fields.contribution = it },
        problem = problem,
    )
    FormNumberField(
        OUTLOOK_RETURN,
        stringResource(Res.string.retirement_outlook_return),
        percentSpec(),
        fields.returnRate,
        { fields.returnRate = it },
        problem = problem,
    )
    FormNumberField(
        OUTLOOK_VOLATILITY,
        stringResource(Res.string.retirement_outlook_volatility),
        percentSpec(),
        fields.volatility,
        { fields.volatility = it },
        problem = problem,
    )
    FormNumberField(
        OUTLOOK_INFLATION,
        stringResource(Res.string.retirement_outlook_inflation),
        percentSpec(),
        fields.inflation,
        { fields.inflation = it },
        problem = problem,
    )
}
