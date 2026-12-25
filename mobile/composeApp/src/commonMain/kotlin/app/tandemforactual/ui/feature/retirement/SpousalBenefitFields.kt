@file:Suppress("ktlint:standard:function-naming")

package app.tandemforactual.ui.feature.retirement

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import app.tandemforactual.data.regions.us.pension.SocialSecurity
import app.tandemforactual.data.regions.us.pension.SpousalBenefit
import app.tandemforactual.data.regions.us.pension.SpousalReason
import app.tandemforactual.ui.core.EARLIEST_TYPED_YEAR
import app.tandemforactual.ui.core.LATEST_TYPED_YEAR
import app.tandemforactual.ui.core.MAX_MONTHLY_WHOLE_UNITS
import app.tandemforactual.ui.core.MONTHS_PER_YEAR
import app.tandemforactual.ui.core.YEAR_LENGTH
import app.tandemforactual.ui.core.format.toHundredths
import app.tandemforactual.ui.design.feedback.InlineMessage
import app.tandemforactual.ui.design.feedback.InlineMessageKind
import app.tandemforactual.ui.design.money.tabularTextStyle
import app.tandemforactual.ui.design.rows.LabelAndValue
import app.tandemforactual.ui.design.templates.FormNumberField
import app.tandemforactual.ui.design.templates.planMoneySpec
import app.tandemforactual.ui.design.templates.wholeSpec
import app.tandemforactual.ui.design.theme.TandemSpacing
import app.tandemforactual.ui.design.theme.TandemTypography
import app.tandemforactual.ui.design.theme.tandemPalette
import app.tandemforactual.ui.generated.resources.Res
import app.tandemforactual.ui.generated.resources.retirement_optional
import app.tandemforactual.ui.generated.resources.retirement_setup_birth_year_range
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
    ownAmount: String?,
    startAge: Int,
    birthYear: Int?,
    currency: String,
) {
    val palette = tandemPalette
    Text(
        stringResource(Res.string.retirement_spousal_title),
        color = palette.text,
        fontSize = TandemTypography.body,
        fontWeight = FontWeight.Medium,
    )
    InlineMessage(stringResource(Res.string.retirement_spousal_intro), InlineMessageKind.INFO)
    FormNumberField(
        "spousal.monthly",
        stringResource(Res.string.retirement_spousal_spouse_monthly),
        planMoneySpec(MAX_MONTHLY_WHOLE_UNITS),
        draft.monthly,
        { draft.monthly = it },
        placeholder = stringResource(Res.string.retirement_optional),
    )
    FormNumberField(
        "spousal.birthYear",
        stringResource(Res.string.retirement_spousal_spouse_birth_year),
        wholeSpec(YEAR_LENGTH),
        draft.birthYear,
        { draft.birthYear = it },
        placeholder = stringResource(Res.string.retirement_optional),
        error =
            if (draft.birthYearOutOfRange) {
                stringResource(Res.string.retirement_setup_birth_year_range, EARLIEST_TYPED_YEAR, LATEST_TYPED_YEAR)
            } else {
                null
            },
    )
    draft.birthYearOrNull?.let { year ->
        Text(
            stringResource(Res.string.retirement_spousal_spouse_full_age, fullAgeText(SocialSecurity.fullAgeMonths(year))),
            color = palette.muted,
            fontSize = TandemTypography.label,
        )
    }
    val spouse = draft.toBenefit() ?: return
    val ownMinor = ownAmount.toHundredths() ?: 0L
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
    InlineMessage(stringResource(Res.string.retirement_spousal_file_note), InlineMessageKind.INFO)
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
