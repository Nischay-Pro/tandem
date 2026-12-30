package app.tandemforactual.data.actual

/** The lines of [parents] splits. The views compute `parent_id`, so only the table's own column is indexed. */
internal fun linesOf(parents: Int): String =
    "id IN (SELECT id FROM transactions WHERE parent_id IN (${List(parents) { "?" }.joinToString()})) AND parent_id IS NOT NULL"

/** A transaction and, if it is a split, its lines; takes the id three times. */
internal const val WITH_ITS_LINES =
    "id IN (SELECT id FROM transactions WHERE id = ? OR parent_id = ?) AND (id = ? OR parent_id IS NOT NULL)"
