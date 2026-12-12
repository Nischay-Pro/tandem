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
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import app.tandemforactual.data.planning.AccountMovement
import app.tandemforactual.data.planning.RetirementProfile
import app.tandemforactual.data.planning.RetirementProgress
import app.tandemforactual.data.planning.RetirementTargets
import app.tandemforactual.data.planning.SavingsMilestone
import app.tandemforactual.data.planning.SavingsRate
import app.tandemforactual.data.planning.convertMinor
import app.tandemforactual.data.planning.movementsIn
import app.tandemforactual.data.planning.rateBetween
import app.tandemforactual.data.regions.global.retirement.RetirementPlans
import app.tandemforactual.ui.core.format.budgetCurrencyConverter
import app.tandemforactual.ui.core.session.TandemMobileSession
import app.tandemforactual.ui.core.session.planning.retirementTargets
import app.tandemforactual.ui.core.session.planning.saveRetirementTargets
import app.tandemforactual.ui.core.state.AppState
import app.tandemforactual.ui.core.state.HIDDEN_AMOUNT
import app.tandemforactual.ui.core.state.LiveAccountSummary
import app.tandemforactual.ui.core.state.maskedCurrency
import app.tandemforactual.ui.core.ui.MissingRatesMessage
import app.tandemforactual.ui.core.ui.rememberSubmitOnce
import app.tandemforactual.ui.design.buttons.MIN_TOUCH_TARGET
import app.tandemforactual.ui.design.feedback.ProgressBar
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
import org.jetbrains.compose.resources.stringResource

/** A rate in basis points as people write it: 15%, or 10.5% with one decimal when it isn't whole. */
internal fun percentText(basisPoints: Int): String =
    if (basisPoints % 100 == 0) "${basisPoints / 100}%" else "${basisPoints / 100}.${basisPoints % 100 / 10}%"

/** A multiple in hundredths with one decimal, rounded: 245 is 2.5. */
internal fun multipleText(hundredths: Int): String = ((hundredths + 5) / 10).let { "${it / 10}.${it % 10}" }

/** What the savings cards show, worked out from the plans, their accounts and the stored targets. */
internal class SavingsProgress(
    val rate: SavingsRate?,
    val milestone: SavingsMilestone?,
    val balanceMinor: Long,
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
    var editing by remember { mutableStateOf(false) }
    val submit = rememberSubmitOnce()
    val progress = rememberSavingsProgress(state, mobileSession, liveAccounts, profiles, movements, today, targets)

    fun save(changed: RetirementTargets) =
        submit.attempt { if (mobileSession.planning.saveRetirementTargets(budgetId, changed)) editing = false }
    SavingsRateCard(progress.rate, targets.targetSavingsRateBasisPoints, state.privacyModeEnabled) { editing = true }
    MissingRatesMessage(progress.missingRates)
    when {
        targets.hideMilestones -> {
            TextLink(stringResource(Res.string.retirement_milestone_show)) { save(targets.copy(hideMilestones = false)) }
        }

        progress.milestone != null -> {
            MilestoneCard(state, progress.milestone, progress.balanceMinor) { save(targets.copy(hideMilestones = true)) }
        }

        !progress.ageKnown || !progress.salaryKnown -> {
            MilestoneNeedsData(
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
        mobileSession.budgetDisplaySettings,
        SaveState(!state.readOnlyMode, submit.running),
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
    val balance = rememberOutlookMoney(state, mobileSession, liveAccounts, profiles).savingsMinor
    val relief = mobileSession.planning.ukPensionRelief
    return remember(profiles, movements, targets, converter, balance, today, relief) {
        val salary = RetirementProgress.salary(profiles, targets, converter.budgetCurrency)
        val salaryInBudget =
            salary?.let {
                if (it.currency == converter.budgetCurrency) {
                    it.minor
                } else {
                    rateBetween(it.currency, converter.budgetCurrency, converter.rates)?.let { rate -> convertMinor(it.minor, rate) }
                }
            }
        val age = profiles.firstNotNullOfOrNull { it.ageIn(today.take(4).toInt()) }
        val rate =
            salary?.let {
                val counted =
                    profiles
                        .filter { profile -> RetirementPlans.byId(profile.planId)?.currencyIn(converter.budgetCurrency) == it.currency }
                        .flatMap { profile -> profile.accountIds }
                        .toSet()
                val converted =
                    movementsIn(
                        it.currency,
                        movements.filterKeys(counted::contains),
                        converter.accountCurrencies,
                        converter.budgetCurrency,
                        converter.rates,
                    )
                RetirementProgress.savingsRate(profiles, converted.movements, today, it, relief) to converted.missingRates.sorted()
            }
        SavingsProgress(
            rate?.first,
            RetirementProgress.milestone(age, balance, salaryInBudget),
            balance,
            age != null,
            salaryInBudget != null,
            rate?.second.orEmpty(),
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
    )
    Text(stringResource(Res.string.retirement_rate_rule), color = palette.muted, fontSize = TandemTypography.caption)
}

/** Savings as a multiple of salary, with a bar toward the rule-of-thumb multiple for the person's age. */
@Composable
internal fun MilestoneCard(
    state: AppState,
    milestone: SavingsMilestone,
    balanceMinor: Long,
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
                stringResource(Res.string.retirement_milestone_saved, state.maskedCurrency(balanceMinor)),
                color = palette.muted,
                fontSize = TandemTypography.caption,
            )
            Text(stringResource(Res.string.retirement_milestone_rule), color = palette.muted, fontSize = TandemTypography.caption)
            TextLink(stringResource(Res.string.retirement_milestone_hide), onHide)
        }
    }
}

@Composable
private fun MilestoneNeedsData(
    onAdd: () -> Unit,
    onHide: () -> Unit,
) {
    SectionCard(stringResource(Res.string.retirement_milestone_title)) {
        SectionCardBody {
            TextLink(stringResource(Res.string.retirement_milestone_needs), onAdd)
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
