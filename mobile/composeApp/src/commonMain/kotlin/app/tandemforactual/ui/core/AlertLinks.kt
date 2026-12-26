package app.tandemforactual.ui.core

import app.tandemforactual.data.store.AlertKind

internal const val SYNC_CENTER_SLUG = "sync-center"
internal const val BUDGET_SLUG = "budget"
internal const val BANK_CONNECTIONS_SLUG = "bank-connections"
internal const val BILL_SLUG = "bill"
internal const val ACCOUNTS_SLUG = "accounts"
internal const val ACTIVITY_SLUG = "activity"
internal const val REVIEW_TRANSACTIONS_SLUG = "review-transactions"
internal const val SUBSCRIPTIONS_SLUG = "subscriptions"
internal const val CHANGE_HISTORY_SLUG = "change-history"
internal const val RECEIPT_PHOTOS_SLUG = "receipt-photos"
internal const val YEAR_REVIEW_SLUG = "year-review"

/** The link a tap on an alert of this kind opens, so no alert drops the person on Home. */
internal val AlertKind.link: String
    get() =
        APP_LINK_PREFIX +
            when (this) {
                AlertKind.SYNC_FAILURE, AlertKind.NEEDS_REVIEW, AlertKind.REJECTED_EDIT -> SYNC_CENTER_SLUG
                AlertKind.OVERSPENDING -> BUDGET_SLUG
                AlertKind.BANK_SYNC_FAILURE -> BANK_CONNECTIONS_SLUG
                AlertKind.UPCOMING_BILLS -> BILL_SLUG
                AlertKind.CARD_DUE -> ACCOUNTS_SLUG
                AlertKind.LARGE_TRANSACTION -> ACTIVITY_SLUG
                AlertKind.UNCATEGORIZED -> REVIEW_TRANSACTIONS_SLUG
                AlertKind.PRICE_RISE -> SUBSCRIPTIONS_SLUG
                AlertKind.OTHER_DEVICE_CHANGES -> CHANGE_HISTORY_SLUG
                AlertKind.RECEIPT_PHOTOS -> RECEIPT_PHOTOS_SLUG
                AlertKind.YEAR_REVIEW -> YEAR_REVIEW_SLUG
            }
