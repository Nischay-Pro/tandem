package app.tandemforactual.ui.core.state

import app.tandemforactual.data.counting.STARTING_BALANCES_CATEGORY
import app.tandemforactual.data.counting.STARTING_BALANCE_PAYEE

/** Actual saves these names in English whatever the language and finds them ignoring case, so Tandem matches them the same way. */
internal fun isStartingBalancesCategory(name: String?): Boolean = name.equals(STARTING_BALANCES_CATEGORY, ignoreCase = true)

internal fun isStartingBalancePayee(name: String?): Boolean = name.equals(STARTING_BALANCE_PAYEE, ignoreCase = true)
