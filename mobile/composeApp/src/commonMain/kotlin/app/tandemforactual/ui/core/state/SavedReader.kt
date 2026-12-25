package app.tandemforactual.ui.core.state

import androidx.compose.runtime.saveable.Saver

/** Reads a saved list field by field; a missing or wrongly typed field makes the whole read invalid instead of throwing. */
internal class SavedReader(
    private val values: List<*>,
) {
    private var index = 0
    var valid = true
        private set

    private fun next(): Any? {
        if (index >= values.size) valid = false
        return values.getOrNull(index++)
    }

    fun string(): String = (next() as? String) ?: "".also { valid = false }

    fun nullableString(): String? {
        val value = next()
        if (value != null && value !is String) valid = false
        return value as? String
    }

    fun bool(): Boolean = (next() as? Boolean) ?: false.also { valid = false }

    fun int(): Int = (next() as? Int) ?: 0.also { valid = false }

    fun long(): Long = (next() as? Long) ?: 0L.also { valid = false }

    fun nullableAny(): Any? = next()

    fun list(): List<*> = (next() as? List<*>) ?: emptyList<Any?>().also { valid = false }

    fun finished(): Boolean = valid && index == values.size
}

/** The value [read] builds from [saved], or null when [saved] is not a list of exactly the fields it reads. */
internal inline fun <T : Any> readSaved(
    saved: Any?,
    read: SavedReader.() -> T?,
): T? {
    val reader = SavedReader(saved as? List<*> ?: return null)
    val value = reader.read()
    return value.takeIf { reader.finished() }
}

/** This saver for [budgetId] only: what it saved carries the budget, and restoring under another budget gives nothing. */
internal fun <T : Any> Saver<T, Any>.forBudget(budgetId: String): Saver<T, Any> {
    val inner = this
    return Saver(
        save = { value -> with(inner) { save(value) }?.let { listOf(budgetId, it) } },
        restore = { saved ->
            readSaved(saved) {
                val saveBudget = string()
                val body = nullableAny()
                body.takeIf { saveBudget == budgetId }?.let(inner::restore)
            }
        },
    )
}
