package app.tandemforactual.ui.core.session.budget

/** What sending one queued edit produced: whether Actual applied it, and the ids Actual gave anything it created. */
internal class Dispatched(
    val moved: Boolean,
    val categoryGroupId: String? = null,
    val categoryId: String? = null,
    val payeeId: String? = null,
    val accountId: String? = null,
)
