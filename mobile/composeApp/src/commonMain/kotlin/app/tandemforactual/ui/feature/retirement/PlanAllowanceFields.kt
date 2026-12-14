@file:Suppress("ktlint:standard:function-naming")

package app.tandemforactual.ui.feature.retirement

import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import app.tandemforactual.data.planning.RetirementProfile
import app.tandemforactual.data.planning.RoomStart
import app.tandemforactual.data.planning.SuperBalance
import app.tandemforactual.data.planning.SuperYear
import app.tandemforactual.data.planning.UkAllowanceInputs
import app.tandemforactual.data.regions.au.retirement.superannuation.AuSuper
import app.tandemforactual.data.regions.uk.retirement.pension.UkPension
import app.tandemforactual.data.regions.uk.retirement.sipp.Sipp
import app.tandemforactual.ui.core.HUNDREDTHS_PER_UNIT
import app.tandemforactual.ui.core.MAX_WHOLE_AMOUNT_DIGITS
import app.tandemforactual.ui.core.format.resolve
import app.tandemforactual.ui.design.feedback.InlineMessage
import app.tandemforactual.ui.design.feedback.InlineMessageKind
import app.tandemforactual.ui.design.inputs.FilterPills
import app.tandemforactual.ui.design.money.tabularTextStyle
import app.tandemforactual.ui.design.templates.TextFieldCard
import app.tandemforactual.ui.design.templates.TextFieldOptions
import app.tandemforactual.ui.design.theme.TandemTypography
import app.tandemforactual.ui.design.theme.tandemPalette
import app.tandemforactual.ui.generated.resources.Res
import app.tandemforactual.ui.generated.resources.retirement_limits_au_balance
import app.tandemforactual.ui.generated.resources.retirement_limits_au_balance_note
import app.tandemforactual.ui.generated.resources.retirement_limits_au_carried
import app.tandemforactual.ui.generated.resources.retirement_limits_au_deduction
import app.tandemforactual.ui.generated.resources.retirement_limits_au_deduction_note
import app.tandemforactual.ui.generated.resources.retirement_limits_au_note
import app.tandemforactual.ui.generated.resources.retirement_limits_uk_adjusted
import app.tandemforactual.ui.generated.resources.retirement_limits_uk_mpaa
import app.tandemforactual.ui.generated.resources.retirement_limits_uk_mpaa_applies
import app.tandemforactual.ui.generated.resources.retirement_limits_uk_mpaa_none
import app.tandemforactual.ui.generated.resources.retirement_limits_uk_net_pay
import app.tandemforactual.ui.generated.resources.retirement_limits_uk_note
import app.tandemforactual.ui.generated.resources.retirement_limits_uk_relief
import app.tandemforactual.ui.generated.resources.retirement_limits_uk_relief_at_source
import app.tandemforactual.ui.generated.resources.retirement_limits_uk_result
import app.tandemforactual.ui.generated.resources.retirement_limits_uk_threshold
import app.tandemforactual.ui.generated.resources.retirement_optional
import org.jetbrains.compose.resources.stringResource

private const val MAX_BALANCE_DIGITS = 10

private fun Long?.wholeUnits(): String = this?.let { (it / HUNDREDTHS_PER_UNIT).toString() }.orEmpty()

private fun String.minorUnits(): Long? = toLongOrNull()?.times(HUNDREDTHS_PER_UNIT)

/**
 * What's typed for a UK annual allowance, and an Australian carried-forward concessional cap, total super balance and
 * deduction claims for last and this financial year. [today] sets the tax and financial years they're for.
 */
internal class AllowanceDrafts(
    profiles: List<RetirementProfile>,
    today: String,
) {
    val uk = profiles.firstOrNull { it.planId == UkPension.id } ?: profiles.firstOrNull { it.planId == Sipp.id }
    val ukYear = UkPension.planYear(today)
    val superProfile = profiles.firstOrNull { it.planId == AuSuper.id }
    val superYear = AuSuper.planYear(today)
    val hasSuper = profiles.any { SuperBalance.isSuper(it.planId) }
    private val ukSaved = uk?.ukAllowance
    private val ukThisYear = ukSaved?.takeIf { it.year == ukYear }

    var threshold by mutableStateOf(ukThisYear?.thresholdIncomeMinor.wholeUnits())
    var adjusted by mutableStateOf(ukThisYear?.adjustedIncomeMinor.wholeUnits())
    var mpaa by mutableStateOf(ukSaved?.mpaaFrom != null)
    var reliefAtSource by mutableStateOf(ukSaved?.reliefAtSource == true)
    var carried by mutableStateOf(
        superProfile
            ?.roomStart
            ?.takeIf { it.year == superYear }
            ?.amountMinor
            .wholeUnits(),
    )
    var balance by mutableStateOf(
        profiles
            .filter { SuperBalance.isSuper(it.planId) }
            .firstNotNullOfOrNull { profile -> profile.superBalance?.takeIf { it.year == superYear } }
            ?.amountMinor
            .wholeUnits(),
    )

    /** The financial years a deduction claim can be entered for: last year, whose notices are usually lodged now, and this one. */
    val claimYears = listOf(superYear - 1, superYear)

    /** The deduction claim typed for each of [claimYears], in whole dollars. */
    val deductions = mutableStateMapOf<Int, String>().apply { claimYears.forEach { put(it, SuperYear.claim(it, profiles).wholeUnits()) } }

    fun ukInputs(): UkAllowanceInputs =
        UkAllowanceInputs(
            ukYear,
            threshold.minorUnits(),
            adjusted.minorUnits(),
            if (mpaa) ukSaved?.mpaaFrom ?: ukYear else null,
            reliefAtSource,
        )

    /** [profile] with what's typed here, when it's the profile the figures belong to. */
    fun applyTo(profile: RetirementProfile): RetirementProfile = withBalance(withAllowance(profile))

    /** A super [profile] with the balance and deduction claims typed here, keeping ones entered for other years. */
    private fun withBalance(profile: RetirementProfile): RetirementProfile {
        if (!SuperBalance.isSuper(profile.planId)) return profile
        val typed = claimYears.mapNotNull { year -> deductions[year]?.minorUnits()?.let { year to it } }
        return profile.copy(
            superBalance = balance.minorUnits()?.let { RoomStart(superYear, it) } ?: profile.superBalance?.takeIf { it.year != superYear },
            deductionClaims = profile.deductionClaims - claimYears.toSet() + typed,
        )
    }

    private fun withAllowance(profile: RetirementProfile): RetirementProfile =
        when (profile.planId) {
            uk?.planId -> {
                profile.copy(ukAllowance = ukInputs().takeIf { ukSaved != null || it != UkAllowanceInputs(ukYear) })
            }

            superProfile?.planId -> {
                val start = carried.minorUnits()?.let { RoomStart(superYear, it) }
                profile.copy(roomStart = start ?: profile.roomStart?.takeIf { it.year != superYear })
            }

            else -> {
                profile
            }
        }
}

private val pounds = TextFieldOptions(placeholder = "0", keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number))

/** Threshold and adjusted income for the taper, whether the MPAA applies, and how the workplace pension gives relief. */
@Composable
internal fun UkAllowanceFields(drafts: AllowanceDrafts) {
    val palette = tandemPalette
    val label = planYearLabel(UkPension, drafts.ukYear).resolve()
    TextFieldCard(
        stringResource(Res.string.retirement_limits_uk_threshold, label),
        drafts.threshold,
        { drafts.threshold = it.filter(Char::isDigit).take(MAX_WHOLE_AMOUNT_DIGITS) },
        pounds.copy(placeholder = stringResource(Res.string.retirement_optional)),
    )
    TextFieldCard(
        stringResource(Res.string.retirement_limits_uk_adjusted, label),
        drafts.adjusted,
        { drafts.adjusted = it.filter(Char::isDigit).take(MAX_WHOLE_AMOUNT_DIGITS) },
        pounds.copy(placeholder = stringResource(Res.string.retirement_optional)),
    )
    Text(stringResource(Res.string.retirement_limits_uk_mpaa), color = palette.muted, fontSize = TandemTypography.label)
    FilterPills(
        listOf(
            false to stringResource(Res.string.retirement_limits_uk_mpaa_none),
            true to stringResource(Res.string.retirement_limits_uk_mpaa_applies),
        ),
        drafts.mpaa,
        { drafts.mpaa = it },
    )
    Text(stringResource(Res.string.retirement_limits_uk_relief), color = palette.muted, fontSize = TandemTypography.label)
    FilterPills(
        listOf(
            false to stringResource(Res.string.retirement_limits_uk_net_pay),
            true to stringResource(Res.string.retirement_limits_uk_relief_at_source),
        ),
        drafts.reliefAtSource,
        { drafts.reliefAtSource = it },
    )
    val allowance = planMoney(drafts.ukInputs().allowance(drafts.ukYear), UkPension.currency)
    Text(
        stringResource(Res.string.retirement_limits_uk_result, label, allowance),
        color = palette.text,
        fontSize = TandemTypography.cardTitle,
        fontWeight = FontWeight.SemiBold,
        style = tabularTextStyle,
    )
    val taper = UkPension.tapers.last()
    Text(
        stringResource(
            Res.string.retirement_limits_uk_note,
            planMoney(taper.thresholdIncomeMinor, UkPension.currency),
            planMoney(taper.adjustedIncomeMinor, UkPension.currency),
            planMoney(UkPension.moneyPurchaseAllowance(drafts.ukYear), UkPension.currency),
        ),
        color = palette.muted,
        fontSize = TandemTypography.label,
        style = tabularTextStyle,
    )
}

/** Unused concessional cap carried forward into this financial year, as myGov shows it. */
@Composable
internal fun SuperCarryForwardField(drafts: AllowanceDrafts) {
    TextFieldCard(
        stringResource(Res.string.retirement_limits_au_carried, planYearLabel(AuSuper, drafts.superYear).resolve()),
        drafts.carried,
        { drafts.carried = it.filter(Char::isDigit).take(MAX_WHOLE_AMOUNT_DIGITS) },
        pounds,
    )
    InlineMessage(stringResource(Res.string.retirement_limits_au_note), InlineMessageKind.INFO)
}

/** Personal super contributions claimed as a tax deduction for last and this financial year, which count as concessional. */
@Composable
internal fun SuperDeductionFields(drafts: AllowanceDrafts) {
    drafts.claimYears.forEach { year ->
        TextFieldCard(
            stringResource(Res.string.retirement_limits_au_deduction, planYearLabel(AuSuper, year).resolve()),
            drafts.deductions[year].orEmpty(),
            { drafts.deductions[year] = it.filter(Char::isDigit).take(MAX_WHOLE_AMOUNT_DIGITS) },
            pounds.copy(placeholder = stringResource(Res.string.retirement_optional)),
        )
    }
    InlineMessage(stringResource(Res.string.retirement_limits_au_deduction_note), InlineMessageKind.INFO)
}

/** The total super balance on the 30 June before this financial year, used over the linked accounts' balance. */
@Composable
internal fun SuperBalanceField(drafts: AllowanceDrafts) {
    TextFieldCard(
        stringResource(Res.string.retirement_limits_au_balance, drafts.superYear),
        drafts.balance,
        { drafts.balance = it.filter(Char::isDigit).take(MAX_BALANCE_DIGITS) },
        pounds.copy(placeholder = stringResource(Res.string.retirement_optional)),
    )
    InlineMessage(stringResource(Res.string.retirement_limits_au_balance_note), InlineMessageKind.INFO)
}
