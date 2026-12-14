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
import app.tandemforactual.data.regions.au.pension.AuAgePension
import app.tandemforactual.data.regions.global.pension.PublicPension
import app.tandemforactual.data.regions.uk.pension.UkStatePension
import app.tandemforactual.data.regions.uk.retirement.pension.UkPension
import app.tandemforactual.ui.core.HUNDREDTHS_PER_UNIT
import app.tandemforactual.ui.core.format.resolve
import app.tandemforactual.ui.design.buttons.SecondaryButton
import app.tandemforactual.ui.design.feedback.InlineMessage
import app.tandemforactual.ui.design.feedback.InlineMessageKind
import app.tandemforactual.ui.design.money.tabularTextStyle
import app.tandemforactual.ui.design.templates.TextFieldCard
import app.tandemforactual.ui.design.templates.TextFieldOptions
import app.tandemforactual.ui.design.theme.TandemTypography
import app.tandemforactual.ui.design.theme.tandemPalette
import app.tandemforactual.ui.generated.resources.Res
import app.tandemforactual.ui.generated.resources.retirement_optional
import app.tandemforactual.ui.generated.resources.retirement_pensions_au_full
import app.tandemforactual.ui.generated.resources.retirement_pensions_au_use_couple
import app.tandemforactual.ui.generated.resources.retirement_pensions_au_use_single
import app.tandemforactual.ui.generated.resources.retirement_pensions_uk_change_over
import app.tandemforactual.ui.generated.resources.retirement_pensions_uk_full
import app.tandemforactual.ui.generated.resources.retirement_pensions_uk_years
import org.jetbrains.compose.resources.stringResource

/** The age to start from: the person's Social Security full retirement age or UK State Pension age, else the usual age. */
internal fun defaultStartAge(
    pension: PublicPension,
    birthYear: Int?,
): Int? = pension.standardAgeFor(birthYear)

/** An amount with its pence or cents, for weekly and fortnightly rates. */
internal fun planMoneyExact(
    minor: Long,
    currency: String,
): String = planMoney(minor, currency) + "." + (kotlin.math.abs(minor) % HUNDREDTHS_PER_UNIT).toString().padStart(2, '0')

/** Published full rates that fill in the monthly estimate, for the pensions that have them. */
@Composable
internal fun PensionHelp(
    pension: PublicPension,
    today: String,
    birthYear: Int?,
    onAmountChange: (String) -> Unit,
) {
    when (pension.id) {
        UkStatePension.ID -> UkStatePensionHelp(UkPension.planYear(today), birthYear, onAmountChange)
        AuAgePension.ID -> AgePensionHelp(today, pension.currency, onAmountChange)
        else -> Unit
    }
}

/** Works out a monthly amount from qualifying years on the National Insurance record. */
@Composable
private fun UkStatePensionHelp(
    year: Int,
    birthYear: Int?,
    onAmountChange: (String) -> Unit,
) {
    var years by remember { mutableStateOf("") }
    if (birthYear != null && UkStatePension.inChangeOver(birthYear)) {
        InlineMessage(stringResource(Res.string.retirement_pensions_uk_change_over, UkStatePension.age(birthYear)), InlineMessageKind.INFO)
    }
    Text(
        stringResource(
            Res.string.retirement_pensions_uk_full,
            planYearLabel(UkPension, year).resolve(),
            planMoneyExact(UkStatePension.fullWeeklyIn(year), UkPension.currency),
        ),
        color = tandemPalette.muted,
        fontSize = TandemTypography.label,
        style = tabularTextStyle,
    )
    TextFieldCard(
        stringResource(Res.string.retirement_pensions_uk_years),
        years,
        { typed ->
            years = typed.filter(Char::isDigit).take(2)
            years.toIntOrNull()?.let {
                onAmountChange(
                    (UkStatePension.monthly(UkStatePension.weekly(year, it)) / HUNDREDTHS_PER_UNIT).toString(),
                )
            }
        },
        TextFieldOptions(
            placeholder = stringResource(Res.string.retirement_optional),
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
        ),
    )
}

/** Fills in the full single or couple rate; the means tests can make yours lower. */
@Composable
private fun AgePensionHelp(
    today: String,
    currency: String,
    onAmountChange: (String) -> Unit,
) {
    val rate = AuAgePension.rateOn(today)
    Text(
        stringResource(
            Res.string.retirement_pensions_au_full,
            planMoneyExact(rate.singleMinor, currency),
            planMoneyExact(rate.coupleEachMinor, currency),
        ),
        color = tandemPalette.muted,
        fontSize = TandemTypography.label,
        style = tabularTextStyle,
    )
    SecondaryButton(stringResource(Res.string.retirement_pensions_au_use_single), Modifier.fillMaxWidth()) {
        onAmountChange((AuAgePension.monthly(rate.singleMinor) / HUNDREDTHS_PER_UNIT).toString())
    }
    SecondaryButton(stringResource(Res.string.retirement_pensions_au_use_couple), Modifier.fillMaxWidth()) {
        onAmountChange((AuAgePension.monthly(rate.coupleEachMinor) / HUNDREDTHS_PER_UNIT).toString())
    }
}
