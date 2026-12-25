package app.tandemforactual.data.actual

import androidx.sqlite.driver.bundled.BundledSQLiteDriver

internal fun memoryDb() = ActualDatabase(BundledSQLiteDriver().open(":memory:"))

internal fun crdtDb(): ActualMessageStore {
    val db = memoryDb()
    db.execute(
        "CREATE TABLE messages_crdt (id INTEGER PRIMARY KEY, timestamp TEXT NOT NULL UNIQUE, dataset TEXT, row TEXT, column TEXT, value BLOB)",
    )
    db.execute("CREATE TABLE messages_clock (id INTEGER PRIMARY KEY, clock TEXT)")
    db.execute("CREATE TABLE payees (id TEXT PRIMARY KEY, name TEXT, tombstone INTEGER DEFAULT 0)")
    return ActualMessageStore(db)
}

internal fun msg(
    ms: Long,
    dataset: String,
    column: String,
    value: CrdtValue,
    row: String = "p1",
) = CrdtMessage(ActualTimestamp(ms, 0, "0000000000000001"), dataset, row, column, value)

internal fun ActualMessageStore.messagesSince(since: String): List<CrdtMessage> {
    val all = mutableListOf<CrdtMessage>()
    var bound = since
    while (true) {
        val page = messagePage(bound, 1_000)
        all += page.map { it.second }
        if (page.size < 1_000) return all
        bound = page.last().first
    }
}
