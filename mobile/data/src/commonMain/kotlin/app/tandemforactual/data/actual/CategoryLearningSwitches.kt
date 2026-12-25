package app.tandemforactual.data.actual

/** The two switches that decide whether Actual learns a payee's category: one for the whole budget and one for each payee. */
class CategoryLearningSwitches(
    private val writer: ActualWriter,
) {
    private val db get() = writer.db

    /** Learning is on unless the budget's `learn-categories` preference says otherwise. */
    fun enabled(): Boolean = db.booleanPref(LEARN_CATEGORIES_PREFERENCE, true)

    fun setEnabled(on: Boolean) = writer.update("preferences", LEARN_CATEGORIES_PREFERENCE, mapOf("value" to on.toString()))

    fun payeeLearns(payeeId: String): Boolean {
        val flag = db.first("SELECT learn_categories FROM payees WHERE id = ? AND tombstone = 0", payeeId)?.get("learn_categories")
        return (flag as Number?)?.toLong() == 1L
    }

    fun setPayeeLearns(
        payeeId: String,
        on: Boolean,
    ) = writer.update("payees", payeeId, mapOf("learn_categories" to if (on) 1L else 0L))
}
