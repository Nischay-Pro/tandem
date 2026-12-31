package app.tandemforactual.ui.core.session

/** The one encrypted budget allowed to sync in the background, with its password, as kept in a device-protected store. */
object BackgroundBudgetKey {
    fun encode(
        budgetId: String,
        password: String,
    ): String = "$budgetId\n$password"

    fun decode(value: String?): Pair<String, String>? =
        value
            ?.split('\n', limit = 2)
            ?.takeIf { it.size == 2 && it[0].isNotBlank() && it[1].isNotEmpty() }
            ?.let { it[0] to it[1] }

    /** Which budget the store holds a key for, or null when it holds none or can't be read. */
    fun budgetIn(store: DeviceCredentialStore?): String? = runCatching { decode(store?.read())?.first }.getOrNull()

    /** Whether the store was read and holds no key for [budgetId]; a read that fails proves nothing and returns false. */
    fun missingFor(
        store: DeviceCredentialStore?,
        budgetId: String,
    ): Boolean {
        if (store == null) return true
        val kept = runCatching { store.readUnlessLost() }.getOrElse { return false }
        return decode(kept)?.first != budgetId
    }
}

/** Forgets a kept budget password that no longer matches the one just used to unlock, because it changed in Actual. */
internal fun keptPasswordChanged(
    store: DeviceCredentialStore?,
    budgetId: String,
    password: String,
): Boolean {
    if (store == null || password.isBlank()) return false
    val kept = BackgroundBudgetKey.decode(runCatching { store.read() }.getOrNull()) ?: return false
    if (kept.first != budgetId || kept.second == password) return false
    return runCatching { store.clear() }.isSuccess
}
