@file:Suppress("ktlint:standard:function-naming")

package app.tandemforactual.ui.feature.residence

import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.vector.ImageVector
import app.tandemforactual.data.planning.RelocationStep
import app.tandemforactual.data.regions.Region
import app.tandemforactual.data.regions.global.retirement.RetirementPlans
import app.tandemforactual.ui.core.format.displayName
import app.tandemforactual.ui.design.rows.DividerLine
import app.tandemforactual.ui.design.rows.ListRow
import app.tandemforactual.ui.design.rows.ListRowOptions
import app.tandemforactual.ui.design.rows.RowLeading
import app.tandemforactual.ui.design.rows.SectionCard
import app.tandemforactual.ui.generated.resources.Res
import app.tandemforactual.ui.generated.resources.residence_checklist
import app.tandemforactual.ui.generated.resources.residence_checklist_detail
import app.tandemforactual.ui.generated.resources.residence_step_consider
import app.tandemforactual.ui.generated.resources.residence_step_currency
import app.tandemforactual.ui.generated.resources.residence_step_currency_detail
import app.tandemforactual.ui.generated.resources.residence_step_currency_local
import app.tandemforactual.ui.generated.resources.residence_step_employer_plan
import app.tandemforactual.ui.generated.resources.residence_step_review
import app.tandemforactual.ui.generated.resources.residence_step_tax_year
import app.tandemforactual.ui.generated.resources.residence_step_tax_year_detail
import com.composables.icons.lucide.BriefcaseBusiness
import com.composables.icons.lucide.CalendarCheck
import com.composables.icons.lucide.Coins
import com.composables.icons.lucide.Landmark
import com.composables.icons.lucide.Lucide
import com.composables.icons.lucide.Plus
import org.jetbrains.compose.resources.stringResource

private data class StepText(
    val icon: ImageVector,
    val title: String,
    val detail: String,
)

/** The checklist for a move to [to]: each plan you hold, plans you could add, tax and currency. Nothing is changed for you. */
@Composable
internal fun RelocationChecklist(
    steps: List<RelocationStep>,
    to: Region,
    onStep: (RelocationStep) -> Unit,
) {
    SectionCard(stringResource(Res.string.residence_checklist), stringResource(Res.string.residence_checklist_detail)) {
        steps.forEachIndexed { index, step ->
            if (index > 0) DividerLine()
            val text = stepText(step, to)
            ListRow(
                title = text.title,
                subtitle = text.detail,
                leading = RowLeading.Icon(text.icon),
                options = ListRowOptions(showChevron = step is RelocationStep.ConsiderPlan || step is RelocationStep.NewCurrency),
                onClick = { onStep(step) },
            )
        }
    }
}

private fun planName(id: String) = RetirementPlans.byId(id)?.displayName ?: id

@Composable
private fun stepText(
    step: RelocationStep,
    to: Region,
): StepText =
    when (step) {
        is RelocationStep.EmployerPlanEnds -> {
            StepText(
                Lucide.BriefcaseBusiness,
                planName(step.planId),
                stringResource(Res.string.residence_step_employer_plan),
            )
        }

        is RelocationStep.ReviewContributions -> {
            StepText(
                Lucide.Landmark,
                planName(step.planId),
                stringResource(Res.string.residence_step_review, to.displayName()),
            )
        }

        is RelocationStep.ConsiderPlan -> {
            StepText(Lucide.Plus, planName(step.planId), stringResource(Res.string.residence_step_consider, to.displayName()))
        }

        is RelocationStep.SplitTaxYear -> {
            StepText(
                Lucide.CalendarCheck,
                stringResource(Res.string.residence_step_tax_year),
                stringResource(Res.string.residence_step_tax_year_detail, step.from.displayName(), step.to.displayName()),
            )
        }

        is RelocationStep.NewCurrency -> {
            StepText(
                Lucide.Coins,
                step.currency?.let { stringResource(Res.string.residence_step_currency, it) }
                    ?: stringResource(Res.string.residence_step_currency_local),
                stringResource(Res.string.residence_step_currency_detail),
            )
        }
    }
