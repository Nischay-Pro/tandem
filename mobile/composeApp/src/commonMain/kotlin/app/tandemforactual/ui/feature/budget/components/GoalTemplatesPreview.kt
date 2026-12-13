package app.tandemforactual.ui.feature.budget.components

import app.tandemforactual.data.actual.GoalTemplateOutcome
import app.tandemforactual.ui.core.format.UiText
import app.tandemforactual.ui.core.format.pluralUiText
import app.tandemforactual.ui.core.format.uiText
import app.tandemforactual.ui.generated.resources.Res
import app.tandemforactual.ui.generated.resources.budget_templates_all_filled
import app.tandemforactual.ui.generated.resources.budget_templates_fix_notes
import app.tandemforactual.ui.generated.resources.budget_templates_none_in_notes
import app.tandemforactual.ui.generated.resources.budget_templates_still_empty

/** The `#template` lines in category notes, applied the way Actual's "Apply budget templates" applies them. */
internal data class GoalTemplatesPreview(
    val fill: GoalTemplateOutcome,
    val overwrite: GoalTemplateOutcome,
    val problems: List<String>,
)

/** Problems first: a run that can't apply explains why, then lines Actual's check would flag, then targets it skips. */
internal fun goalTemplateMessages(preview: GoalTemplatesPreview): List<String> =
    (preview.overwrite.errors + preview.problems + preview.overwrite.warnings).distinct()

internal fun goalTemplateSummary(preview: GoalTemplatesPreview): UiText {
    val applied = preview.overwrite.applied
    return when {
        preview.overwrite.errors.isNotEmpty() -> uiText(Res.string.budget_templates_fix_notes)
        applied == 0 -> uiText(Res.string.budget_templates_none_in_notes)
        preview.fill.applied == 0 -> pluralUiText(Res.plurals.budget_templates_all_filled, applied, applied)
        else -> pluralUiText(Res.plurals.budget_templates_still_empty, applied, applied, preview.fill.applied)
    }
}
