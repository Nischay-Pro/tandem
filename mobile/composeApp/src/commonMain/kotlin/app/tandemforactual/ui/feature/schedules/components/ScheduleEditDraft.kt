package app.tandemforactual.ui.feature.schedules.components

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.Saver
import androidx.compose.runtime.saveable.listSaver
import androidx.compose.runtime.setValue
import app.tandemforactual.ui.core.ISAPPROX_OPERATOR

/** One "on specific days" entry of a monthly schedule: a day of the month, or the nth weekday ([value] -1 is the last). */
internal data class SchedulePattern(
    val type: String,
    val value: Int,
)

/** The schedule form's values, its open date picker and its validation problem. Amounts are entered without a sign. */
internal class ScheduleEditDraft(
    values: ScheduleDraftValues,
    datePickerTarget: String? = null,
    editError: ScheduleDraftProblem? = null,
    editErrorField: String? = null,
    private val initial: ScheduleDraftValues = values,
) {
    var nameDraft by mutableStateOf(values.name)
    var amountDraft by mutableStateOf(values.amount)
    var amountMaxDraft by mutableStateOf(values.amountMax)
    var amountRuleDraft by mutableStateOf(values.amountRule)
    var outflowDraft by mutableStateOf(values.outflow)
    var accountIdDraft by mutableStateOf(values.accountId)
    var payeeIdDraft by mutableStateOf(values.payeeId)
    var categoryIdDraft by mutableStateOf(values.categoryId)
    var dateDraft by mutableStateOf(values.date)
    var frequencyDraft by mutableStateOf(values.frequency)
    var intervalDraft by mutableStateOf(values.interval)
    var patternsDraft by mutableStateOf(values.patterns)
    var skipWeekendDraft by mutableStateOf(values.skipWeekend)
    var weekendModeDraft by mutableStateOf(values.weekendMode)
    var endModeDraft by mutableStateOf(values.endMode)
    var endOccurrencesDraft by mutableStateOf(values.endOccurrences)
    var endDateDraft by mutableStateOf(values.endDate)
    var postsTransactionDraft by mutableStateOf(values.postsTransaction)
    var datePickerTarget by mutableStateOf(datePickerTarget)
    var editError by mutableStateOf(editError)
    var editErrorField by mutableStateOf(editErrorField)

    /** Whether anything was changed since the form opened, so closing it would lose an edit. */
    val hasChanges: Boolean get() = values() != initial

    fun clearEditError(field: String? = null) {
        if (field == null || editErrorField == field) {
            editError = null
            editErrorField = null
        }
    }

    fun values() =
        ScheduleDraftValues(
            nameDraft,
            amountDraft,
            amountMaxDraft,
            amountRuleDraft,
            outflowDraft,
            accountIdDraft,
            payeeIdDraft,
            categoryIdDraft,
            dateDraft,
            frequencyDraft,
            intervalDraft,
            patternsDraft,
            skipWeekendDraft,
            weekendModeDraft,
            endModeDraft,
            endOccurrencesDraft,
            endDateDraft,
            postsTransactionDraft,
        )

    companion object {
        val Saver: Saver<ScheduleEditDraft, Any> =
            listSaver(
                save = { listOf(it.values().encode(), it.datePickerTarget, it.editError?.name, it.editErrorField, it.initial.encode()) },
                restore = {
                    ScheduleEditDraft(
                        ScheduleDraftValues.decode(it[0] as List<*>),
                        it[1] as String?,
                        (it[2] as String?)?.let(ScheduleDraftProblem::valueOf),
                        it[3] as String?,
                        ScheduleDraftValues.decode(it[4] as List<*>),
                    )
                },
            )
    }
}

/** A snapshot of every schedule form field, used to start a draft and to save one across configuration changes. */
internal data class ScheduleDraftValues(
    val name: String = "",
    val amount: String = "",
    val amountMax: String = "",
    val amountRule: String = ISAPPROX_OPERATOR,
    val outflow: Boolean = true,
    val accountId: String = "",
    val payeeId: String = "",
    val categoryId: String = "",
    val date: String = "",
    val frequency: String = "monthly",
    val interval: String = "1",
    val patterns: List<SchedulePattern> = emptyList(),
    val skipWeekend: Boolean = false,
    val weekendMode: String = "after",
    val endMode: String = "never",
    val endOccurrences: String = "12",
    val endDate: String = "",
    val postsTransaction: Boolean = false,
) {
    fun encode(): List<Any> =
        listOf(
            name,
            amount,
            amountMax,
            amountRule,
            outflow,
            accountId,
            payeeId,
            categoryId,
            date,
            frequency,
            interval,
            patterns.joinToString(",") { "${it.type}:${it.value}" },
            skipWeekend,
            weekendMode,
            endMode,
            endOccurrences,
            endDate,
            postsTransaction,
        )

    companion object {
        fun decode(saved: List<*>): ScheduleDraftValues {
            val fields = saved.iterator()

            fun text() = fields.next() as String

            fun flag() = fields.next() as Boolean
            return ScheduleDraftValues(
                name = text(),
                amount = text(),
                amountMax = text(),
                amountRule = text(),
                outflow = flag(),
                accountId = text(),
                payeeId = text(),
                categoryId = text(),
                date = text(),
                frequency = text(),
                interval = text(),
                patterns =
                    text().split(',').mapNotNull { entry ->
                        val parts = entry.split(':')
                        parts.getOrNull(1)?.toIntOrNull()?.let { SchedulePattern(parts[0], it) }
                    },
                skipWeekend = flag(),
                weekendMode = text(),
                endMode = text(),
                endOccurrences = text(),
                endDate = text(),
                postsTransaction = flag(),
            )
        }
    }
}
