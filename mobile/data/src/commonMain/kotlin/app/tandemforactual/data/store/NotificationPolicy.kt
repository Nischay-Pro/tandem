package app.tandemforactual.data.store

import app.tandemforactual.data.actual.ActualDates
import app.tandemforactual.data.database.BudgetRecordEntity
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.booleanOrNull
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.longOrNull

/** Each kind of phone notification Tandem can post, with the preference that turns it on. Every kind starts off. */
enum class AlertKind(
    val preference: String,
) {
    SYNC_FAILURE("syncReminders"),
    NEEDS_REVIEW("conflictReviewAlerts"),
    REJECTED_EDIT("rejectedEditAlerts"),
    OVERSPENDING("overspendingAlerts"),
    BANK_SYNC_FAILURE("bankSyncAlerts"),
    UPCOMING_BILLS("upcomingBillAlerts"),
    CARD_DUE("cardDueAlerts"),
    LARGE_TRANSACTION("largeTransactionAlerts"),
    UNCATEGORIZED("uncategorizedAlerts"),
    PRICE_RISE("priceRiseAlerts"),
    OTHER_DEVICE_CHANGES("otherDeviceChangeAlerts"),
    RECEIPT_PHOTOS("receiptPhotoAlerts"),
}

/** A daily window, in minutes after midnight, when notifications stay silent. It may wrap past midnight. */
data class QuietHours(
    val startMinute: Int,
    val endMinute: Int,
) {
    fun contains(minuteOfDay: Int): Boolean =
        if (startMinute <= endMinute) {
            minuteOfDay in startMinute until endMinute
        } else {
            minuteOfDay >= startMinute || minuteOfDay < endMinute
        }

    fun encode(): String = "$startMinute-$endMinute"

    companion object {
        fun parse(text: String?): QuietHours? {
            val parts = text?.split('-')?.mapNotNull { it.toIntOrNull() }?.takeIf { it.size == 2 } ?: return null
            if (parts.any { it !in 0 until MINUTES_PER_DAY } || parts[0] == parts[1]) return null
            return QuietHours(parts[0], parts[1])
        }
    }
}

private const val MINUTES_PER_DAY = 24 * 60

/** Which notifications may fire, read from the saved app preferences. */
data class NotificationPolicy(
    val enabled: Set<AlertKind>,
    val quietHours: QuietHours? = null,
    val largeTransactionMinor: Long = DEFAULT_LARGE_TRANSACTION_MINOR,
    val billLeadDays: Int = DEFAULT_BILL_LEAD_DAYS,
    val hideAmounts: Boolean = false,
    val encryptedDetails: Boolean = false,
    val timeSensitiveBills: Boolean = false,
) {
    fun allows(
        kind: AlertKind,
        minuteOfDay: Int,
    ): Boolean = kind in enabled && quietHours?.contains(minuteOfDay) != true

    fun holds(
        kind: AlertKind,
        minuteOfDay: Int,
    ): Boolean = kind in enabled && quietHours?.contains(minuteOfDay) == true

    companion object {
        const val QUIET_HOURS = "quietHours"
        const val LARGE_TRANSACTION_MINOR = "largeTransactionMinor"
        const val BILL_LEAD_DAYS = "billLeadDays"
        const val ENCRYPTED_DETAILS = "encryptedAlertDetails"
        const val TIME_SENSITIVE_BILLS = "timeSensitiveBillAlerts"
        const val DEFAULT_LARGE_TRANSACTION_MINOR = 50_000L
        const val DEFAULT_BILL_LEAD_DAYS = 3
        const val MAX_BILL_LEAD_DAYS = 14

        fun read(preferences: Map<String, String>): NotificationPolicy =
            NotificationPolicy(
                enabled =
                    AlertKind.entries
                        .filterTo(mutableSetOf()) { preferences[it.preference] == "true" },
                quietHours = QuietHours.parse(preferences[QUIET_HOURS]),
                largeTransactionMinor =
                    preferences[LARGE_TRANSACTION_MINOR]?.toLongOrNull()?.takeIf { it > 0 } ?: DEFAULT_LARGE_TRANSACTION_MINOR,
                billLeadDays = preferences[BILL_LEAD_DAYS]?.toIntOrNull()?.coerceIn(0, MAX_BILL_LEAD_DAYS) ?: DEFAULT_BILL_LEAD_DAYS,
                hideAmounts = preferences["privacyModeEnabled"] == "true",
                encryptedDetails = preferences[ENCRYPTED_DETAILS] == "true",
                timeSensitiveBills = preferences[TIME_SENSITIVE_BILLS] == "true",
            )
    }
}

/**
 * What [alert] may say about a budget. An encrypted budget's notifications name the kind of news only, never a payee,
 * category, schedule or amount, unless the person allowed details.
 */
fun NotificationPolicy.forBudget(
    alert: LocalAlert,
    encrypted: Boolean,
): LocalAlert = if (!encrypted || encryptedDetails) alert else alert.copy(message = privateAlertMessage(alert.kind))

/** The overspending message for a budget, kept generic for an encrypted one as [forBudget] does. */
fun NotificationPolicy.overspendingForBudget(
    message: String?,
    encrypted: Boolean,
): String? = message?.takeIf { !encrypted || encryptedDetails } ?: message?.let { privateAlertMessage(AlertKind.OVERSPENDING) }

private fun privateAlertMessage(kind: AlertKind): String =
    when (kind) {
        AlertKind.OVERSPENDING -> "A category is over budget this month."
        AlertKind.UPCOMING_BILLS -> "A bill is due soon."
        AlertKind.CARD_DUE -> "A card payment is due soon."
        AlertKind.LARGE_TRANSACTION, AlertKind.UNCATEGORIZED -> "New transaction to review."
        AlertKind.BANK_SYNC_FAILURE -> "A bank connection needs attention."
        AlertKind.PRICE_RISE -> "A subscription costs more now."
        else -> "Open Tandem to see what changed."
    }

/** A notification ready to post: a stable key so it replaces rather than stacks, and its text. */
data class LocalAlert(
    val kind: AlertKind,
    val title: String,
    val message: String,
    /** A bill due today the person asked to break through Focus. */
    val urgent: Boolean = false,
)

/** A schedule's next payment: [key] is the schedule id and date, so a moved or skipped one counts as new. */
data class DueSchedule(
    val key: String,
    val scheduleId: String,
    val name: String,
    val date: String,
    val amountMinor: Long?,
)

/** Open schedules whose next payment falls from [from] through [through], soonest first. */
suspend fun dueSchedules(
    repository: LocalBudgetRepository,
    budgetId: String,
    from: String,
    through: String,
): List<DueSchedule> = openSchedules(repository, budgetId, from, through).map { it.first }

/** [dueSchedules] that take money out: an income schedule, fixed or between two amounts, isn't a bill. */
suspend fun dueBills(
    repository: LocalBudgetRepository,
    budgetId: String,
    from: String,
    through: String,
): List<DueSchedule> = openSchedules(repository, budgetId, from, through).filterNot { it.second }.map { it.first }

private suspend fun openSchedules(
    repository: LocalBudgetRepository,
    budgetId: String,
    from: String,
    through: String,
): List<Pair<DueSchedule, Boolean>> =
    repository
        .findRecords(budgetId, "schedule")
        .mapNotNull { record ->
            val body = record.body() ?: return@mapNotNull null
            if ((body["completed"] as? JsonPrimitive)?.booleanOrNull == true) return@mapNotNull null
            val next = (body["next_date"] as? JsonPrimitive)?.contentOrNull ?: return@mapNotNull null
            if (next < from || next > through) return@mapNotNull null
            val name = (body["name"] as? JsonPrimitive)?.contentOrNull?.takeIf { it.isNotBlank() } ?: "A scheduled payment"
            val amount = body["amount"]
            val due = DueSchedule("${record.recordId}@$next", record.recordId, name, next, (amount as? JsonPrimitive)?.longOrNull)
            due to isIncome(amount)
        }.sortedBy { it.first.date }

private fun isIncome(amount: JsonElement?): Boolean =
    when (amount) {
        is JsonPrimitive -> (amount.longOrNull ?: 0L) > 0L
        is JsonObject -> listOf("num1", "num2").all { ((amount[it] as? JsonPrimitive)?.longOrNull ?: 0L) > 0L }
        else -> false
    }

/** The schedules in [due] not yet announced under [key]; remembers [due] as announced. */
suspend fun unannouncedSchedules(
    preferences: AppPreferencesStore,
    key: String,
    due: List<DueSchedule>,
): List<DueSchedule> {
    val announced = preferences.announcedIds(key).orEmpty()
    preferences.putValue(key, due.joinToString(",") { it.key })
    return due.filterNot { it.key in announced }
}

/**
 * Schedules due from today through [NotificationPolicy.billLeadDays] days ahead that haven't been announced for that
 * date yet. A skipped or moved schedule announces again for its new date.
 */
suspend fun upcomingBillsAlert(
    repository: LocalBudgetRepository,
    preferences: AppPreferencesStore,
    budgetId: String,
    today: String,
    policy: NotificationPolicy,
    formatAmount: (Long) -> String,
): LocalAlert? {
    val due = dueBills(repository, budgetId, today, ActualDates.addDays(today, policy.billLeadDays))
    val fresh = unannouncedSchedules(preferences, "internal:announced-bills:$budgetId", due)
    if (fresh.isEmpty()) return null
    val message =
        if (fresh.size == 1) {
            val only = fresh.single()
            val money =
                only.amountMinor
                    ?.takeUnless { policy.hideAmounts }
                    ?.let { " for ${formatAmount(kotlin.math.abs(it))}" }
                    .orEmpty()
            "${only.name} is due soon$money."
        } else {
            "${fresh[0].name} and ${fresh.size - 1} more are due in the next ${policy.billLeadDays} days."
        }
    return LocalAlert(
        AlertKind.UPCOMING_BILLS,
        "Upcoming bills",
        message,
        urgent =
            policy.timeSensitiveBills && fresh.any { it.date == today },
    )
}

internal suspend fun AppPreferencesStore.announcedIds(key: String): Set<String>? =
    read()[key]
        ?.split(',')
        ?.filter(String::isNotEmpty)
        ?.toSet()

/** Bank links whose last sync failed and that haven't been announced since they started failing. */
suspend fun bankSyncFailureAlert(
    preferences: AppPreferencesStore,
    budgetId: String,
    failingAccounts: List<String>,
    policy: NotificationPolicy,
    minuteOfDay: Int,
): LocalAlert? {
    val key = "internal:announced-bank-failures:$budgetId"
    val announced =
        preferences
            .read()[key]
            .orEmpty()
            .split('\n')
            .filter(String::isNotEmpty)
            .toSet()
    val held = policy.holds(AlertKind.BANK_SYNC_FAILURE, minuteOfDay)
    preferences.putValue(key, failingAccounts.filter { !held || it in announced }.joinToString("\n"))
    val fresh = if (policy.allows(AlertKind.BANK_SYNC_FAILURE, minuteOfDay)) failingAccounts.filterNot { it in announced } else emptyList()
    if (fresh.isEmpty()) return null
    val message =
        if (fresh.size == 1) {
            "${fresh.single()} couldn’t sync with its bank. Open Bank connections to fix it."
        } else {
            "${fresh.size} accounts couldn’t sync with their banks. Open Bank connections to fix them."
        }
    return LocalAlert(AlertKind.BANK_SYNC_FAILURE, "Bank sync failed", message)
}

internal fun BudgetRecordEntity.body(): JsonObject? =
    runCatching { Json.parseToJsonElement(localJson ?: remoteJson ?: "") as? JsonObject }.getOrNull()
