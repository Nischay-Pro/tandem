package app.tandemforactual.data.actual

import androidx.sqlite.SQLITE_DATA_BLOB
import androidx.sqlite.SQLITE_DATA_FLOAT
import androidx.sqlite.SQLITE_DATA_INTEGER
import androidx.sqlite.SQLITE_DATA_NULL
import androidx.sqlite.SQLiteConnection
import androidx.sqlite.SQLiteStatement
import androidx.sqlite.execSQL

typealias Row = Map<String, Any?>

/** Thin access to an Actual `db.sqlite`. Values come back as Long, Double, String, ByteArray or null. */
class ActualDatabase(
    private val connection: SQLiteConnection,
) {
    private var depth = 0

    /** What this budget's server does in a month too short for a date; null until its Actual release is known. */
    var shortMonths: ShortMonths? = null

    /** [ActualRelease.percentSplitsAddUp] of the release this budget's edits follow; off until that is first set. */
    var percentSplitsAddUp = false
    private var closed = false
    private val statements = LinkedHashMap<String, SQLiteStatement>()

    init {
        connection.execSQL("PRAGMA busy_timeout = 10000")
        connection.execSQL("PRAGMA temp_store = MEMORY")
        runCatching {
            connection.execSQL("PRAGMA journal_mode = WAL")
            connection.execSQL("PRAGMA synchronous = NORMAL")
            connection.execSQL("PRAGMA cache_size = -8000")
        }
    }

    fun query(
        sql: String,
        vararg args: Any?,
    ): List<Row> =
        withStatement(sql, args) { statement ->
            val rows = mutableListOf<Row>()
            while (statement.step()) {
                val row = LinkedHashMap<String, Any?>()
                for (i in 0 until statement.getColumnCount()) row[statement.getColumnName(i)] = read(statement, i)
                rows += row
            }
            rows
        }

    fun first(
        sql: String,
        vararg args: Any?,
    ): Row? = query(sql, *args).firstOrNull()

    fun execute(
        sql: String,
        vararg args: Any?,
    ) {
        withStatement(sql, args) { statement ->
            var stepping = true
            while (stepping) stepping = statement.step()
        }
    }

    fun <T> transaction(block: () -> T): T {
        if (depth > 0) {
            depth++
            try {
                return block()
            } finally {
                depth--
            }
        }
        connection.execSQL("BEGIN IMMEDIATE")
        depth = 1
        var committed = false
        try {
            val result = block()
            connection.execSQL("COMMIT")
            committed = true
            return result
        } finally {
            if (!committed && connection.inTransaction()) connection.execSQL("ROLLBACK")
            depth = 0
        }
    }

    fun close() {
        if (closed) return
        closed = true
        statements.values.forEach(SQLiteStatement::close)
        statements.clear()
        runCatching { connection.execSQL("PRAGMA wal_checkpoint(TRUNCATE)") }
        connection.close()
    }

    private fun <T> withStatement(
        sql: String,
        args: Array<out Any?>,
        block: (SQLiteStatement) -> T,
    ): T {
        val statement = statements.remove(sql) ?: connection.prepare(sql)
        var finished = false
        val result =
            try {
                bind(statement, args)
                block(statement).also {
                    statement.reset()
                    statement.clearBindings()
                    finished = true
                }
            } finally {
                if (!finished) statement.close()
            }
        statements[sql] = statement
        if (statements.size > STATEMENT_CACHE_SIZE) statements.remove(statements.keys.first())?.close()
        return result
    }

    private fun bind(
        statement: SQLiteStatement,
        args: Array<out Any?>,
    ) {
        args.forEachIndexed { index, value ->
            val i = index + 1
            when (value) {
                null -> statement.bindNull(i)
                is String -> statement.bindText(i, value)
                is Boolean -> statement.bindLong(i, if (value) 1 else 0)
                is Int -> statement.bindLong(i, value.toLong())
                is Long -> statement.bindLong(i, value)
                is Double -> statement.bindDouble(i, value)
                is ByteArray -> statement.bindBlob(i, value)
                else -> throw IllegalArgumentException("unsupported argument ${value::class}")
            }
        }
    }

    private fun read(
        statement: SQLiteStatement,
        index: Int,
    ): Any? =
        when (statement.getColumnType(index)) {
            SQLITE_DATA_NULL -> null
            SQLITE_DATA_INTEGER -> statement.getLong(index)
            SQLITE_DATA_FLOAT -> statement.getDouble(index)
            SQLITE_DATA_BLOB -> statement.getBlob(index)
            else -> statement.getText(index)
        }
}

private const val STATEMENT_CACHE_SIZE = 32

internal fun ActualDatabase.booleanPref(
    name: String,
    default: Boolean,
): Boolean = (first("SELECT value FROM preferences WHERE id = ?", name)?.get("value") as String?)?.let { it == "true" } ?: default
