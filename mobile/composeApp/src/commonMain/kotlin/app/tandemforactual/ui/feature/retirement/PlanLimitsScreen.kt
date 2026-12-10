@file:Suppress("ktlint:standard:function-naming")

package app.tandemforactual.ui.feature.retirement

import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.input.KeyboardType
import app.tandemforactual.data.regions.global.retirement.RetirementPlans
import app.tandemforactual.ui.core.format.platformTodayIsoDate
import app.tandemforactual.ui.core.session.TandemMobileSession
import app.tandemforactual.ui.core.state.AppNavigation
import app.tandemforactual.ui.core.state.AppState
import app.tandemforactual.ui.core.ui.rememberSubmitOnce
import app.tandemforactual.ui.design.buttons.TandemActionButton
import app.tandemforactual.ui.design.buttons.TandemActionButtonTone
import app.tandemforactual.ui.design.inputs.FilterPills
import app.tandemforactual.ui.design.templates.PageColumn
import app.tandemforactual.ui.design.templates.TextFieldCard
import app.tandemforactual.ui.design.templates.TextFieldOptions
import app.tandemforactual.ui.design.theme.TandemSpacing
import app.tandemforactual.ui.design.theme.TandemTypography
import app.tandemforactual.ui.design.theme.tandemPalette
import app.tandemforactual.ui.generated.resources.Res
import app.tandemforactual.ui.generated.resources.retirement_limits_field
import app.tandemforactual.ui.generated.resources.retirement_limits_intro
import app.tandemforactual.ui.generated.resources.retirement_limits_last_known
import app.tandemforactual.ui.generated.resources.retirement_limits_published
import app.tandemforactual.ui.generated.resources.retirement_limits_save
import org.jetbrains.compose.resources.stringResource

/** Lets the person enter a year's limit themselves when the rules change before Tandem's published figures do. */
@Composable
internal fun PlanLimitsScreen(
    state: AppState,
    navigation: AppNavigation,
    mobileSession: TandemMobileSession,
) {
    val submit = rememberSubmitOnce()
    val palette = tandemPalette
    val profiles =
        mobileSession.planning.retirementProfiles.filter {
            RetirementPlans.byId(it.planId)?.let { plan -> plan.sharesRoomWith == null } ==
                true
        }
    val thisYear = platformTodayIsoDate().take(4).toInt()
    var year by remember { mutableStateOf(thisYear) }
    val drafts = remember(year) { mutableStateMapOf<String, String>() }
    PageColumn(verticalSpacing = TandemSpacing.large) {
        Text(
            stringResource(Res.string.retirement_limits_intro),
            color = palette.muted,
            fontSize = TandemTypography.compactBody,
        )
        FilterPills(listOf(thisYear to thisYear.toString(), thisYear + 1 to (thisYear + 1).toString()), year, { year = it })
        profiles.forEach { profile ->
            val plan = RetirementPlans.byId(profile.planId)!!
            val lookup = plan.limitFor(year)
            val published = planMoney(plan.allowance(year, profile.ageIn(year), profile.family), plan.currency)
            TextFieldCard(
                stringResource(Res.string.retirement_limits_field, plan.displayName, year.toString()),
                drafts[plan.id] ?: profile.limitOverrides[year]?.let { (it / 100).toString() }.orEmpty(),
                { drafts[plan.id] = it.filter(Char::isDigit).take(9) },
                TextFieldOptions(
                    placeholder =
                        if (lookup.published) {
                            stringResource(Res.string.retirement_limits_published, published)
                        } else {
                            stringResource(Res.string.retirement_limits_last_known, published)
                        },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                ),
            )
        }
        TandemActionButton(
            stringResource(Res.string.retirement_limits_save),
            TandemActionButtonTone.PRIMARY,
            Modifier.fillMaxWidth(),
            enabled = !state.readOnlyMode,
            loading = submit.running,
        ) {
            val changed =
                profiles.filter { it.planId in drafts }.map { profile ->
                    val entered = drafts[profile.planId]?.toLongOrNull()?.times(100)
                    val overrides = if (entered == null) profile.limitOverrides - year else profile.limitOverrides + (year to entered)
                    profile.copy(limitOverrides = overrides)
                }
            submit.attempt { if (mobileSession.planning.saveRetirementProfiles(state.selectedBudgetId, changed)) navigation.back() }
        }
    }
}
