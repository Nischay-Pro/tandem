@file:Suppress("ktlint:standard:function-naming")

package app.tandemforactual.ui.feature.reports

import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.sp
import app.tandemforactual.data.actual.jsMathRound
import app.tandemforactual.data.formula.FormulaOutcome
import app.tandemforactual.data.formula.FormulaValue
import app.tandemforactual.data.store.BudgetDashboardCard
import app.tandemforactual.data.store.BudgetDisplaySettings
import app.tandemforactual.data.store.FormulaCardMeta
import app.tandemforactual.data.store.FormulaCardResult
import app.tandemforactual.ui.core.format.formatReportCurrency
import app.tandemforactual.ui.design.money.PrivacyAmountText
import app.tandemforactual.ui.design.rows.NoteText
import app.tandemforactual.ui.design.rows.SectionCard
import app.tandemforactual.ui.design.rows.SectionCardBody
import app.tandemforactual.ui.design.rows.SkeletonRows
import app.tandemforactual.ui.design.theme.TandemPalette
import app.tandemforactual.ui.design.theme.TandemTypography
import app.tandemforactual.ui.design.theme.tandemPalette
import app.tandemforactual.ui.generated.resources.Res
import app.tandemforactual.ui.generated.resources.money_flow_card_unsupported
import app.tandemforactual.ui.generated.resources.reports_dashboard_formula_error
import app.tandemforactual.ui.generated.resources.reports_dashboard_formula_start
import app.tandemforactual.ui.generated.resources.reports_dashboard_formula_unsupported
import app.tandemforactual.ui.generated.resources.reports_formula_edit
import org.jetbrains.compose.resources.stringResource

/** A formula card from Actual: its result, sized and coloured as the card's settings say; tapping it opens [onEdit]. */
@Composable
internal fun FormulaCardView(
    card: BudgetDashboardCard,
    result: FormulaCardResult?,
    displaySettings: BudgetDisplaySettings?,
    hideAmounts: Boolean,
    onEdit: () -> Unit,
) {
    val meta = card.formula ?: return
    SectionCard(
        if (meta.showTitle) card.title else "",
        action = stringResource(Res.string.reports_formula_edit),
        onClick = onEdit,
    ) {
        SectionCardBody {
            if (result == null) SkeletonRows(count = 1) else FormulaResultText(meta, result, displaySettings, hideAmounts)
        }
    }
}

/** A formula's result as its card shows it, or why it can't show one. */
@Composable
internal fun FormulaResultText(
    meta: FormulaCardMeta,
    result: FormulaCardResult?,
    displaySettings: BudgetDisplaySettings?,
    hideAmounts: Boolean,
) {
    val current = result ?: return
    val outcome = current.outcome
    if (outcome is FormulaOutcome.Unsupported) {
        NoteText(stringResource(Res.string.reports_dashboard_formula_unsupported, outcome.function))
        return
    }
    if (outcome is FormulaOutcome.UnsupportedFilter) {
        NoteText(stringResource(Res.string.money_flow_card_unsupported))
        return
    }
    val text = outcomeText(outcome, displaySettings)
    val palette = tandemPalette
    val color = formulaColor(current.color, palette) ?: if (outcome is FormulaOutcome.Failed) palette.negative else palette.text
    val number = (outcome as? FormulaOutcome.Value)?.value is FormulaValue.Number
    PrivacyAmountText(
        text = text,
        privacyModeEnabled = hideAmounts && outcome is FormulaOutcome.Value,
        modifier = Modifier.fillMaxWidth(),
        color = color,
        fontSize = meta.staticFontSize?.takeIf { it.isFinite() && it > 0.0 }?.sp ?: TandemTypography.amount,
        fontWeight = FontWeight.Bold,
        textAlign = TextAlign.Center,
        maxLines = text.lines().size,
        fractionDigits = if (number) displaySettings?.currencyFractionDigits ?: 2 else 0,
    )
}

@Composable
private fun outcomeText(
    outcome: FormulaOutcome,
    displaySettings: BudgetDisplaySettings?,
): String =
    when (outcome) {
        is FormulaOutcome.Value -> {
            formulaText(outcome.value, displaySettings)
        }

        is FormulaOutcome.Failed -> {
            outcome.error?.let { stringResource(Res.string.reports_dashboard_formula_error, it.name) }
                ?: stringResource(Res.string.reports_dashboard_formula_start)
        }

        is FormulaOutcome.Unsupported, is FormulaOutcome.UnsupportedFilter -> {
            ""
        }
    }

internal const val STORED_MINOR_UNITS_PER_UNIT = 100.0

/** A result as Actual's formula card shows it: numbers as money, text as written, nothing for an empty cell. */
internal fun formulaText(
    value: FormulaValue,
    displaySettings: BudgetDisplaySettings?,
): String =
    when (value) {
        is FormulaValue.Number -> {
            formatReportCurrency(jsMathRound(value.value * STORED_MINOR_UNITS_PER_UNIT).toLong(), displaySettings)
        }

        is FormulaValue.Text -> {
            value.value
        }

        is FormulaValue.Bool -> {
            value.value.toString()
        }

        else -> {
            ""
        }
    }

/** The colour a colour formula picked: a `#rgb` or `#rrggbb` hex value, or one of Actual's theme colours by its role. */
internal fun formulaColor(
    color: String?,
    palette: TandemPalette,
): Color? {
    val value = color?.trim() ?: return null
    return if (value.startsWith("theme:")) themeColor(value.removePrefix("theme:").lowercase(), palette) else hexColor(value)
}

private fun themeColor(
    role: String,
    palette: TandemPalette,
): Color =
    when {
        "error" in role || "negative" in role -> palette.negative
        "warning" in role -> palette.warning
        "notice" in role || "success" in role || "positive" in role -> palette.positive
        "subdued" in role -> palette.muted
        else -> palette.text
    }

private fun hexColor(value: String): Color? {
    val hex = value.removePrefix("#").takeIf { value.startsWith("#") && (it.length == 3 || it.length == 6) } ?: return null
    val full = if (hex.length == 3) hex.map { "$it$it" }.joinToString("") else hex
    val rgb = full.toLongOrNull(16) ?: return null
    return Color(red = (rgb shr 16 and 0xFF).toInt(), green = (rgb shr 8 and 0xFF).toInt(), blue = (rgb and 0xFF).toInt())
}
