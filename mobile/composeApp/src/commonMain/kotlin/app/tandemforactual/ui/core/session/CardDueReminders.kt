package app.tandemforactual.ui.core.session

import app.tandemforactual.data.actual.ActualDates
import app.tandemforactual.data.database.TandemDatabase
import app.tandemforactual.data.planning.DebtKind
import app.tandemforactual.data.planning.DebtTerms
import app.tandemforactual.data.planning.PlanningCipher
import app.tandemforactual.data.planning.PlanningStore
import app.tandemforactual.data.planning.debtTerms
import app.tandemforactual.data.store.AlertKind
import app.tandemforactual.data.store.AppPreferencesStore
import app.tandemforactual.data.store.LocalAlert
import app.tandemforactual.data.store.LocalBudgetRepository
import app.tandemforactual.data.store.NotificationPolicy
import app.tandemforactual.data.store.ReadingOnly
import app.tandemforactual.data.store.findRecords
import app.tandemforactual.ui.core.ACCOUNT_RECORD
import app.tandemforactual.ui.core.BALANCE_CURRENT_COLUMN
import app.tandemforactual.ui.core.format.UiText
import app.tandemforactual.ui.core.format.daysInMonth
import app.tandemforactual.ui.core.format.displayTransactionDate
import app.tandemforactual.ui.core.format.load
import app.tandemforactual.ui.core.format.monthIdOf
import app.tandemforactual.ui.core.format.pluralUiText
import app.tandemforactual.ui.core.format.uiText
import app.tandemforactual.ui.core.state.longValue
import app.tandemforactual.ui.core.state.recordBody
import app.tandemforactual.ui.core.state.recordName
import app.tandemforactual.ui.generated.resources.Res
import app.tandemforactual.ui.generated.resources.session_card_due_many
import app.tandemforactual.ui.generated.resources.session_card_due_one
import app.tandemforactual.ui.generated.resources.session_card_due_one_owed
import app.tandemforactual.ui.generated.resources.session_card_due_title
import app.tandemforactual.ui.generated.resources.session_card_due_unnamed
import kotlinx.coroutines.flow.first
import org.jetbrains.compose.resources.getString

/** A credit card's next payment: [owedMinor] is what the card owes now. */
internal data class CardDue(
    val accountId: String,
    val name: String,
    val date: String,
    val owedMinor: Long,
) {
    val key: String get() = "$accountId@$date"
}

/** The next date on or after [today] that falls on [dueDay], moved to the month's last day when it is shorter. */
internal fun nextDueDate(
    dueDay: Int,
    today: String,
): String {
    fun on(monthId: String) = "$monthId-${dueDay.coerceAtMost(daysInMonth(monthId) ?: dueDay).toString().padStart(2, '0')}"
    val month = monthIdOf(today)
    val thisMonth = on(month)
    return if (thisMonth >= today) {
        thisMonth
    } else {
        on(monthIdOf(ActualDates.addDays("$month-28", DAYS_FROM_28TH_INTO_NEXT_MONTH)))
    }
}

private const val DAYS_FROM_28TH_INTO_NEXT_MONTH = 7

/** Cards with a due day and a balance owed whose next payment falls within [leadDays] of [today], soonest first. */
internal fun cardsDue(
    terms: List<DebtTerms>,
    accounts: Map<String, Pair<String, Long?>>,
    today: String,
    leadDays: Int,
): List<CardDue> {
    val through = ActualDates.addDays(today, leadDays)
    return terms
        .filter { it.kind == DebtKind.CARD }
        .mapNotNull { term ->
            val dueDay = term.dueDay ?: return@mapNotNull null
            val (name, balance) = accounts[term.accountId] ?: return@mapNotNull null
            val owed = -(balance ?: 0L)
            val date = nextDueDate(dueDay, today)
            CardDue(term.accountId, name, date, owed).takeIf { owed > 0 && date <= through }
        }.sortedBy { it.date }
}

/** Reminders for card payments coming up, for background sync on either platform. */
object CardDueReminders {
    /** The cards due soon that haven't been announced for that date yet, or null when there are none. */
    suspend fun alert(
        database: TandemDatabase,
        planningDatabase: TandemDatabase,
        planningKeys: DeviceCredentialStore?,
        repository: LocalBudgetRepository,
        budgetId: String,
        today: String,
        policy: NotificationPolicy,
        formatAmount: (Long) -> String,
    ): LocalAlert? {
        val key = PlanningKeyring(planningKeys).existingKey(budgetId) ?: return null
        val terms =
            PlanningStore(
                planningDatabase.planningRecordDao(),
                budgetId,
                PlanningCipher(key),
                writeLock = ReadingOnly,
            ) { 0L }.debtTerms().first()
        val unnamed = getString(Res.string.session_card_due_unnamed)
        val accounts =
            repository
                .findRecords(budgetId, ACCOUNT_RECORD)
                .associate { it.recordId to ((it.recordName() ?: unnamed) to it.recordBody()?.longValue(BALANCE_CURRENT_COLUMN)) }
        val due = cardsDue(terms, accounts, today, policy.billLeadDays)
        val store = AppPreferencesStore(database)
        val announcedKey = "internal:announced-card-due:$budgetId"
        val announced =
            store
                .read()[announcedKey]
                .orEmpty()
                .split(',')
                .toSet()
        store.putValue(announcedKey, due.joinToString(",") { it.key })
        val fresh = due.filterNot { it.key in announced }
        val message = cardDueMessage(fresh, policy.hideAmounts, formatAmount, policy::shownName)?.load(policy.hideNames) ?: return null
        return LocalAlert(AlertKind.CARD_DUE, getString(Res.string.session_card_due_title), message)
    }
}

internal fun cardDueMessage(
    fresh: List<CardDue>,
    hideAmounts: Boolean,
    formatAmount: (Long) -> String,
    shownName: (String) -> String = { it },
): UiText? {
    val first = fresh.firstOrNull()?.let { it.copy(name = shownName(it.name)) } ?: return null
    if (fresh.size > 1) return pluralUiText(Res.plurals.session_card_due_many, fresh.size - 1, first.name, fresh.size - 1)
    val date = displayTransactionDate(first.date)
    return if (hideAmounts) {
        uiText(Res.string.session_card_due_one, first.name, date)
    } else {
        uiText(Res.string.session_card_due_one_owed, first.name, formatAmount(first.owedMinor), date)
    }
}
