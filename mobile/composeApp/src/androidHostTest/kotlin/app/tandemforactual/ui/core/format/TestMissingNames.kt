package app.tandemforactual.ui.core.format

internal fun testMissingNames(
    payee: String = "No payee",
    account: String = "No account",
) = MissingNames(payee, account, "Deleted payee", "Deleted account", "Deleted category")
