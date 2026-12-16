package app.tandemforactual.ui.core.format

import app.tandemforactual.ui.core.IS_OPERATOR
import app.tandemforactual.ui.core.ONE_OF_OPERATOR
import app.tandemforactual.ui.core.OPTIONS_FIELD
import app.tandemforactual.ui.core.OP_FIELD
import app.tandemforactual.ui.core.RULE_FIELD_KEY
import app.tandemforactual.ui.core.VALUE_FIELD
import app.tandemforactual.ui.core.state.stringValue
import app.tandemforactual.ui.generated.resources.Res
import app.tandemforactual.ui.generated.resources.rules_action_link_named_schedule
import app.tandemforactual.ui.generated.resources.rules_action_link_schedule
import app.tandemforactual.ui.generated.resources.rules_list_comma
import app.tandemforactual.ui.generated.resources.rules_list_or
import app.tandemforactual.ui.generated.resources.session_dot_pair
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive

/** Joins parts with a middle dot, the way the rules list separates conditions and actions. */
internal fun List<UiText>.joinedWithDots(): UiText? = reduceOrNull { joined, next -> uiText(Res.string.session_dot_pair, joined, next) }

/** Joins parts as a list ending in “or”, such as “A, B or C”. */
internal fun List<UiText>.joinedWithOr(): UiText? {
    val last = lastOrNull() ?: return null
    val rest = dropLast(1).reduceOrNull { joined, next -> uiText(Res.string.rules_list_comma, joined, next) } ?: return last
    return uiText(Res.string.rules_list_or, rest, last)
}

/** An any-match rule's conditions all naming the same field as “is”, read as one “is one of” condition. */
internal fun List<JsonObject>.asOneOf(): List<JsonObject> {
    val field = firstOrNull()?.stringValue(RULE_FIELD_KEY)
    val sameField =
        size > 1 && all { it.stringValue(RULE_FIELD_KEY) == field && it.stringValue(OP_FIELD) == IS_OPERATOR && it.options() == null }
    if (!sameField) return this
    val values = JsonArray(map { it[VALUE_FIELD] ?: JsonNull })
    return listOf(JsonObject(first() + mapOf(OP_FIELD to JsonPrimitive(ONE_OF_OPERATOR), VALUE_FIELD to values)))
}

private fun JsonObject.options(): JsonObject? = (this[OPTIONS_FIELD] as? JsonObject)?.takeIf { it.isNotEmpty() }

internal fun List<UiText>.joinedWithOrs(): UiText? = reduceOrNull { joined, next -> uiText(Res.string.rules_list_or, joined, next) }

internal fun linkSchedule(name: UiText?): UiText =
    name?.let { uiText(Res.string.rules_action_link_named_schedule, it) } ?: uiText(Res.string.rules_action_link_schedule)
