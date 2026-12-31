package app.tandemforactual.ui.feature.schedules.components

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.Saver
import androidx.compose.runtime.saveable.listSaver
import androidx.compose.runtime.setValue
import app.tandemforactual.ui.core.ISAPPROX_OPERATOR
import app.tandemforactual.ui.core.LOCAL_PAYEE_ID_PREFIX
import app.tandemforactual.ui.core.state.SavedReader
import app.tandemforactual.ui.core.state.listedPayeeId
import app.tandemforactual.ui.core.state.readSaved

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

    /** The name of the payee chosen on this form; its row is found by it once Actual has given it another id. */
    var pickedPayeeName by mutableStateOf("")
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

    /** Saves what the payee row shows: a temporary id that's no longer listed, as a refused payee's isn't, is cleared. */
    fun keepListedPayee(listed: List<Pair<String, String?>>) {
        if (!payeeIdDraft.startsWith(LOCAL_PAYEE_ID_PREFIX)) return
        val id = listed.listedPayeeId(payeeIdDraft, pickedPayeeName)
        payeeIdDraft = id.takeIf { listed.any { it.first == id } }.orEmpty()
    }

    /** True while a form the system restored hasn't yet been compared with its schedule as it is now. */
    var restoredUnchecked = false

    fun startedFrom(): ScheduleDraftValues = initial

    companion object {
        val Saver: Saver<ScheduleEditDraft, Any> =
            listSaver(
                save = {
                    listOf(
                        it.values().encode(),
                        it.datePickerTarget,
                        it.editError?.name,
                        it.editErrorField,
                        it.initial.encode(),
                        it.pickedPayeeName,
                    )
                },
                restore = { saved ->
                    val values = ScheduleDraftValues.decode(saved.getOrNull(0))
                    val initial = ScheduleDraftValues.decode(saved.getOrNull(4))
                    val problemName = saved.getOrNull(2) as? String
                    val problem = ScheduleDraftProblem.entries.firstOrNull { it.name == problemName }
                    if (values == null || initial == null || saved.size != SAVED_FIELDS) {
                        null
                    } else {
                        ScheduleEditDraft(values, saved[1] as? String, problem, saved[3] as? String, initial).also {
                            it.restoredUnchecked = true
                            it.pickedPayeeName = saved[5] as? String ?: ""
                        }
                    }
                },
            )

        private const val SAVED_FIELDS = 6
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
        fun decode(saved: Any?): ScheduleDraftValues? = readSaved(saved) { read() }

        private fun SavedReader.read(): ScheduleDraftValues =
            ScheduleDraftValues(
                name = string(),
                amount = string(),
                amountMax = string(),
                amountRule = string(),
                outflow = bool(),
                accountId = string(),
                payeeId = string(),
                categoryId = string(),
                date = string(),
                frequency = string(),
                interval = string(),
                patterns =
                    string().split(',').mapNotNull { entry ->
                        val parts = entry.split(':')
                        parts.getOrNull(1)?.toIntOrNull()?.let { SchedulePattern(parts[0], it) }
                    },
                skipWeekend = bool(),
                weekendMode = string(),
                endMode = string(),
                endOccurrences = string(),
                endDate = string(),
                postsTransaction = bool(),
            )
    }
}
