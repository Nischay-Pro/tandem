package app.tandemforactual.data.counting

import app.tandemforactual.data.actual.LAST_TEXT_DATE

/** Actual's income category for opening balances. */
const val STARTING_BALANCES_CATEGORY = "Starting Balances"

/** The payee Actual, and YNAB, put on an opening balance. */
const val STARTING_BALANCE_PAYEE = "Starting Balance"

internal val INCOME_KEYS = listOf("is_income", "isIncome")

internal val GROUP_KEYS = listOf("group", "cat_group", "group_id", "groupId")

internal val OFF_BUDGET_KEYS = listOf("offbudget", "offBudget")

internal val PARENT_KEYS = listOf("isParent", "is_parent")

internal val STARTING_BALANCE_KEYS = listOf("startingBalance", "starting_balance_flag")

internal val TRANSFER_ACCOUNT_KEYS = listOf("transfer_acct", "transferAccount")

internal val TRANSFER_ID_KEYS = listOf("transferId", "transfer_id")

internal val ALL_DAYS = CountingWindow("0000-01-01", LAST_TEXT_DATE, soFar = false)
