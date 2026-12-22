package app.tandemforactual.api.client

import app.tandemforactual.data.actual.CategoryDeletion
import app.tandemforactual.data.actual.EditOnce
import app.tandemforactual.data.actual.GoalTemplateOutcome
import app.tandemforactual.data.json.int
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.put

private const val SEPARATOR = ","
private const val DELETION_PARTS = 3

/** Edits with nothing to return, sent once as [operationId]. */
internal fun noOutcome(operationId: String?): EditOnce<Unit>? = operationId?.let { EditOnce(it, { "" }, { }) }

/** Creates, returning the new record's id when sent again as [operationId]. */
internal fun createdId(operationId: String?): EditOnce<String>? = operationId?.let { EditOnce(it, { id -> id }, { id -> id }) }

/** A category delete, returning what its Undo needs when sent again as [operationId]. */
internal fun deletion(operationId: String?): EditOnce<CategoryDeletion?>? =
    operationId?.let { id ->
        EditOnce(
            id,
            { deleted -> deleted?.let { listOf(it.categoryId, it.after, it.through).joinToString(SEPARATOR) }.orEmpty() },
            { stored ->
                stored.split(SEPARATOR).takeIf { it.size == DELETION_PARTS }?.let { (category, after, through) ->
                    CategoryDeletion(category, after, through)
                }
            },
        )
    }

/** Applied templates, returning how many categories they filled and what they reported when sent again. */
internal fun templatesApplied(operationId: String?): EditOnce<GoalTemplateOutcome>? =
    operationId?.let { id ->
        EditOnce(
            id,
            { outcome ->
                buildJsonObject {
                    put("applied", outcome.applied)
                    put("errors", JsonArray(outcome.errors.map(::JsonPrimitive)))
                    put("warnings", JsonArray(outcome.warnings.map(::JsonPrimitive)))
                }.toString()
            },
            { stored ->
                val body = Json.parseToJsonElement(stored).jsonObject
                GoalTemplateOutcome(
                    body.getValue("applied").jsonPrimitive.int,
                    body.getValue("errors").jsonArray.map(::text),
                    emptyList(),
                    body.getValue("warnings").jsonArray.map(::text),
                )
            },
        )
    }

/** A statement import, returning how many rows it added and updated when sent again. */
internal fun imported(operationId: String?): EditOnce<StatementImportSummary>? =
    operationId?.let { id ->
        EditOnce(
            id,
            { summary -> "${summary.added}$SEPARATOR${summary.updated}" },
            { stored -> stored.split(SEPARATOR).let { StatementImportSummary(it[0].toInt(), it[1].toInt(), 0) } },
        )
    }

private fun text(value: JsonElement) = value.jsonPrimitive.content
