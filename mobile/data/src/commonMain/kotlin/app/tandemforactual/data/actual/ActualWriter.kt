package app.tandemforactual.data.actual

/** Writes to an Actual database the way Actual's `db.insert`, `db.update` and `db.delete_` do: one message per field. */
class ActualWriter(
    val store: ActualMessageStore,
    val clock: StoredClock,
    private val now: () -> Long,
    private val newId: () -> String,
) {
    val db: ActualDatabase get() = store.db

    private var moment: Long? = null
    private var batchDepth = 0
    private var clockUnsaved = false
    private var group: Pair<String, Long>? = null

    fun uuid(): String = newId()

    fun nowMillis(): Long = now()

    fun insert(
        table: String,
        row: Map<String, Any?>,
    ): String {
        val id = row["id"] as String? ?: newId()
        send(table, id, row.filterKeys { it != "id" })
        return id
    }

    fun update(
        table: String,
        id: String,
        fields: Map<String, Any?>,
    ) = send(table, id, fields)

    fun delete(
        table: String,
        id: String,
    ) = send(table, id, mapOf("tombstone" to 1L))

    fun <T> batch(block: () -> T): T {
        val timestamp = clock.clock.timestamp
        val merkle = clock.merkle
        var applied = false
        try {
            return atOneMoment { db.transaction { savingClockOnce(block) } }.also { applied = true }
        } finally {
            if (!applied) {
                clock.clock.timestamp = timestamp
                clock.merkle = merkle
            }
        }
    }

    private fun <T> savingClockOnce(block: () -> T): T {
        batchDepth++
        try {
            val result = block()
            if (batchDepth == 1 && clockUnsaved) store.saveClock(clock)
            return result
        } finally {
            if (--batchDepth == 0) clockUnsaved = false
        }
    }

    /**
     * Stamps everything [block] writes with the same millisecond, so one edit reads as one change in the history even
     * when it takes longer than a millisecond. The clock's counter keeps the messages in order.
     */
    fun <T> atOneMoment(block: () -> T): T {
        if (moment != null) return block()
        moment = now()
        return try {
            block()
        } finally {
            moment = null
        }
    }

    /**
     * Stamps [block] with the moment the last write of [key] used, while nothing else has written since, so a bulk
     * action sent one write at a time still reads as one change in the history.
     */
    fun <T> inGroup(
        key: String?,
        block: () -> T,
    ): T {
        val last = group
        val pinned =
            last?.second?.takeIf {
                key != null && last.first == key && moment == null && clock.clock.timestamp.millis == it && now() - it < GROUP_WINDOW_MILLIS
            }
        val result =
            if (pinned == null) {
                block()
            } else {
                moment = pinned
                try {
                    block()
                } finally {
                    moment = null
                }
            }
        group = key?.let { it to clock.clock.timestamp.millis }
        return result
    }

    /** The moment to stamp with, moved on a millisecond once its counter is full so a large batch can't overflow it. */
    private fun nextMillis(): Long {
        var pinned = moment ?: return now()
        val last = clock.clock.timestamp
        if (last.millis >= pinned && last.counter >= ActualTimestamp.MAX_COUNTER) {
            pinned = last.millis + 1
            moment = pinned
        }
        return pinned
    }

    private fun send(
        table: String,
        id: String,
        fields: Map<String, Any?>,
    ) {
        if (fields.isEmpty()) return
        val messages =
            fields.map { (column, value) ->
                CrdtMessage(clock.clock.send(nextMillis()), table, id, column, CrdtValue.of(value))
            }
        store.apply(messages, clock, deferUnknownSchema = false, save = batchDepth == 0)
        if (batchDepth > 0) clockUnsaved = true
    }

    private companion object {
        const val GROUP_WINDOW_MILLIS = 10 * 60 * 1_000L
    }
}

/** A transaction in Actual's public field names, as `db.insertTransaction` accepts it. */
internal object TransactionSchema {
    private val internal =
        mapOf(
            "is_parent" to "isParent",
            "is_child" to "isChild",
            "account" to "acct",
            "imported_id" to "financial_id",
            "imported_payee" to "imported_description",
            "transfer_id" to "transferred_id",
            "payee" to "description",
        )
    private val booleans = setOf("is_parent", "is_child", "starting_balance_flag", "cleared", "reconciled", "tombstone")
    private val fields =
        setOf(
            "id",
            "is_parent",
            "is_child",
            "parent_id",
            "account",
            "category",
            "amount",
            "payee",
            "notes",
            "date",
            "imported_id",
            "error",
            "imported_payee",
            "starting_balance_flag",
            "transfer_id",
            "sort_order",
            "cleared",
            "reconciled",
            "tombstone",
            "schedule",
            "raw_synced_data",
        )

    fun forInsert(
        transaction: Map<String, Any?>,
        now: Long,
    ): Map<String, Any?> {
        val row = LinkedHashMap(transaction)
        if (row["amount"] == null) row["amount"] = 0L
        if (row["sort_order"] == null) row["sort_order"] = now
        if (row["cleared"] == null) row["cleared"] = true
        if (row["reconciled"] == null) row["reconciled"] = false
        require(row["account"] != null) { requiredField("account") }
        require(row["date"] != null) { requiredField("date") }
        return conform(row, skipNull = true)
    }

    fun forUpdate(fields: Map<String, Any?>): Map<String, Any?> = conform(fields, skipNull = false)

    private fun conform(
        row: Map<String, Any?>,
        skipNull: Boolean,
    ): Map<String, Any?> {
        val out = LinkedHashMap<String, Any?>()
        for ((field, value) in row.filterKeys { !it.startsWith("_") }) {
            require(field in fields) { "Field \"$field\" does not exist on table transactions" }
            if (!skipNull || value != null) out[internal[field] ?: field] = conformed(field, value)
        }
        return out
    }

    private fun conformed(
        field: String,
        value: Any?,
    ): Any? =
        when {
            field in booleans -> {
                if (truthy(value)) 1L else 0L
            }

            field == "date" && value != null -> {
                val date = value as String
                require(Regex("""^\d{4}-\d{2}-\d{2}$""").matches(date) && date >= "1995-01-01") { "Invalid date: $date" }
                ActualMonths.dateInt(date)
            }

            else -> {
                value
            }
        }

    private fun requiredField(field: String): String = """"$field" is required for table "transactions""""
}
