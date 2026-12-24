package app.tandemforactual.ui.core.state

/**
 * The forms whose write is on its way right now. The system may end the app before the write returns, so what is saved
 * says which forms were submitted: a restored sheet for one of them stays closed, and a second tap can never repeat the
 * change.
 */
internal class FormSubmissions {
    private val marked = mutableSetOf<String>()
    private val restored = mutableSetOf<String>()

    fun mark(id: String) {
        marked += id
    }

    fun clear(id: String) {
        marked -= id
    }

    /** Whether the system restored [id] as submitted; asked once, then forgotten. */
    fun consume(id: String): Boolean {
        marked -= id
        return restored.remove(id)
    }

    /** Forgets what the system restored and no screen asked about. */
    fun dropUntaken() {
        restored.clear()
    }

    fun clearAll() {
        marked.clear()
        restored.clear()
    }

    fun encode(budgetId: String): List<String> = if (marked.isEmpty()) emptyList() else listOf(budgetId) + marked.sorted()

    fun restore(
        saved: Any?,
        budgetId: String,
    ) {
        val ids = (saved as? List<*>)?.filterIsInstance<String>().orEmpty()
        if (ids.firstOrNull() == budgetId) restored += ids.drop(1)
    }
}
