package app.tandemforactual.data.queued

import app.tandemforactual.data.actual.ActualMonths
import app.tandemforactual.data.database.BudgetRecordEntity
import kotlinx.serialization.json.JsonObject

/**
 * What the queued edits change in the shown month once they sync. [edits] are the month's own replayed edits, [incoming]
 * what each category's figures gain, from the categories deleted into it and from earlier months' edits carried in,
 * [deleted] the categories queued deletes take out, and the other figures how the month's summary changes, with
 * [totals] the change to the envelope sheet's budgeted, spent and balance totals.
 */
class MonthChanges(
    val edits: MonthEdits = MonthEdits(),
    val incoming: Map<String, TransferredFigures> = emptyMap(),
    val toBudgetMinor: Long = 0L,
    val incomeAvailableMinor: Long = 0L,
    val lastMonthOverspentMinor: Long = 0L,
    val totals: TotalsChange = TotalsChange(0L, 0L, 0L),
    val totalIncomeMinor: Long = 0L,
    val deleted: Set<String> = emptySet(),
)

/** A month with nothing queued. */
val noMonthChanges = MonthChanges()

private val carriedEditKinds =
    setOf(
        QueuedEditKind.SET_CATEGORY_AMOUNT,
        QueuedEditKind.SET_CATEGORY_CARRYOVER,
        QueuedEditKind.APPLY_BUDGET_TEMPLATE,
        QueuedEditKind.APPLY_GOAL_TEMPLATES,
        QueuedEditKind.MOVE_BUDGET_MONEY,
    )

/**
 * The first month the walk for [monthId] needs: null when no queued edit or waiting [activity] reaches it from an earlier
 * month, the first month on this device when a delete is queued, as Actual's delete changes every month, else the
 * earliest month with a queued budget or rollover edit or waiting activity, or that a queued Copy last month copies.
 */
fun monthWalkStart(
    edits: List<QueuedBudgetEdit>,
    monthId: String,
    activity: WaitingActivity = WaitingActivity(),
): String? {
    if (edits.any { it.kind in deleteKinds }) return ""
    return (edits.mapNotNull { it.firstMonthRead(monthId) } + listOfNotNull(activity.startBefore(monthId))).minOrNull()
}

private fun QueuedBudgetEdit.firstMonthRead(monthId: String): String? {
    val month = month ?: return null
    return when (kind) {
        QueuedEditKind.COPY_BUDGET_MONTH -> ActualMonths.add(month, -1).takeIf { month <= monthId }
        in carriedEditKinds -> month.takeIf { it < monthId }
        else -> null
    }
}

/** The months of [history] from [monthWalkStart] to before [monthId], oldest first, by id, then [month] itself. */
fun walkMonths(
    history: List<BudgetRecordEntity>,
    monthId: String,
    month: JsonObject,
    edits: List<QueuedBudgetEdit>,
    activity: WaitingActivity,
): List<Pair<String, JsonObject>> {
    val start = monthWalkStart(edits, monthId, activity) ?: return listOf(monthId to month)
    return history
        .filter { it.recordId >= start && it.recordId < monthId }
        .sortedBy { it.recordId }
        .mapNotNull { record -> record.monthBody()?.let { record.recordId to it } } + (monthId to month)
}

/**
 * Walks [months], the last one shown, as Actual's sheet runs once [edits] sync. Each spending category's leftover is its
 * budget, its spending and what it carries in: last month's leftover in full when it rolls over, else only when
 * positive in an envelope budget and not at all in a tracking one. A tracking budget's income has a leftover too, its
 * budget less what it received. A delete with a transfer category merges the deleted categories into it, its budget set
 * in every month as Actual's doTransfer sets it, and a delete without one drops the category from every total. An envelope budget's To Budget changes by the budgets and the overspending that doesn't roll
 * over, month after month.
 *
 * Actual applies queued edits in the order they were made, so a hold or a move out of To Budget is capped by To Budget
 * as the edits queued before it leave it, whatever month those are for, and Copy last month copies last month's budgets
 * as those edits leave them. [pendingCategories] are categories waiting to be created, by group, and [groupIds] the
 * groups queued moves put categories in. [activity] is what waiting transactions add to each month's spending, which
 * the walk counts as Actual's sheet does once they sync.
 */
fun monthChanges(
    months: List<Pair<String, JsonObject>>,
    edits: List<QueuedBudgetEdit>,
    pendingCategories: Map<String, String>,
    groupIds: Map<String, String>,
    envelope: Boolean,
    activity: WaitingActivity = WaitingActivity(),
): MonthChanges = eachMonthChanges(months, edits, pendingCategories, groupIds, envelope, activity).last()

/**
 * What [monthChanges] gives for each of [months], oldest first, in one walk: every month lists the same categories, so
 * each month reads as the walk that ends on it.
 */
fun eachMonthChanges(
    months: List<Pair<String, JsonObject>>,
    edits: List<QueuedBudgetEdit>,
    pendingCategories: Map<String, String>,
    groupIds: Map<String, String>,
    envelope: Boolean,
    activity: WaitingActivity,
): List<MonthChanges> {
    val queued = edits.withoutUndoneDeletes()
    val reached = ReachedAmounts()
    val setup = WalkSetup(pendingCategories, groupIds, envelope, activity, reached)

    fun walkTo(
        monthId: String?,
        reachedEdits: List<QueuedBudgetEdit>,
    ): MonthChanges? {
        val upTo = months.takeWhile { (id, _) -> id <= monthId.orEmpty() }
        val last = upTo.lastOrNull()?.takeIf { it.first == monthId } ?: return null
        return MonthWalk(reachedEdits, setup, last.second).run(upTo).last()
    }
    queued.forEachIndexed { index, edit ->
        if (edit.capped()) walkTo(edit.month, queued.take(index + 1))
        val (copiedId, copiedMonth) = months.dropLast(1).firstOrNull { it.first == edit.copiedMonth() } ?: return@forEachIndexed
        walkTo(copiedId, queued.take(index))?.let { reached.copies[edit.operationId] = edit.copied(copiedMonth, it) }
    }
    return MonthWalk(queued, setup, months.last().second).run(months)
}

private fun QueuedBudgetEdit.copiedMonth(): String? =
    month?.takeIf { kind == QueuedEditKind.COPY_BUDGET_MONTH }?.let { ActualMonths.add(it, -1) }

/** What this Copy last month writes: each copied category's budget in [lastMonth] with [changes], the edits queued before it. */
private fun QueuedBudgetEdit.copied(
    lastMonth: JsonObject,
    changes: MonthChanges,
): Map<String, Long> {
    val synced = lastMonth.monthRows(emptyMap())
    return payload?.queuedCopiedCategories().orEmpty().associateWith { changes.edits.merged[it] ?: synced[it]?.assigned ?: 0L }
}

/** A synced month category; [waiting] is what waiting transactions add to its spending. */
private class MonthRow(
    val assigned: Long,
    val activity: Long,
    val balance: Long,
    val carryover: Boolean,
    val income: Boolean,
    val ownIncome: Boolean,
    val hidden: Boolean,
    val waiting: Long,
) {
    /** Actual's sign for activity in the balance: a tracking budget takes it off a category whose own flag says income. */
    fun sign(envelope: Boolean): Long = if (ownIncome && !envelope) -1L else 1L

    fun carryIn(envelope: Boolean): Long = balance - assigned - sign(envelope) * activity

    fun counted(envelope: Boolean): Boolean = income && (envelope || !hidden)
}

private fun JsonObject.monthRows(waiting: Map<String, Long>): Map<String, MonthRow> =
    objects(CATEGORY_GROUPS_FIELD)
        .flatMap { group ->
            group.objects(CATEGORIES_FIELD).mapNotNull { category ->
                val id = category.text(ID_FIELD) ?: return@mapNotNull null
                id to
                    MonthRow(
                        assigned = category.assignedMinor(),
                        activity = category.activityMinor(),
                        balance = category.balanceMinor(),
                        carryover = category.flag(CARRYOVER_FIELD) == true,
                        income = group.isIncomeGroup() == true,
                        ownIncome = category.flag(IS_INCOME_COLUMN) ?: (group.isIncomeGroup() == true),
                        hidden = category.isHiddenCategory(),
                        waiting = waiting[id] ?: 0L,
                    )
            }
        }.toMap()

private class Leftover(
    val leftover: Long,
    val carryover: Boolean,
    val carryIn: Long,
)

private class WalkedMonth(
    val rows: Map<String, MonthRow>,
    val edits: MonthEdits,
    val leftovers: Map<String, Leftover>,
    val overspent: Long,
    val income: Long,
    val budgeted: Long,
)

private class WalkSetup(
    val pendingCategories: Map<String, String>,
    val groupIds: Map<String, String>,
    val envelope: Boolean,
    val activity: WaitingActivity,
    val reached: ReachedAmounts,
)

private class MonthWalk(
    val queued: List<QueuedBudgetEdit>,
    setup: WalkSetup,
    shown: JsonObject,
) {
    val pendingCategories = setup.pendingCategories
    val groupIds = setup.groupIds
    val envelope = setup.envelope
    val activity = setup.activity
    val reached = setup.reached
    val homes = categoryHomes(shown, pendingCategories, groupIds)
    val deleted = deletedCategoryIds(queued, homes.groupOf)
    val transfers = pendingCategoryTransfers(queued, homes.groupOf).filterValues { it !in deleted }
    val gone = deleted - transfers.keys
    val parts = transfers.entries.groupBy({ it.value }, { it.key }).mapValues { (target, sources) -> sources.toSet() + target }
    val pendingRows = pendingCategories.keys - deleted
    private val pendingIncome =
        (queued.filter { it.kind in groupCreateKinds && it.income }.map { it.itemId } + homes.incomeGroupIds).toSet().let { groups ->
            pendingRows.filterTo(HashSet()) { homes.groupOf[it] in groups }
        }
    private var carried = 0L
    private var previous: WalkedMonth? = null

    /** A category waiting to be created, which [waiting] transactions already spend in. */
    fun pendingRow(
        id: String,
        waiting: Long,
    ): MonthRow {
        val income = id in pendingIncome
        return MonthRow(0L, 0L, 0L, carryover = false, income = income, ownIncome = income, hidden = false, waiting = waiting)
    }

    fun run(months: List<Pair<String, JsonObject>>): List<MonthChanges> =
        months.map { (monthId, month) ->
            val walked = walk(monthId, month)
            val changes = shown(walked)
            if (envelope) carried += walked.budgeted + walked.overspent + walked.income
            previous = walked
            changes
        }

    fun walk(
        monthId: String,
        month: JsonObject,
    ): WalkedMonth {
        val waiting = activity.of(monthId)
        val synced = month.monthRows(waiting)
        val rows = synced + (waiting.keys - synced.keys).filter { it in pendingRows }.associateWith { pendingRow(it, waiting.getValue(it)) }
        val overspent = previous?.takeIf { envelope }?.let { overspentChange(it) } ?: 0L
        val income = rows.entries.sumOf { (id, row) -> incomeChange(id, row, rows) }
        val monthHomes = categoryHomes(month, pendingCategories, groupIds)
        val edits = monthEdits(monthId, month, queued, monthHomes, carried + overspent + income, reached, waiting)
        val survivors =
            (rows.keys + parts.keys + edits.merged.keys)
                .filter { it !in gone && it !in transfers }
                .filterNot { envelope && (rows[it]?.income ?: (homes.groupOf[it] in homes.incomeGroupIds)) }
        val budgeted =
            rows.values.filterNot { it.income }.sumOf { it.assigned } - survivors.sumOf { edits.merged[it] ?: rows[it]?.assigned ?: 0L }
        val leftovers = survivors.mapNotNull { id -> leftover(id, rows, edits)?.let { id to it } }.toMap()
        return WalkedMonth(rows, edits, leftovers, overspent, income, budgeted)
    }

    /** What an income category adds to the month's income: where its spending lands once deleted, and whether that place counts. */
    fun incomeChange(
        id: String,
        row: MonthRow,
        rows: Map<String, MonthRow>,
    ): Long {
        if (!row.income) return 0L
        val before = if (row.counted(envelope)) row.activity else 0L
        val target = if (id in gone) null else transfers[id] ?: id
        val counts = target?.let { rows[it]?.counted(envelope) ?: (it in pendingIncome) } == true
        return (if (counts) row.activity + row.waiting else 0L) - before
    }

    fun leftover(
        id: String,
        rows: Map<String, MonthRow>,
        edits: MonthEdits,
    ): Leftover? {
        val present = (parts[id] ?: setOf(id)).mapNotNull(rows::get)
        if (present.isEmpty()) return null
        val carryIn =
            previous?.leftovers?.get(id)?.let { rolledOver(it.leftover, it.carryover, envelope) }
                ?: present.sumOf { it.carryIn(envelope) }
        val budget = edits.merged[id] ?: rows[id]?.assigned ?: 0L
        val carryover = (edits.carryovers[id] ?: rows[id]?.carryover) == true
        return Leftover(budget + present.sumOf { it.sign(envelope) * (it.activity + it.waiting) } + carryIn, carryover, carryIn)
    }

    fun overspentChange(before: WalkedMonth): Long {
        val edited = before.leftovers.values.sumOf { overspending(it.leftover, it.carryover) }
        return edited - before.rows.values.sumOf { if (it.income) 0L else overspending(it.balance, it.carryover) }
    }

    fun shown(month: WalkedMonth): MonthChanges {
        val rows = month.rows
        val carry =
            month.leftovers.mapValues { (id, left) ->
                left.carryIn - (parts[id] ?: setOf(id)).sumOf { rows[it]?.carryIn(envelope) ?: 0L }
            }
        val waiting = waitingIn(rows) { 1L }
        val balances = waitingIn(rows) { it.sign(envelope) }
        val merged =
            parts.mapValues { (target, all) ->
                val sources = (all - target).mapNotNull(rows::get)
                TransferredFigures(
                    sources.sumOf { it.assigned },
                    sources.sumOf { it.activity } + (waiting[target] ?: 0L),
                    sources.sumOf { it.balance } + (carry[target] ?: 0L) + (balances[target] ?: 0L),
                )
            }
        val totals = sheetTotals(rows, carry)
        val incoming =
            (carry.keys + waiting.keys)
                .associateWith { TransferredFigures(0L, waiting[it] ?: 0L, (carry[it] ?: 0L) + (balances[it] ?: 0L)) }
                .filterValues { it.activityMinor != 0L || it.balanceMinor != 0L }
        return MonthChanges(
            edits = month.edits,
            incoming = incoming + merged,
            toBudgetMinor = carried + month.overspent + month.income + totals.budgetedMinor,
            incomeAvailableMinor = carried + month.income,
            lastMonthOverspentMinor = month.overspent,
            totals = totals,
            totalIncomeMinor = month.income,
            deleted = deleted,
        )
    }

    /** What waiting transactions add to each category, times its [sign], a transfer category's with its deleted categories'. */
    fun waitingIn(
        rows: Map<String, MonthRow>,
        sign: (MonthRow) -> Long,
    ): Map<String, Long> {
        val waiting = rows.filterValues { it.waiting != 0L }.keys - gone - transfers.keys + parts.keys
        return waiting
            .associateWith { id -> (parts[id] ?: setOf(id)).mapNotNull(rows::get).sumOf { sign(it) * it.waiting } }
            .filterValues { it != 0L }
    }

    /**
     * How an envelope sheet's budgeted, spent and balance totals change: deleted categories leave them, and waiting
     * spending and what's carried in join them. A tracking sheet's follow its shown categories instead.
     */
    fun sheetTotals(
        rows: Map<String, MonthRow>,
        carry: Map<String, Long>,
    ): TotalsChange {
        if (!envelope) return TotalsChange(0L, 0L, 0L)
        val goneRows = gone.mapNotNull(rows::get).filterNot { it.income }
        val spent = rows.filter { (id, row) -> !row.income && id !in gone }.values.sumOf { it.waiting }
        return TotalsChange(
            goneRows.sumOf { it.assigned },
            spent - goneRows.sumOf { it.activity },
            spent + carry.values.sum() - goneRows.sumOf { it.balance },
        )
    }
}

internal fun deletedCategoryIds(
    edits: List<QueuedBudgetEdit>,
    groupOf: Map<String, String>,
): Set<String> =
    edits.flatMapTo(mutableSetOf()) { edit ->
        when (edit.kind) {
            QueuedEditKind.DELETE_CATEGORY -> setOf(edit.itemId)
            QueuedEditKind.DELETE_CATEGORY_GROUP -> groupOf.filterValues { it == edit.itemId }.keys
            else -> emptySet()
        }
    }

private fun overspending(
    leftover: Long,
    carryover: Boolean,
): Long = if (carryover) 0L else minOf(0L, leftover)

private fun rolledOver(
    leftover: Long,
    carryover: Boolean,
    envelope: Boolean,
): Long = if (carryover || (envelope && leftover > 0)) leftover else 0L
