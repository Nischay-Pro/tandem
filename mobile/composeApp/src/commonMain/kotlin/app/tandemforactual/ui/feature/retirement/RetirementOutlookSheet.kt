@file:Suppress("ktlint:standard:function-naming")

package app.tandemforactual.ui.feature.retirement

import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.input.KeyboardType
import app.tandemforactual.data.planning.RetirementOutlook
import app.tandemforactual.data.store.BudgetDisplaySettings
import app.tandemforactual.ui.core.format.formatAmount
import app.tandemforactual.ui.core.format.parseAmountMinorUnits
import app.tandemforactual.ui.core.ui.amountOptions
import app.tandemforactual.ui.core.ui.formatRateBasisPoints
import app.tandemforactual.ui.core.ui.parseRateBasisPoints
import app.tandemforactual.ui.design.buttons.TandemActionButton
import app.tandemforactual.ui.design.buttons.TandemActionButtonTone
import app.tandemforactual.ui.design.buttons.TandemModalHeader
import app.tandemforactual.ui.design.feedback.InlineMessage
import app.tandemforactual.ui.design.feedback.InlineMessageKind
import app.tandemforactual.ui.design.sheets.SheetActions
import app.tandemforactual.ui.design.sheets.SheetCard
import app.tandemforactual.ui.design.sheets.TandemTaskSheet
import app.tandemforactual.ui.design.templates.TextFieldCard
import app.tandemforactual.ui.design.templates.TextFieldOptions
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

private const val AGE_DIGITS = 3

/** The fields of the assumptions sheet as typed. */
internal class OutlookFields(
    outlook: RetirementOutlook?,
    val currentAge: Int,
    settings: BudgetDisplaySettings?,
) {
    var retirementAge by mutableStateOf(
        (outlook?.retirementAge ?: RetirementOutlook.DEFAULT_RETIREMENT_AGE).coerceAtLeast(currentAge).toString(),
    )
    var targetAge by mutableStateOf((outlook?.targetAge ?: RetirementOutlook.DEFAULT_TARGET_AGE).toString())
    var spending by mutableStateOf(outlook?.yearlySpendingMinor?.let { formatAmount(it, settings) }.orEmpty())
    var contribution by mutableStateOf(
        outlook
            ?.yearlyContributionMinor
            ?.takeIf { it > 0 }
            ?.let { formatAmount(it, settings) }
            .orEmpty(),
    )
    var returnRate by mutableStateOf(rateText(outlook?.returnBasisPoints ?: RetirementOutlook.DEFAULT_RETURN_BASIS_POINTS))
    var volatility by mutableStateOf(rateText(outlook?.volatilityBasisPoints ?: RetirementOutlook.DEFAULT_VOLATILITY_BASIS_POINTS))
    var inflation by mutableStateOf(rateText(outlook?.inflationBasisPoints ?: RetirementOutlook.DEFAULT_INFLATION_BASIS_POINTS))
}

/** Whether the sheet's save can run now, and whether one is running. */
internal class SaveState(
    val enabled: Boolean,
    val running: Boolean,
)

private fun rateText(basisPoints: Int) = formatRateBasisPoints(basisPoints).removeSuffix("%")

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

/** The assumptions [fields] describe, or the first thing to fix. */
internal fun outlookOrProblem(
    fields: OutlookFields,
    settings: BudgetDisplaySettings?,
): Pair<RetirementOutlook?, StringResource?> {
    val retirementAge = fields.retirementAge.trim().toIntOrNull()
    val targetAge = fields.targetAge.trim().toIntOrNull()
    val spending = fields.spending.takeIf(String::isNotBlank)?.let { parseAmountMinorUnits(it, settings) }
    val contribution = fields.contribution.takeIf(String::isNotBlank)?.let { parseAmountMinorUnits(it, settings) ?: -1 } ?: 0
    val rates = listOf(fields.returnRate, fields.volatility, fields.inflation).map(::parseRateBasisPoints)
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
    val fields = remember(visible) { OutlookFields(outlook, currentAge, settings) }
    var error by remember(visible) { mutableStateOf<StringResource?>(null) }
    val number = TextFieldOptions(keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number))
    val decimal = TextFieldOptions(keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal))
    TandemTaskSheet(visible = visible, onDismissRequest = onDismiss, onDismissed = {}) {
        SheetCard(
            header = { TandemModalHeader(stringResource(Res.string.retirement_outlook_sheet_title), onClose = onDismiss) },
            actions = {
                SheetActions(
                    label = stringResource(Res.string.retirement_outlook_save),
                    onClick = {
                        val (saved, problem) = outlookOrProblem(fields, settings)
                        error = problem
                        saved?.let(onSave)
                    },
                    enabled = saving.enabled,
                    loading = saving.running,
                )
            },
        ) {
            TextFieldCard(
                stringResource(Res.string.retirement_outlook_retire_at),
                fields.retirementAge,
                { fields.retirementAge = it.take(AGE_DIGITS) },
                number,
            )
            TextFieldCard(
                stringResource(Res.string.retirement_outlook_plan_to),
                fields.targetAge,
                { fields.targetAge = it.take(AGE_DIGITS) },
                number,
            )
            TextFieldCard(
                stringResource(Res.string.retirement_outlook_spending),
                fields.spending,
                { fields.spending = it },
                settings.amountOptions(),
            )
            Text(
                stringResource(Res.string.retirement_outlook_spending_hint),
                color = tandemPalette.muted,
                fontSize = TandemTypography.label,
            )
            TextFieldCard(
                stringResource(Res.string.retirement_outlook_contribution),
                fields.contribution,
                { fields.contribution = it },
                settings.amountOptions(),
            )
            TextFieldCard(stringResource(Res.string.retirement_outlook_return), fields.returnRate, { fields.returnRate = it }, decimal)
            TextFieldCard(stringResource(Res.string.retirement_outlook_volatility), fields.volatility, { fields.volatility = it }, decimal)
            TextFieldCard(stringResource(Res.string.retirement_outlook_inflation), fields.inflation, { fields.inflation = it }, decimal)
            error?.let { InlineMessage(stringResource(it), InlineMessageKind.ERROR) }
            Text(stringResource(Res.string.retirement_outlook_private), color = tandemPalette.muted, fontSize = TandemTypography.label)
        }
    }
}
