@file:Suppress("ktlint:standard:function-naming")

package app.tandemforactual.ui.feature.retirement

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import app.tandemforactual.data.planning.SpouseBenefit
import app.tandemforactual.data.regions.us.pension.SocialSecurity
import app.tandemforactual.data.regions.us.pension.SpousalBenefit
import app.tandemforactual.data.regions.us.pension.SpousalReason
import app.tandemforactual.ui.core.HUNDREDTHS_PER_UNIT
import app.tandemforactual.ui.core.MONTHS_PER_YEAR
import app.tandemforactual.ui.core.YEAR_LENGTH
import app.tandemforactual.ui.design.money.tabularTextStyle
import app.tandemforactual.ui.design.rows.LabelAndValue
import app.tandemforactual.ui.design.templates.TextFieldCard
import app.tandemforactual.ui.design.templates.TextFieldOptions
import app.tandemforactual.ui.design.theme.TandemSpacing
import app.tandemforactual.ui.design.theme.TandemTypography
import app.tandemforactual.ui.design.theme.tandemPalette
import app.tandemforactual.ui.generated.resources.Res
import app.tandemforactual.ui.generated.resources.retirement_optional
import app.tandemforactual.ui.generated.resources.retirement_spousal_age_months
import app.tandemforactual.ui.generated.resources.retirement_spousal_expected
import app.tandemforactual.ui.generated.resources.retirement_spousal_file_note
import app.tandemforactual.ui.generated.resources.retirement_spousal_intro
import app.tandemforactual.ui.generated.resources.retirement_spousal_no_credits
import app.tandemforactual.ui.generated.resources.retirement_spousal_own
import app.tandemforactual.ui.generated.resources.retirement_spousal_own_larger
import app.tandemforactual.ui.generated.resources.retirement_spousal_reduced
import app.tandemforactual.ui.generated.resources.retirement_spousal_spouse_birth_year
import app.tandemforactual.ui.generated.resources.retirement_spousal_spouse_full_age
import app.tandemforactual.ui.generated.resources.retirement_spousal_spouse_monthly
import app.tandemforactual.ui.generated.resources.retirement_spousal_starts_later
import app.tandemforactual.ui.generated.resources.retirement_spousal_title
import app.tandemforactual.ui.generated.resources.retirement_spousal_top_up
import app.tandemforactual.ui.generated.resources.retirement_spousal_unreduced
import org.jetbrains.compose.resources.pluralStringResource
import org.jetbrains.compose.resources.stringResource

/** The spouse's Social Security benefit as typed: whole dollars a month and an optional birth year. */
internal class SpouseDraft(
    saved: SpouseBenefit?,
) {
    var monthly by mutableStateOf(saved?.let { (it.monthlyMinor / HUNDREDTHS_PER_UNIT).toString() }.orEmpty())
    var birthYear by mutableStateOf(saved?.birthYear?.toString().orEmpty())

    val birthYearOrNull: Int? get() = birthYear.toIntOrNull()?.takeIf { it in 1900..2100 }

    fun toBenefit(): SpouseBenefit? =
        monthly
            .toLongOrNull()
            ?.takeIf {
                it > 0
            }?.let { SpouseBenefit(it * HUNDREDTHS_PER_UNIT, birthYearOrNull) }
}

/** A full retirement age in months as words: "67", or "66 and 10 months". */
@Composable
internal fun fullAgeText(months: Int): String =
    if (months % MONTHS_PER_YEAR == 0) {
        (months / MONTHS_PER_YEAR).toString()
    } else {
        stringResource(Res.string.retirement_spousal_age_months, months / MONTHS_PER_YEAR, months % MONTHS_PER_YEAR)
    }

/**
 * Asks a married person for their spouse's Social Security benefit and shows what they can expect at [startAge]: their own
 * benefit from [ownAmount], plus the spousal part that tops it up.
 */
@Composable
internal fun SpousalBenefitFields(
    draft: SpouseDraft,
    ownAmount: String,
    startAge: Int,
    birthYear: Int?,
    currency: String,
) {
    val palette = tandemPalette
    val number = KeyboardOptions(keyboardType = KeyboardType.Number)
    Text(
        stringResource(Res.string.retirement_spousal_title),
        color = palette.text,
        fontSize = TandemTypography.body,
        fontWeight = FontWeight.Medium,
    )
    Text(stringResource(Res.string.retirement_spousal_intro), color = palette.muted, fontSize = TandemTypography.label)
    TextFieldCard(
        stringResource(Res.string.retirement_spousal_spouse_monthly),
        draft.monthly,
        { draft.monthly = it.filter(Char::isDigit).take(7) },
        TextFieldOptions(placeholder = stringResource(Res.string.retirement_optional), keyboardOptions = number),
    )
    TextFieldCard(
        stringResource(Res.string.retirement_spousal_spouse_birth_year),
        draft.birthYear,
        { draft.birthYear = it.filter(Char::isDigit).take(YEAR_LENGTH) },
        TextFieldOptions(placeholder = stringResource(Res.string.retirement_optional), keyboardOptions = number),
    )
    draft.birthYearOrNull?.let { year ->
        Text(
            stringResource(Res.string.retirement_spousal_spouse_full_age, fullAgeText(SocialSecurity.fullAgeMonths(year))),
            color = palette.muted,
            fontSize = TandemTypography.label,
        )
    }
    val spouse = draft.toBenefit() ?: return
    val ownMinor = (ownAmount.toLongOrNull() ?: 0) * HUNDREDTHS_PER_UNIT
    val benefit = SocialSecurity.spousal(ownMinor, startAge, birthYear, spouse.monthlyMinor, spouse.birthYear)
    SpousalResult(benefit, currency)
    val spouseYear = spouse.birthYear
    if (benefit.waitsForSpouse && benefit.topUpMinor > 0 && spouseYear != null) {
        Text(
            stringResource(
                Res.string.retirement_spousal_starts_later,
                spouseYear + SocialSecurity.EARLIEST_AGE,
                benefit.topUpAge,
                planMoney(benefit.topUpMinor, currency),
                planMoney(benefit.totalMinor, currency),
            ),
            color = palette.text,
            fontSize = TandemTypography.label,
            style = tabularTextStyle,
        )
    }
    Text(stringResource(Res.string.retirement_spousal_file_note), color = palette.muted, fontSize = TandemTypography.label)
}

@Composable
private fun SpousalResult(
    benefit: SpousalBenefit,
    currency: String,
) {
    val palette = tandemPalette
    Column(
        Modifier.fillMaxWidth().semantics(mergeDescendants = true) {},
        verticalArrangement = Arrangement.spacedBy(TandemSpacing.small),
    ) {
        AmountLine(stringResource(Res.string.retirement_spousal_own), planMoney(benefit.ownMinor, currency))
        if (!benefit.waitsForSpouse) {
            AmountLine(stringResource(Res.string.retirement_spousal_top_up), planMoney(benefit.topUpMinor, currency))
        }
        AmountLine(
            stringResource(Res.string.retirement_spousal_expected, benefit.startAge),
            planMoney(benefit.atStartMinor, currency),
            FontWeight.Medium,
        )
        Text(spousalReasonText(benefit, currency), color = palette.muted, fontSize = TandemTypography.label)
    }
}

@Composable
private fun AmountLine(
    label: String,
    amount: String,
    weight: FontWeight = FontWeight.Normal,
) {
    val palette = tandemPalette
    LabelAndValue(value = {
        Text(amount, color = palette.text, fontSize = TandemTypography.body, fontWeight = weight, style = tabularTextStyle)
    }) {
        Text(label, color = palette.text, fontSize = TandemTypography.body, fontWeight = weight)
    }
}

/** Why the spousal part is what it is, naming half the spouse's benefit and the full retirement age. */
@Composable
internal fun spousalReasonText(
    benefit: SpousalBenefit,
    currency: String,
): String {
    val half = planMoney(benefit.halfSpouseMinor, currency)
    val fullAge = fullAgeText(benefit.fullAgeMonths)
    return when (benefit.reason) {
        SpousalReason.OWN_IS_LARGER -> {
            stringResource(Res.string.retirement_spousal_own_larger, half)
        }

        SpousalReason.REDUCED_EARLY -> {
            pluralStringResource(Res.plurals.retirement_spousal_reduced, benefit.monthsEarly, half, benefit.monthsEarly, fullAge)
        }

        SpousalReason.FULL_AT_FULL_AGE -> {
            stringResource(Res.string.retirement_spousal_unreduced, half)
        }

        SpousalReason.NO_CREDITS_AFTER_FULL_AGE -> {
            stringResource(Res.string.retirement_spousal_no_credits, fullAge, half)
        }
    }
}
