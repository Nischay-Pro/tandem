package app.tandemforactual.ui.design.icons

/** Keeps the [limit] most recently used values, dropping the least recently used beyond that. Used from one thread. */
internal class RecentCache<K, V>(
    private val limit: Int,
) {
    private val values = LinkedHashMap<K, V>()

    fun get(key: K): V? {
        val value = values.remove(key) ?: return null
        values[key] = value
        return value
    }

    fun put(
        key: K,
        value: V,
    ) {
        values.remove(key)
        values[key] = value
        if (values.size > limit) values.remove(values.keys.first())
    }

    val size: Int get() = values.size
}
