package app.tandemforactual.ui.core.session

/** Which budgets have a vault on this device, asked once each; one that can't be told counts as having one. */
internal class StoredVaults(
    private val vault: EncryptedBudgetVault?,
) {
    private var known = emptyMap<String, Boolean>()

    operator fun contains(budgetId: String): Boolean = budgetId.isNotBlank() && vault != null && (known[budgetId] ?: ask(vault, budgetId))

    private fun ask(
        vault: EncryptedBudgetVault,
        budgetId: String,
    ): Boolean = expectedResult { vault.hasStore(budgetId) }.getOrDefault(true).also { known = known + (budgetId to it) }
}
