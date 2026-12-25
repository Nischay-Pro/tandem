package app.tandemforactual.data.store

internal fun startOf(
    older: Boolean,
    dated: Boolean,
): ActivityScanKey =
    when {
        dated && older -> ActivityScanKey(AFTER_ANY_DATE, Double.MAX_VALUE, "")
        dated -> ActivityScanKey(BEFORE_ANY_DATE, -Double.MAX_VALUE, AFTER_ANY_DATE)
        older -> ActivityScanKey(null, Double.MAX_VALUE, "")
        else -> ActivityScanKey(null, -Double.MAX_VALUE, AFTER_ANY_DATE)
    }

/** Where reading from the top of the list in this direction begins: dated rows first going older, undated first going newer. */
internal fun firstKey(older: Boolean): ActivityScanKey = startOf(older, dated = older)

/** What the end of a run of rows leads to: the other kind of rows, or null when the list ends there. */
internal fun afterRun(
    older: Boolean,
    ofDated: Boolean,
): ActivityScanKey? = if (ofDated == older) startOf(older, dated = !ofDated) else null
