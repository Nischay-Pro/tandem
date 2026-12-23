package app.tandemforactual.data.store

import app.tandemforactual.data.database.OutboxOperationEntity
import kotlin.test.Test
import kotlin.test.assertEquals

/**
 * Every order of up to three waiting changes to a synced split of 30 in Rent and 20 in Gifts, each change to it or to
 * a part, counts what the split adds up to once everything has synced, less what it added up to before.
 */
class WaitingSplitOrdersTest {
    @Test
    fun everyOrderOfChangesToASplitAndItsPartsCountsWhatActualEndsWith() {
        val orders =
            (1..MAX_CHANGES)
                .fold(listOf(emptyList<Step>())) { shorter, _ ->
                    shorter + shorter.flatMap { order -> Step.entries.filter { it !in order }.map { order + it } }
                }.distinct()
                .filter { it.isNotEmpty() && it.size <= MAX_CHANGES }
        for (order in orders) {
            var split = SplitState.ORIGINAL
            val writes = mutableListOf<OutboxOperationEntity>()
            for ((index, step) in order.withIndex()) {
                if (!step.applies(split)) break
                val after = step.apply(split)
                if (step == Step.DELETE_SPLIT) writes.replaceAll { if (it.action == "DELETE") it.copy(status = "discarded") else it }
                writes += step.write(after, at = index + 2L)
                split = after
            }
            withStoredBudget(RECORDS) { repository ->
                writes.forEach { repository.database.outboxDao().put(it) }
                assertEquals(split.difference(), repository.waitingActivityTotal("budget").months, order.toString())
            }
        }
    }

    private data class Line(
        val category: String,
        val amount: Long,
    )

    private data class SplitState(
        val lines: Map<String, Line>,
        val account: String,
        val gone: Boolean,
    ) {
        fun json() =
            """{"id":"t","date":"2026-11-10","account":"$account","isParent":true,"subtransactions":[""" +
                lines.keys.joinToString(",") { line(it) } + "]}"

        fun line(id: String): String {
            val line = lines.getValue(id)
            return """{"id":"$id","date":"2026-11-10","account":"$account","category":"${line.category}",""" +
                """"amount":${line.amount},"isChild":true,"parentId":"t"}"""
        }

        fun totals(): Map<String, Long> =
            if (gone || account == "brokerage") {
                emptyMap()
            } else {
                lines.values.groupBy { it.category }.mapValues { (_, lines) -> lines.sumOf { it.amount } }
            }

        fun difference(): Map<String, Map<String, Long>> {
            val before = ORIGINAL.totals()
            val after = totals()
            val changed = (before.keys + after.keys).associateWith { (after[it] ?: 0L) - (before[it] ?: 0L) }.filterValues { it != 0L }
            return if (changed.isEmpty()) emptyMap() else mapOf("2026-11" to changed)
        }

        companion object {
            val ORIGINAL = SplitState(linkedMapOf(RENT to Line("rent", 3_000L), GIFTS to Line("gifts", 2_000L)), "checking", gone = false)
        }
    }

    private enum class Step {
        RECATEGORIZE_PART,
        CHANGE_PART_AMOUNT,
        DELETE_PART,
        EDIT_LINES,
        MOVE_OFF_BUDGET,
        DELETE_SPLIT,
        ;

        fun applies(split: SplitState) = !split.gone && (this != DELETE_PART || GIFTS in split.lines)

        fun apply(split: SplitState): SplitState =
            when (this) {
                RECATEGORIZE_PART -> {
                    split.copy(lines = split.lines + (RENT to split.lines.getValue(RENT).copy(category = "travel")))
                }

                CHANGE_PART_AMOUNT -> {
                    split.copy(lines = split.lines + (RENT to split.lines.getValue(RENT).copy(amount = 4_000L)))
                }

                DELETE_PART -> {
                    split.copy(lines = split.lines - GIFTS)
                }

                EDIT_LINES -> {
                    split.copy(
                        lines =
                            split.lines.mapValues { (id, line) ->
                                if (id ==
                                    RENT
                                ) {
                                    line.copy(category = "books")
                                } else {
                                    line.copy(amount = 2_500L)
                                }
                            },
                    )
                }

                MOVE_OFF_BUDGET -> {
                    split.copy(account = "brokerage")
                }

                DELETE_SPLIT -> {
                    split.copy(gone = true)
                }
            }

        fun write(
            after: SplitState,
            at: Long,
        ): OutboxOperationEntity =
            when (this) {
                RECATEGORIZE_PART, CHANGE_PART_AMOUNT -> change(RENT, "UPDATE", SplitState.ORIGINAL.line(RENT), after.line(RENT), at)
                DELETE_PART -> change(GIFTS, "DELETE", SplitState.ORIGINAL.line(GIFTS), null, at)
                EDIT_LINES, MOVE_OFF_BUDGET -> change("t", "UPDATE", SplitState.ORIGINAL.json(), after.json(), at)
                DELETE_SPLIT -> change("t", "DELETE", SplitState.ORIGINAL.json(), null, at)
            }
    }

    private companion object {
        const val MAX_CHANGES = 3
        const val RENT = "rent-line"
        const val GIFTS = "gifts-line"

        val RECORDS =
            listOf(
                storedRecord("account", "checking", """{"id":"checking","name":"Checking"}"""),
                storedRecord("account", "brokerage", """{"id":"brokerage","name":"Brokerage","offbudget":true}"""),
                storedRecord("transaction", "t", SplitState.ORIGINAL.json()),
            )

        fun change(
            recordId: String,
            action: String,
            base: String,
            after: String?,
            at: Long,
        ) = OutboxOperationEntity(
            operationId = "op-$at",
            idempotencyKey = "key-$at",
            budgetId = "budget",
            recordType = "transaction",
            recordId = recordId,
            action = action,
            baseRevision = "r-$recordId",
            baseSnapshotJson = base,
            patchJson = "{}",
            optimisticJson = after,
            optimisticRecordDate = null,
            optimisticAccountId = null,
            optimisticCategoryId = null,
            optimisticPayeeId = null,
            optimisticAmountMinor = null,
            optimisticBudgetMonth = null,
            status = "queued",
            attemptCount = 0,
            serverOperationId = null,
            lastErrorCode = null,
            createdAtEpochMs = at,
            updatedAtEpochMs = at,
        )
    }
}
