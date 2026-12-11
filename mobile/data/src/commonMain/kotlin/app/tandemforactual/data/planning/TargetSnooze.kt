package app.tandemforactual.data.planning

import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive

/**
 * A category's budget target set aside for one month ("yyyy-MM"), so it asks for nothing that month and templates skip
 * it. It counts again from the next month on. One record per category: snoozing again replaces the earlier month.
 */
data class TargetSnooze(
    val categoryId: String,
    val month: String,
) {
    val id: String get() = id(categoryId)

    fun toJson(): JsonObject = jsonOf("categoryId" to JsonPrimitive(categoryId), "month" to JsonPrimitive(month))

    companion object {
        const val TYPE = "planning.target_snooze"
        private const val PREFIX = "snooze:"

        fun id(categoryId: String) = "$PREFIX$categoryId"

        /** The category a snooze record's id names, which stays known once the record is deleted. */
        fun categoryOf(recordId: String) = recordId.removePrefix(PREFIX)

        fun fromJson(body: JsonObject): TargetSnooze? {
            val categoryId = body.text("categoryId")?.takeIf { it.isNotBlank() } ?: return null
            val month = body.text("month")?.takeIf { SNOOZE_MONTH.matches(it) } ?: return null
            return TargetSnooze(categoryId, month)
        }

        /** The categories whose target is snoozed in [month]; a snooze for any other month has no effect. */
        fun snoozedIn(
            snoozes: List<TargetSnooze>,
            month: String,
        ): Set<String> = snoozes.filter { it.month == month }.mapTo(mutableSetOf()) { it.categoryId }
    }
}

private val SNOOZE_MONTH = Regex("^\\d{4}-(0[1-9]|1[0-2])$")
