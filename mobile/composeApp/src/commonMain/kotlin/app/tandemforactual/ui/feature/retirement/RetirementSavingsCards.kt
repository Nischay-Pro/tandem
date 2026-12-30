@file:Suppress("ktlint:standard:function-naming")

package app.tandemforactual.ui.feature.retirement

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import app.tandemforactual.data.planning.AccountMovement
import app.tandemforactual.data.planning.RetirementCurrencies
import app.tandemforactual.data.planning.RetirementProfile
import app.tandemforactual.data.planning.RetirementProgress
import app.tandemforactual.data.planning.RetirementTargets
import app.tandemforactual.data.planning.SavingsMilestone
import app.tandemforactual.data.planning.SavingsRate
import app.tandemforactual.ui.core.BASIS_POINTS_PER_PERCENT
import app.tandemforactual.ui.core.HIDDEN_AMOUNT
import app.tandemforactual.ui.core.TENTHS_PER_UNIT
import app.tandemforactual.ui.core.format.budgetCurrencyCode
import app.tandemforactual.ui.core.format.budgetCurrencyConverter
import app.tandemforactual.ui.core.format.yearOf
import app.tandemforactual.ui.core.session.TandemMobileSession
import app.tandemforactual.ui.core.session.finishing
import app.tandemforactual.ui.core.session.planning.retirementTargets
import app.tandemforactual.ui.core.session.planning.saveRetirementTargets
import app.tandemforactual.ui.core.state.AppState
import app.tandemforactual.ui.core.state.LiveAccountSummary
import app.tandemforactual.ui.core.state.rememberBudgetFlag
import app.tandemforactual.ui.core.ui.ClosedWhenSubmitted
import app.tandemforactual.ui.core.ui.MissingRatesMessage
import app.tandemforactual.ui.core.ui.rememberSubmitOnce
import app.tandemforactual.ui.core.ui.submitting
import app.tandemforactual.ui.design.buttons.MIN_TOUCH_TARGET
import app.tandemforactual.ui.design.feedback.InlineMessage
import app.tandemforactual.ui.design.feedback.InlineMessageKind
import app.tandemforactual.ui.design.feedback.ProgressBar
import app.tandemforactual.ui.design.money.tabularTextStyle
import app.tandemforactual.ui.design.rows.SectionCard
import app.tandemforactual.ui.design.rows.SectionCardBody
import app.tandemforactual.ui.design.theme.TandemShapes
import app.tandemforactual.ui.design.theme.TandemSpacing
import app.tandemforactual.ui.design.theme.TandemTypography
import app.tandemforactual.ui.design.theme.tandemAlloFamily
import app.tandemforactual.ui.design.theme.tandemPalette
import app.tandemforactual.ui.generated.resources.Res
import app.tandemforactual.ui.generated.resources.retirement_milestone_hide
import app.tandemforactual.ui.generated.resources.retirement_milestone_multiple
import app.tandemforactual.ui.generated.resources.retirement_milestone_needs
import app.tandemforactual.ui.generated.resources.retirement_milestone_needs_birth_year
import app.tandemforactual.ui.generated.resources.retirement_milestone_needs_salary
import app.tandemforactual.ui.generated.resources.retirement_milestone_rule
import app.tandemforactual.ui.generated.resources.retirement_milestone_saved
import app.tandemforactual.ui.generated.resources.retirement_milestone_show
import app.tandemforactual.ui.generated.resources.retirement_milestone_target
import app.tandemforactual.ui.generated.resources.retirement_milestone_title
import app.tandemforactual.ui.generated.resources.retirement_outlook_edit
import app.tandemforactual.ui.generated.resources.retirement_rate_amounts
import app.tandemforactual.ui.generated.resources.retirement_rate_detail
import app.tandemforactual.ui.generated.resources.retirement_rate_needs_salary
import app.tandemforactual.ui.generated.resources.retirement_rate_of_salary
import app.tandemforactual.ui.generated.resources.retirement_rate_rule
import app.tandemforactual.ui.generated.resources.retirement_rate_target
import app.tandemforactual.ui.generated.resources.retirement_rate_title
import org.jetbrains.compose.resources.StringResource
import org.jetbrains.compose.resources.stringResource

private const val BASIS_POINTS_PER_TENTH_PERCENT = BASIS_POINTS_PER_PERCENT / TENTHS_PER_UNIT

private const val HUNDREDTHS_PER_TENTH = 10

/** A rate in basis points as people write it: 15%, 10.5% or 12.55%, with only the decimals it has. */
internal fun percentText(basisPoints: Int): String {
    val whole = basisPoints / BASIS_POINTS_PER_PERCENT
    val part = basisPoints % BASIS_POINTS_PER_PERCENT
    return when {
        part == 0 -> "$whole%"
        part % BASIS_POINTS_PER_TENTH_PERCENT == 0 -> "$whole.${part / BASIS_POINTS_PER_TENTH_PERCENT}%"
        else -> "$whole.${part.toString().padStart(2, '0')}%"
    }
}

/** A multiple in hundredths with one decimal, rounded: 245 is 2.5. */
internal fun multipleText(hundredths: Int): String =
    ((hundredths + HUNDREDTHS_PER_TENTH / 2) / HUNDREDTHS_PER_TENTH).let { "${it / TENTHS_PER_UNIT}.${it % TENTHS_PER_UNIT}" }

/** What the savings cards show, worked out from the plans, their accounts and the stored targets. */
internal class SavingsProgress(
    val rate: SavingsRate?,
    val milestone: SavingsMilestone?,
    val balanceMinor: Long,
    /** The currency the rate and savings by age are in. */
    val currency: String,
    /** The currency the salary entered with the targets is shown and typed in. */
    val targetsCurrency: String,
    val ageKnown: Boolean,
    val salaryKnown: Boolean,
    val missingRates: List<String>,
)

/**
 * The savings rate against its target and savings by age against the rule of thumb, with the sheet that edits the target and
 * salary. Both work from data on this device, so they show offline; edits follow the budget's read-only state.
 */
@Composable
internal fun RetirementSavingsCards(
    state: AppState,
    mobileSession: TandemMobileSession,
    liveAccounts: List<LiveAccountSummary>,
    profiles: List<RetirementProfile>,
    movements: Map<String, List<AccountMovement>>,
    today: String,
    onAddBirthYear: () -> Unit,
) {
    val budgetId = state.selectedBudgetId
    val stored by remember(budgetId) { mobileSession.planning.retirementTargets(budgetId) }.collectAsState(null)
    val targets = stored ?: return
    var editing by rememberBudgetFlag(state.selectedBudgetId, "retirement-targets")
    val submit = rememberSubmitOnce()
    ClosedWhenSubmitted(state, mobileSession, "retirement-targets") { editing = false }
    val progress = rememberSavingsProgress(state, mobileSession, liveAccounts, profiles, movements, today, targets)

    fun save(changed: RetirementTargets) =
        submit.attempt {
            val saved =
                state.submitting("retirement-targets") {
                    mobileSession.finishing(budgetId) { budget -> mobileSession.planning.saveRetirementTargets(budget, changed) }
                }
            if (saved) editing = false
        }
    SavingsRateCard(progress.rate, targets.targetSavingsRateBasisPoints, state.privacyModeEnabled) { editing = true }
    MissingRatesMessage(progress.missingRates)
    when {
        targets.hideMilestones -> {
            TextLink(stringResource(Res.string.retirement_milestone_show)) { save(targets.copy(hideMilestones = false)) }
        }

        progress.milestone != null -> {
            MilestoneCard(state, progress.milestone, progress.balanceMinor, progress.currency) { save(targets.copy(hideMilestones = true)) }
        }

        !progress.ageKnown || !progress.salaryKnown -> {
            MilestoneNeedsData(
                milestoneNeeds(progress.ageKnown, progress.salaryKnown),
                onAdd = {
                    if (progress.ageKnown) {
                        editing = true
                    } else {
                        onAddBirthYear()
                    }
                },
                onHide = { save(targets.copy(hideMilestones = true)) },
            )
        }
    }
    RetirementTargetsSheet(
        editing,
        targets,
        salarySettings(mobileSession.budgetDisplaySettings, progress.targetsCurrency, state.budgetCurrencyCode),
        progress.targetsCurrency,
        SaveState(!state.readOnlyMode, submit.running, state.selectedBudgetId),
        onDismiss = { editing = false },
        onSave = ::save,
    )
}

@Composable
private fun rememberSavingsProgress(
    state: AppState,
    mobileSession: TandemMobileSession,
    liveAccounts: List<LiveAccountSummary>,
    profiles: List<RetirementProfile>,
    movements: Map<String, List<AccountMovement>>,
    today: String,
    targets: RetirementTargets,
): SavingsProgress {
    val converter = mobileSession.budgetCurrencyConverter(state)
    val relief = mobileSession.planning.ukPensionRelief
    return remember(profiles, movements, targets, converter, liveAccounts, today, relief) {
        val budget = converter.budgetCurrency
        val accounts = converter.accountCurrencies
        val rates = converter.rates
        val lookup = RetirementCurrencies.salary(profiles, targets, budget, accounts, rates)
        val age = profiles.firstNotNullOfOrNull { it.ageIn(yearOf(today).toInt()) }
        val salary = lookup.salary
        val counted = salary?.let { RetirementCurrencies.countedMovements(profiles, movements, it.currency, budget, accounts, rates) }
        val rate = salary?.let { RetirementProgress.savingsRate(profiles, counted?.movements.orEmpty(), today, it, relief) }
        val currency = salary?.currency ?: budget
        val balances = liveAccounts.associate { it.id to (it.balanceMinor ?: 0L) }
        val balance = RetirementCurrencies.balanceIn(currency, profiles, balances, budget, accounts, rates)
        val missing = lookup.missingRates + counted?.missingRates.orEmpty() + balance.missingRates.takeIf { salary != null }.orEmpty()
        SavingsProgress(
            rate,
            RetirementProgress.milestone(age, balance.totalMinor, salary?.minor),
            balance.totalMinor,
            currency,
            RetirementCurrencies.targetsSalaryCurrency(targets, profiles, budget, accounts),
            age != null,
            salary != null,
            missing.sorted(),
        )
    }
}

/** This year's saving as a share of salary, with a bar toward the target; without a salary, a hint to add one. */
@Composable
internal fun SavingsRateCard(
    rate: SavingsRate?,
    targetBasisPoints: Int,
    hideAmounts: Boolean,
    onEdit: () -> Unit,
) {
    val palette = tandemPalette
    SectionCard(
        stringResource(Res.string.retirement_rate_title),
        stringResource(Res.string.retirement_rate_detail),
        action = stringResource(Res.string.retirement_outlook_edit),
        onClick = onEdit,
    ) {
        SectionCardBody {
            if (rate == null) {
                Text(
                    stringResource(Res.string.retirement_rate_needs_salary),
                    color = palette.accent,
                    fontSize = TandemTypography.compactBody,
                )
            } else {
                SavingsRateBody(rate, targetBasisPoints, hideAmounts)
            }
        }
    }
}

@Composable
private fun SavingsRateBody(
    rate: SavingsRate,
    targetBasisPoints: Int,
    hideAmounts: Boolean,
) {
    val palette = tandemPalette
    val reached = rate.basisPoints >= targetBasisPoints
    Row(verticalAlignment = Alignment.Bottom, horizontalArrangement = Arrangement.spacedBy(TandemSpacing.small)) {
        Column(Modifier.weight(1f)) {
            Text(
                percentText(rate.basisPoints),
                color = palette.text,
                fontSize = TandemTypography.heroTitle,
                fontWeight = FontWeight.SemiBold,
                fontFamily = tandemAlloFamily(),
            )
            Text(stringResource(Res.string.retirement_rate_of_salary), color = palette.muted, fontSize = TandemTypography.label)
        }
        Text(
            stringResource(Res.string.retirement_rate_target, percentText(targetBasisPoints)),
            color = palette.muted,
            fontSize = TandemTypography.body,
            fontWeight = FontWeight.Medium,
        )
    }
    ProgressBar(rate.basisPoints.toFloat() / targetBasisPoints.coerceAtLeast(1), if (reached) palette.positive else palette.accent)

    fun money(minor: Long) = if (hideAmounts) HIDDEN_AMOUNT else planMoney(minor, rate.currency)
    Text(
        stringResource(Res.string.retirement_rate_amounts, money(rate.ownMinor), money(rate.employerMinor), money(rate.salaryMinor)),
        color = palette.muted,
        fontSize = TandemTypography.caption,
        style = tabularTextStyle,
    )
    InlineMessage(stringResource(Res.string.retirement_rate_rule), InlineMessageKind.INFO)
}

/** Savings as a multiple of salary, with a bar toward the rule-of-thumb multiple for the person's age. */
@Composable
internal fun MilestoneCard(
    state: AppState,
    milestone: SavingsMilestone,
    balanceMinor: Long,
    currency: String,
    onHide: () -> Unit,
) {
    val palette = tandemPalette
    val reached = milestone.multipleHundredths >= milestone.targetHundredths
    SectionCard(stringResource(Res.string.retirement_milestone_title)) {
        SectionCardBody {
            Row(verticalAlignment = Alignment.Bottom, horizontalArrangement = Arrangement.spacedBy(TandemSpacing.small)) {
                Text(
                    stringResource(Res.string.retirement_milestone_multiple, multipleText(milestone.multipleHundredths)),
                    Modifier.weight(1f),
                    color = palette.text,
                    fontSize = TandemTypography.sectionTitle,
                    fontWeight = FontWeight.SemiBold,
                )
                Text(
                    stringResource(Res.string.retirement_milestone_target, multipleText(milestone.targetHundredths), milestone.age),
                    color = palette.muted,
                    fontSize = TandemTypography.body,
                    fontWeight = FontWeight.Medium,
                )
            }
            ProgressBar(
                milestone.multipleHundredths.toFloat() / milestone.targetHundredths.coerceAtLeast(1),
                if (reached) palette.positive else palette.accent,
            )
            Text(
                stringResource(
                    Res.string.retirement_milestone_saved,
                    if (state.privacyModeEnabled) HIDDEN_AMOUNT else planMoney(balanceMinor, currency),
                ),
                color = palette.muted,
                fontSize = TandemTypography.caption,
                style = tabularTextStyle,
            )
            InlineMessage(stringResource(Res.string.retirement_milestone_rule), InlineMessageKind.INFO)
            TextLink(stringResource(Res.string.retirement_milestone_hide), onHide)
        }
    }
}

/** Asks only for what savings by age still lacks. */
internal fun milestoneNeeds(
    ageKnown: Boolean,
    salaryKnown: Boolean,
): StringResource =
    when {
        ageKnown -> Res.string.retirement_milestone_needs_salary
        salaryKnown -> Res.string.retirement_milestone_needs_birth_year
        else -> Res.string.retirement_milestone_needs
    }

@Composable
private fun MilestoneNeedsData(
    needs: StringResource,
    onAdd: () -> Unit,
    onHide: () -> Unit,
) {
    SectionCard(stringResource(Res.string.retirement_milestone_title)) {
        SectionCardBody {
            TextLink(stringResource(needs), onAdd)
            TextLink(stringResource(Res.string.retirement_milestone_hide), onHide)
        }
    }
}

@Composable
private fun TextLink(
    text: String,
    onClick: () -> Unit,
) {
    Box(
        Modifier
            .fillMaxWidth()
            .heightIn(min = MIN_TOUCH_TARGET)
            .clip(RoundedCornerShape(TandemShapes.control))
            .clickable(role = Role.Button, onClick = onClick),
        contentAlignment = Alignment.CenterStart,
    ) {
        Text(text, color = tandemPalette.accent, fontSize = TandemTypography.compactBody, fontWeight = FontWeight.Medium)
    }
}
