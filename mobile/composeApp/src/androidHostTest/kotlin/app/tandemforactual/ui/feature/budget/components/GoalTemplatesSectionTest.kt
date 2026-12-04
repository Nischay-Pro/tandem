package app.tandemforactual.ui.feature.budget.components

import app.tandemforactual.data.actual.GoalTemplateOutcome
import app.tandemforactual.data.actual.GoalTemplateValues
import app.tandemforactual.ui.core.format.pluralUiText
import app.tandemforactual.ui.core.format.uiText
import app.tandemforactual.ui.generated.resources.Res
import app.tandemforactual.ui.generated.resources.budget_templates_all_filled
import app.tandemforactual.ui.generated.resources.budget_templates_fix_notes
import app.tandemforactual.ui.generated.resources.budget_templates_none_in_notes
import app.tandemforactual.ui.generated.resources.budget_templates_still_empty
import org.junit.Assert.assertEquals
import org.junit.Test

class GoalTemplatesSectionTest {
    private fun outcome(
        applied: Int,
        errors: List<String> = emptyList(),
        warnings: List<String> = emptyList(),
    ) = GoalTemplateOutcome(applied, errors, List(applied) { GoalTemplateValues("c$it", 100, 100, false) }, warnings)

    @Test
    fun theSummarySaysWhatApplyingWouldDo() {
        assertEquals(
            pluralUiText(Res.plurals.budget_templates_still_empty, 3, 3, 2),
            goalTemplateSummary(GoalTemplatesPreview(outcome(2), outcome(3), emptyList())),
        )
        assertEquals(
            pluralUiText(Res.plurals.budget_templates_all_filled, 1, 1),
            goalTemplateSummary(GoalTemplatesPreview(outcome(0), outcome(1), emptyList())),
        )
        assertEquals(
            uiText(Res.string.budget_templates_none_in_notes),
            goalTemplateSummary(GoalTemplatesPreview(outcome(0), outcome(0), emptyList())),
        )
    }

    @Test
    fun problemsComeFirstAndOnlyOnce() {
        val preview =
            GoalTemplatesPreview(outcome(0, listOf("Rent: x")), outcome(0, listOf("Rent: x")), listOf("Rent: x", "Food: #template ?"))
        assertEquals(uiText(Res.string.budget_templates_fix_notes), goalTemplateSummary(preview))
        assertEquals(listOf("Rent: x", "Food: #template ?"), goalTemplateMessages(preview))
    }

    @Test
    fun skippedTargetsComeLast() {
        val skipped = "Car: Ignoring 100 by 2026-01 because the target month has passed. You can remove it."
        val preview = GoalTemplatesPreview(outcome(1), outcome(1, warnings = listOf(skipped)), listOf("Food: #template ?"))
        assertEquals(listOf("Food: #template ?", skipped), goalTemplateMessages(preview))
    }
}
