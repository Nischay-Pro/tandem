package app.tandemforactual.ui.core.state

private const val SNAPSHOT_PARTS = 3

/**
 * What the open forms of a budget hold, kept so the system can restore them after it ends the app's process. A form
 * belongs to the budget it was opened in, and never holds a password, token or passphrase.
 */
internal class FormSnapshots {
    private val held = mutableMapOf<String, Pair<String, List<Any?>>>()
    private val restored = mutableSetOf<String>()

    fun put(
        id: String,
        budgetId: String,
        values: List<Any?>,
    ) {
        held[id] = budgetId to values
        restored.remove(id)
    }

    /** The values saved for [id] under [budgetId], handed over once; a form of another budget is dropped. */
    fun take(
        id: String,
        budgetId: String,
    ): List<Any?>? {
        restored.remove(id)
        return held.remove(id)?.takeIf { it.first == budgetId }?.second
    }

    /** Forgets what the system restored and no screen has taken, so no sheet opens by itself later. */
    fun dropUntaken() {
        restored.forEach(held::remove)
        restored.clear()
    }

    fun drop(id: String) {
        held.remove(id)
    }

    fun clear() {
        held.clear()
        restored.clear()
    }

    fun isEmpty(): Boolean = held.isEmpty()

    fun encode(): List<List<Any?>> = held.map { (id, entry) -> listOf(id, entry.first, entry.second) }

    fun restore(
        saved: Any?,
        budgetId: String,
    ) {
        (saved as? List<*>)?.forEach { entry ->
            val parts = entry as? List<*>
            if (parts?.size == SNAPSHOT_PARTS && parts[1] == budgetId) {
                val id = parts[0] as? String
                val values = parts[2] as? List<*>
                if (id != null && values != null) {
                    held[id] = budgetId to values
                    restored += id
                }
            }
        }
    }
}
