@file:Suppress("ktlint:standard:function-naming")

package app.tandemforactual.ui.feature.retirement

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import app.tandemforactual.data.planning.PensionEstimate
import app.tandemforactual.data.planning.SpouseBenefit
import app.tandemforactual.data.regions.Region
import app.tandemforactual.data.regions.global.pension.PublicPension
import app.tandemforactual.data.regions.global.pension.PublicPensions
import app.tandemforactual.data.regions.us.pension.SocialSecurity
import app.tandemforactual.ui.core.HIDDEN_AMOUNT
import app.tandemforactual.ui.core.MAX_MONTHLY_WHOLE_UNITS
import app.tandemforactual.ui.core.MAX_SHORT_NUMBER_DIGITS
import app.tandemforactual.ui.core.format.hundredthsText
import app.tandemforactual.ui.core.format.numberSeparators
import app.tandemforactual.ui.core.format.platformTodayIsoDate
import app.tandemforactual.ui.core.format.toHundredths
import app.tandemforactual.ui.core.session.TandemMobileSession
import app.tandemforactual.ui.core.session.finishing
import app.tandemforactual.ui.core.state.AppNavigation
import app.tandemforactual.ui.core.state.AppState
import app.tandemforactual.ui.core.ui.rememberSubmitOnce
import app.tandemforactual.ui.design.buttons.TandemActionButton
import app.tandemforactual.ui.design.buttons.TandemActionButtonTone
import app.tandemforactual.ui.design.cards.SurfaceCard
import app.tandemforactual.ui.design.feedback.InlineMessage
import app.tandemforactual.ui.design.feedback.InlineMessageKind
import app.tandemforactual.ui.design.inputs.WrappingFilterPills
import app.tandemforactual.ui.design.rows.DividerLine
import app.tandemforactual.ui.design.rows.ListRow
import app.tandemforactual.ui.design.rows.RowLeading
import app.tandemforactual.ui.design.rows.SectionCard
import app.tandemforactual.ui.design.templates.FormNumberField
import app.tandemforactual.ui.design.templates.NumberKeypadPage
import app.tandemforactual.ui.design.templates.PageColumn
import app.tandemforactual.ui.design.templates.planMoneySpec
import app.tandemforactual.ui.design.templates.wholeSpec
import app.tandemforactual.ui.design.theme.TandemSpacing
import app.tandemforactual.ui.design.theme.TandemTypography
import app.tandemforactual.ui.design.theme.tandemPalette
import app.tandemforactual.ui.generated.resources.Res
import app.tandemforactual.ui.generated.resources.retirement_optional
import app.tandemforactual.ui.generated.resources.retirement_pensions_a_month
import app.tandemforactual.ui.generated.resources.retirement_pensions_add
import app.tandemforactual.ui.generated.resources.retirement_pensions_age_range
import app.tandemforactual.ui.generated.resources.retirement_pensions_find_in
import app.tandemforactual.ui.generated.resources.retirement_pensions_from_age
import app.tandemforactual.ui.generated.resources.retirement_pensions_from_age_spousal
import app.tandemforactual.ui.generated.resources.retirement_pensions_intro
import app.tandemforactual.ui.generated.resources.retirement_pensions_monthly
import app.tandemforactual.ui.generated.resources.retirement_pensions_monthly_at
import app.tandemforactual.ui.generated.resources.retirement_pensions_needs_age
import app.tandemforactual.ui.generated.resources.retirement_pensions_save
import app.tandemforactual.ui.generated.resources.retirement_pensions_start_age
import app.tandemforactual.ui.generated.resources.retirement_pensions_start_at
import app.tandemforactual.ui.generated.resources.route_public_pensions
import com.composables.icons.lucide.Landmark
import com.composables.icons.lucide.Lucide
import org.jetbrains.compose.resources.stringResource

@Composable
private fun PensionsIntro() {
    RetirementBetaNotice()
    InlineMessage(stringResource(Res.string.retirement_pensions_intro), InlineMessageKind.INFO)
}

/** Monthly estimates for the public pensions where you've lived, as income to expect rather than money you hold. */
@Composable
internal fun PublicPensionsScreen(
    state: AppState,
    navigation: AppNavigation,
    mobileSession: TandemMobileSession,
) {
    val submit = rememberSubmitOnce()
    val saved = mobileSession.planning.pensionEstimates.associateBy { it.pensionId }
    val regions =
        mobileSession.planning.settings.regions
            .mapNotNull { code -> Region.entries.firstOrNull { it.name == code } }
    val pensions = PublicPensions.forRegions(regions).ifEmpty { PublicPensions.all }
    val drafts = remember { PensionDrafts(saved) }
    val birthYear = mobileSession.planning.retirementProfiles.firstNotNullOfOrNull { it.birthYear }
    val today = platformTodayIsoDate()
    val spousal = SocialSecurity.canClaimSpousal(mobileSession.planning.maritalStatus) && pensions.any { it.id == SocialSecurity.ID }
    val spouse = remember { SpouseDraft(mobileSession.planning.spouseBenefit) }
    NumberKeypadPage(state.budgetDisplaySettings.numberSeparators()) { keypad ->
        PageColumn(verticalSpacing = TandemSpacing.large) {
            PensionsIntro()
            pensions.forEach { pension ->
                val onAmountChange: (String?) -> Unit = { drafts.setAmount(pension, it) }
                val age = drafts.age(pension, birthYear)
                PensionCard(
                    pension,
                    pension.startAgesFor(birthYear),
                    drafts.amount(pension),
                    onAmountChange,
                    age,
                    { drafts.setAge(pension, it) },
                ) {
                    PensionHelp(pension, today, birthYear, onAmountChange)
                    if (spousal && pension.id == SocialSecurity.ID && age != null) {
                        SpousalBenefitFields(spouse, drafts.amount(pension), age, birthYear, pension.currency)
                    }
                }
            }
            TandemActionButton(
                stringResource(Res.string.retirement_pensions_save),
                TandemActionButtonTone.PRIMARY,
                Modifier.fillMaxWidth(),
                enabled = !state.readOnlyMode && !drafts.anyBlocksSave(pensions, birthYear) && !(spousal && spouse.birthYearInvalid),
                loading = submit.running,
            ) {
                if (!keypad.commit()) return@TandemActionButton
                val spouseBenefit = spouse.toBenefit().takeIf { spousal }
                val changed =
                    pensions
                        .associate { pension -> pension.id to drafts.estimate(pension, birthYear, spouseBenefit) }
                        .filter { (id, estimate) -> estimate != saved[id] }
                submit.attempt {
                    val budgetId = state.selectedBudgetId
                    val saved =
                        mobileSession.finishing(budgetId) { budget ->
                            mobileSession.planning.savePensionEstimates(budget, changed) &&
                                (!spousal || mobileSession.planning.saveSpouseBenefit(budget, spouseBenefit))
                        }
                    if (saved) navigation.back()
                }
            }
        }
    }
}

/** The typed monthly amounts and chosen start ages, by pension id. */
private class PensionDrafts(
    saved: Map<String, PensionEstimate>,
) {
    val amounts =
        mutableStateMapOf<String, String>().apply {
            saved.forEach { (id, e) ->
                if (e.monthlyMinor > 0) put(id, e.monthlyMinor.hundredthsText())
            }
        }
    private val ages = mutableStateMapOf<String, Int>().apply { saved.forEach { (id, e) -> put(id, e.startAge) } }

    fun amount(pension: PublicPension): String? = amounts[pension.id]

    fun setAmount(
        pension: PublicPension,
        text: String?,
    ) {
        if (text == null) amounts.remove(pension.id) else amounts[pension.id] = text
    }

    fun age(
        pension: PublicPension,
        birthYear: Int?,
    ): Int? = ages[pension.id] ?: defaultStartAge(pension, birthYear)

    fun setAge(
        pension: PublicPension,
        age: Int?,
    ) {
        ages.remove(pension.id)
        if (age != null) ages[pension.id] = age
    }

    fun anyBlocksSave(
        pensions: List<PublicPension>,
        birthYear: Int?,
    ): Boolean = pensions.any { blocksSave(it, amount(it), age(it, birthYear)) }

    fun estimate(
        pension: PublicPension,
        birthYear: Int?,
        spouseBenefit: SpouseBenefit?,
    ): PensionEstimate? {
        val typed = amounts[pension.id].toHundredths()?.takeIf { it > 0 }
        val monthly = typed ?: 0L.takeIf { pension.id == SocialSecurity.ID && spouseBenefit != null }
        val age = age(pension, birthYear)
        return monthly?.let { m -> age?.let { PensionEstimate(pension.id, m, it) } }
    }
}

@Composable
private fun PensionCard(
    pension: PublicPension,
    startAges: List<Int>,
    amount: String?,
    onAmountChange: (String?) -> Unit,
    age: Int?,
    onAgeChange: (Int?) -> Unit,
    help: @Composable () -> Unit,
) {
    val palette = tandemPalette
    SectionCard(pension.displayName, stringResource(pension.descriptionResource)) {
        Column(Modifier.padding(TandemSpacing.large), verticalArrangement = Arrangement.spacedBy(TandemSpacing.medium)) {
            if (startAges.size > 1) {
                val options = startAges.map { it to stringResource(Res.string.retirement_pensions_start_at, it) }
                WrappingFilterPills(options, age ?: startAges.first(), { onAgeChange(it) })
            }
            if (startAges.isEmpty()) {
                FormNumberField(
                    "pension.${pension.id}.age",
                    stringResource(Res.string.retirement_pensions_start_age),
                    wholeSpec(MAX_SHORT_NUMBER_DIGITS),
                    age?.toString(),
                    { onAgeChange(it?.toIntOrNull()) },
                )
                when {
                    needsStartAge(amount, age) -> {
                        InlineMessage(stringResource(Res.string.retirement_pensions_needs_age))
                    }

                    age != null && !pension.acceptsStartAge(age) -> {
                        InlineMessage(
                            stringResource(
                                Res.string.retirement_pensions_age_range,
                                PublicPension.MIN_ENTERED_START_AGE,
                                PublicPension.MAX_ENTERED_START_AGE,
                            ),
                        )
                    }
                }
            }
            FormNumberField(
                "pension.${pension.id}.monthly",
                if (age == null) {
                    stringResource(Res.string.retirement_pensions_monthly)
                } else {
                    stringResource(Res.string.retirement_pensions_monthly_at, age)
                },
                planMoneySpec(MAX_MONTHLY_WHOLE_UNITS),
                amount,
                onAmountChange,
                placeholder = stringResource(Res.string.retirement_optional),
            )
            help()
            Text(
                stringResource(Res.string.retirement_pensions_find_in, stringResource(pension.sourceResource)),
                color = palette.muted,
                fontSize = TandemTypography.label,
            )
        }
    }
}

/** An amount with no start age can't be saved, so saving waits for the age. */
private fun needsStartAge(
    amount: String?,
    age: Int?,
): Boolean = age == null && (amount.toHundredths() ?: 0L) > 0

/** An amount saves only with a start age [pension] can have. */
private fun blocksSave(
    pension: PublicPension,
    amount: String?,
    age: Int?,
): Boolean = (amount.toHundredths() ?: 0L) > 0 && (age == null || !pension.acceptsStartAge(age))

private data class PensionRow(
    val estimate: PensionEstimate,
    val monthlyMinor: Long,
    val withSpousal: Boolean,
)

/** Each pension from its start age, then Social Security again with the spousal part from when that starts later. */
private fun pensionRows(
    expected: List<PensionEstimate>,
    incomes: List<PensionEstimate>,
): List<PensionRow> {
    val later =
        incomes.drop(expected.size).map { top ->
            PensionRow(top, (expected.firstOrNull { it.pensionId == top.pensionId }?.monthlyMinor ?: 0) + top.monthlyMinor, true)
        }
    return (expected.filter { it.monthlyMinor > 0 }.map { PensionRow(it, it.monthlyMinor, false) } + later)
        .sortedBy { row -> expected.indexOfFirst { it.pensionId == row.estimate.pensionId } }
}

/** The pensions you've entered on the retirement page, or a prompt to add them. */
@Composable
internal fun PublicPensionsSummary(
    mobileSession: TandemMobileSession,
    budgetCurrency: String,
    hideAmounts: Boolean,
    onOpen: () -> Unit,
) {
    val rows =
        pensionRows(mobileSession.planning.expectedPensions, mobileSession.planning.pensionIncomes)
            .mapNotNull { row -> PublicPensions.byId(row.estimate.pensionId)?.let { it to row } }
    if (rows.isEmpty()) {
        SurfaceCard {
            ListRow(
                stringResource(Res.string.route_public_pensions),
                stringResource(Res.string.retirement_pensions_add),
                leading = RowLeading.Icon(Lucide.Landmark),
                onClick = onOpen,
            )
        }
        return
    }
    SectionCard(stringResource(Res.string.route_public_pensions)) {
        rows.forEachIndexed { index, (pension, row) ->
            if (index > 0) DividerLine()
            ListRow(
                pension.displayName,
                stringResource(
                    if (row.withSpousal) Res.string.retirement_pensions_from_age_spousal else Res.string.retirement_pensions_from_age,
                    row.estimate.startAge,
                ),
                stringResource(
                    Res.string.retirement_pensions_a_month,
                    if (hideAmounts) HIDDEN_AMOUNT else planMoney(row.monthlyMinor, pension.currencyIn(budgetCurrency)),
                ),
                leading = RowLeading.Icon(Lucide.Landmark),
                onClick = onOpen,
            )
        }
    }
}
