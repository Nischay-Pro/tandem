package app.tandemforactual.data.actual

import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.contentOrNull

internal fun templateSource(settings: Any?): String? =
    (settings as? String)
        ?.let { runCatching { Json.parseToJsonElement(it) as? JsonObject }.getOrNull() }
        ?.let { (it["source"] as? JsonPrimitive)?.contentOrNull }

/**
 * What Actual reports for the categories its automations editor manages: note lines it ignores there (the end of
 * `checkNoteTemplates`), then `checkStoredTemplates`.
 */
internal fun automationProblems(
    db: ActualDatabase,
    checks: GoalTemplateChecks,
    waitingNotes: Map<String, String>,
): List<String> {
    val categories =
        db
            .query(
                "SELECT c.id AS id, c.name AS name, c.goal_def AS goal_def, c.template_settings AS settings, n.note AS note " +
                    "FROM categories c LEFT JOIN notes n ON n.id = c.id WHERE c.tombstone = 0 ORDER BY c.sort_order, c.id",
            ).filter { templateSource(it["settings"]) == AUTOMATIONS_SOURCE }
    val ignored =
        categories.flatMap { row ->
            val note = waitingNotes[row["id"]] ?: row["note"] as String?
            note?.let(::instructionLines).orEmpty().map {
                "${row["name"]}: $it\nThis line is ignored because the category uses automations"
            }
        }
    val stored =
        categories.mapNotNull { row ->
            val templates = GoalTemplate.fromGoalDef(row["goal_def"] as String?) ?: return@mapNotNull null
            checks.storedProblem(templates)?.let { "${row["name"]}: $it" }
        }
    return ignored + stored
}
