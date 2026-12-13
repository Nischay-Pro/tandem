package app.tandemforactual.ui

import app.tandemforactual.data.store.BudgetDisplaySettings

internal const val BUDGET = "budget-1"

internal const val NOW = 1_795_000_000_000L

internal const val TODAY = "2026-11-26"

internal const val PASSWORD = "correct horse"

internal const val LIST_TAG = "list"

internal const val HEADER_TAG = "header"

internal const val PAGE_TAG = "page"

internal const val TRANSACTION_ID = "transaction-1"

internal const val SERVER = "https://budget.example"

internal const val LOCATION = "content://tree/Tandem"

internal const val URL = "https://cloud.example/dav"

internal const val UPI_SENT =
    "Sent Rs.250.00 From HDFC Bank A/C *1234 To SWIGGY On 28/11/26 Ref 433212345678 Not You? Call 18002586161"

internal const val SESSION =
    """{"serverUrl":"https://actual.example","token":"t","deviceId":"d","principalId":"p","budgetIds":["budget-1"]}"""

internal const val OVERDUE_DATE = "2000-01-15"

internal val USD =
    BudgetDisplaySettings(
        currencyCode = "USD",
        currencySymbol = "$",
        currencyFractionDigits = 2,
        numberFormat = "comma-dot",
        hideFraction = false,
        currencySymbolPosition = "before",
        currencySpaceBetweenAmountAndSymbol = false,
    )

internal const val BACKUP_NOW = 1_764_500_000_000L
