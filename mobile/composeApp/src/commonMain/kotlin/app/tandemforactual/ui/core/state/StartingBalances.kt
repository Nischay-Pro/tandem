package app.tandemforactual.ui.core.state

/** Actual saves these names in English whatever the language and finds them ignoring case, so Tandem matches them the same way. */
private const val STARTING_BALANCES_CATEGORY = "Starting Balances"
private const val STARTING_BALANCE_PAYEE = "Starting Balance"

internal fun isStartingBalancesCategory(name: String?): Boolean = name.equals(STARTING_BALANCES_CATEGORY, ignoreCase = true)

internal fun isStartingBalancePayee(name: String?): Boolean = name.equals(STARTING_BALANCE_PAYEE, ignoreCase = true)
