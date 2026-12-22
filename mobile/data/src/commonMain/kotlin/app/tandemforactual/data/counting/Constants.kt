package app.tandemforactual.data.counting

internal const val STARTING_BALANCES_CATEGORY = "Starting Balances"

internal const val STARTING_BALANCE_PAYEE = "Starting Balance"

internal val INCOME_KEYS = listOf("is_income", "isIncome")

internal val GROUP_KEYS = listOf("group", "cat_group", "group_id", "groupId")

internal val OFF_BUDGET_KEYS = listOf("offbudget", "offBudget")

internal val PARENT_KEYS = listOf("isParent", "is_parent")

internal val STARTING_BALANCE_KEYS = listOf("startingBalance", "starting_balance_flag")

internal val TRANSFER_ACCOUNT_KEYS = listOf("transfer_acct", "transferAccount")

internal val TRANSFER_ID_KEYS = listOf("transferId", "transfer_id")

internal val ALL_DAYS = CountingWindow("0000-01-01", "9999-12-31", soFar = false)

internal const val ID_KEY = "id"

internal const val CATEGORY_KEY = "category"

internal const val CATEGORY_GROUPS_KEY = "categoryGroups"

internal const val CATEGORIES_KEY = "categories"

internal const val BUDGETED_KEY = "budgeted"

internal const val ASSIGNED_KEY = "assigned"
