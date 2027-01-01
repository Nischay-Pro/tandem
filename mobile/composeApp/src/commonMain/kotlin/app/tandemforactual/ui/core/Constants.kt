package app.tandemforactual.ui.core

import app.tandemforactual.data.actual.ACTUAL_TO_BUDGET_ID
import app.tandemforactual.data.store.INVALID_REQUEST
import app.tandemforactual.watch.HIDDEN_AMOUNT as WATCH_HIDDEN_AMOUNT

internal const val MONTHS_PER_YEAR = 12
internal const val DAYS_PER_COMMON_YEAR = 365
internal const val LEAP_YEAR_EVERY = 4
internal const val LEAP_CENTURY_EVERY = 400
internal const val NOON_HOUR = 12
internal const val DAYS_PER_WEEK = 7
internal const val MAX_DAYS_PER_MONTH = 31
internal const val MAX_YEAR = 9999
internal const val YEAR_LENGTH = 4
internal const val MONTH_START = 5
internal const val MONTH_LENGTH = 7
internal const val DAY_START = 8
internal const val DATE_LENGTH = 10
internal const val DATE_PARTS = 3
internal const val YEARS_PER_CENTURY = 100
internal const val DAYS_PER_ERA = 146_097

internal const val PERCENT = 100
internal const val BASIS_POINTS_PER_PERCENT = 100
internal const val HUNDREDTHS_PER_UNIT = 100L
internal const val TENTHS_PER_UNIT = 10
internal const val DECIMAL_BASE = 10
internal const val HEX_RADIX = 16
internal const val THOUSANDS_GROUP_SIZE = 3
internal const val MAX_CURRENCY_FRACTION_DIGITS = 9

internal const val MINUTES_PER_HOUR = 60
internal const val MILLIS_PER_SECOND = 1_000L
internal const val MILLIS_PER_MINUTE = 60_000L
internal const val MILLIS_PER_HOUR = 3_600_000L
internal const val MILLIS_PER_DAY = 86_400_000L
internal const val MIN_MILLIS_UNTIL_NEXT_DAY = MILLIS_PER_SECOND

internal const val BYTES_PER_KILOBYTE = 1_024
internal const val BYTES_PER_MEGABYTE = 1_024L * BYTES_PER_KILOBYTE

internal const val FULL_TURN_DEGREES = 360f

/** The middle of anything measured 0 to 1. */
internal const val HALF = 0.5f
internal const val RING_START_DEGREES = -90f

internal const val MAX_STATEMENT_IMPORT_ROWS = 1_000

internal const val BYTE_MASK = 0xff

internal const val QUEUE_RESTORE_RETRY_MILLIS = MILLIS_PER_SECOND

internal const val PICKER_SEARCH_THRESHOLD = 8

internal const val BACKUP_WEBDAV_KEYCHAIN = "backup-webdav"

internal const val PLANNING_KEYS_KEYCHAIN = "planning-keys"
internal const val SAVED_SERVERS_KEYCHAIN = "saved-servers"

internal const val APPLE_REFERENCE_DATE_UNIX_SECONDS = 978_307_200.0

internal const val APP_LANGUAGE_LOCALE_KEY = "app.tandemforactual.selectedLanguage"

internal const val ACCOUNT_RECONCILIATION_PAGE_SIZE = 500

internal const val MAX_PEOPLE = 6

internal const val OTHER_CATEGORY_CHART_ID = "__tandem_report_other__"

internal const val EMPTY_BUDGET = "files/empty-budget.sqlite"

/** Stands for To budget on either side of Move money. */
internal const val TO_BUDGET_ID = ACTUAL_TO_BUDGET_ID

internal const val BUDGET_MONTHS_HEADER_KEY = "budget-months-header"
internal const val RESTORE_UNFINISHED_KEY = "internal:restore-unfinished"

internal const val TRANSFER = "Transfer"

internal const val SPENDING = "Spending"

internal const val INCOME = "Income"

/** Figures of equal width, so amounts line up in columns and don't shift as they change. */
internal const val TABULAR_NUMERALS = "tnum"

internal const val TANDEM_STATUS_CHIP_TINT_ALPHA = 0.08f

internal const val TANDEM_BADGE_TINT_ALPHA = 0.03f

internal const val BOTTOM_BAR_SCRIM_TAG = "bottom-bar-scrim"

internal const val CARET_BLINK_MILLIS = 520L

internal const val CARET_BLINKS = 10

internal const val AMOUNT_KEYPAD_TAG = "amount-keypad"

internal const val SHEET_CARD_BODY_TAG = "sheet-card-body"

internal const val SHEET_SCRIM_ALPHA = 0.6f

internal const val DISABLED_ACTION_ALPHA = 0.45f

internal const val LIST_ROW_CHEVRON_TAG = "list-row-chevron"

/** Marks a drawn flag for tests; screen readers never see it. */
internal const val FLAG_TEST_TAG = "flag"

internal const val MAX_TRANSACTION_AMOUNT_MINOR_UNITS = 1_000_000_000L

internal const val MIN_PANE_WIDTH_DP = 280f

internal const val UNDO_NOTICE_MILLIS = 2_500L

internal const val PANE_DIVIDER_TAG = "pane-divider"

internal const val UNDO_ACTION_NOTICE_MILLIS = 8 * MILLIS_PER_SECOND

/** How long Undo waits for a delete that is being sent, and how often it looks again. */
internal const val UNDO_SEND_WAIT_MILLIS = 10 * MILLIS_PER_SECOND

internal const val UNDO_SEND_POLL_MILLIS = 250L

/** The least time a plain notice stays while a screen reader is on. */
internal const val SCREEN_READER_NOTICE_MILLIS = 5 * MILLIS_PER_SECOND

/** The least time a notice with a button stays while a screen reader is on. */
internal const val SCREEN_READER_ACTION_NOTICE_MILLIS = 10 * MILLIS_PER_SECOND

/** A notice timeout this long never runs out, so its countdown bar stays full and still. */
internal const val NOTICE_UNTIMED_MILLIS = Int.MAX_VALUE.toLong()

/** Live notices stacked as a deck at once; the oldest drops out past this. */
internal const val UNDO_NOTICE_STACK_LIMIT = 3

internal const val NOTICE_COUNTDOWN_TAG = "notice-countdown"

/** With reduced motion a notice's countdown bar empties in this many steps instead of smoothly. */
internal const val NOTICE_COUNTDOWN_REDUCED_STEPS = 4

/** How much smaller each notice behind the front one is drawn. */
internal const val NOTICE_DECK_SCALE_STEP = 0.05f

/** Joins the ids of a filter that matches any of several records. */
internal const val ACTIVITY_SEARCH_VALUE_SEPARATOR = ","

/** Splits an exact tag set filter's tags from the report's other tags, which it must not use. */
internal const val TAG_SET_EXCLUDED = '#'

/** Joins the tags of an exact tag set filter, as tag names never hold a space. */
internal const val TAG_SET_SEPARATOR = " "

internal const val KEYPAD_REFUSAL_SHOWN_MILLIS = 5_000L
internal const val MASKED_NAME = app.tandemforactual.data.store.MASKED_NAME

/** How links that open a Tandem feature start, as in `app.tandemforactual://open/scan-receipt`. */
internal const val APP_LINK_PREFIX = "app.tandemforactual://open/"

/** The preference that turns on the app icon's count of transactions needing attention. */
internal const val APP_ICON_BADGE_PREFERENCE = "appIconBadge"

/** The side, in pixels, of the square photo the photo picker hands back. */
internal const val SQUARE_PHOTO_SIZE = 256

internal const val MAX_STATEMENT_IMPORT_BYTES = 10_000_000

internal const val MAX_STATEMENT_IMPORT_CHARS = MAX_STATEMENT_IMPORT_BYTES

internal const val MIN_TRANSACTION_DATE = "1995-01-01"

internal const val MONTH_NAME_REFERENCE_YEAR = 2000

internal const val MAX_SHARED_TEXT = 1_000

/** Actual stores every amount in hundredths whatever the currency; a currency only changes how many decimals show. */
internal const val STORED_AMOUNT_DIGITS = 2

internal const val MATCH_WINDOW_DAYS = DAYS_PER_WEEK

internal const val PARSE_ERROR_EXCERPT_LENGTH = 48

/** How Change History and the automation log name transactions added on a watch. */
const val WATCH_SOURCE = "Watch"

/** The budget whose numbers the watch last got, so a locked background refresh can leave them in place. */
internal const val WATCH_SHOWN_BUDGET = "internal:watch-shown-budget"

/** How long linking waits for a watch before suggesting what to check on it. */
internal const val WATCH_LINK_SLOW_MILLIS = 20 * MILLIS_PER_SECOND
internal const val WATCH_LIST_REFRESH_MILLIS = 3 * MILLIS_PER_SECOND
internal const val WATCH_LIST_REFRESH_WINDOW_MILLIS = 2 * MILLIS_PER_MINUTE

/** A watch's linking code: 8 characters, shown and typed in groups of 4. */
internal const val WATCH_LINK_CODE_LENGTH = 8
internal const val WATCH_LINK_CODE_GROUP = 4

internal const val MENU_PINS_UNSET = "default"

internal const val HIDDEN_AMOUNT = WATCH_HIDDEN_AMOUNT

internal const val CURRENCY_CODES = "USD|EUR|GBP|INR|CAD|AUD|NZD|JPY|CHF|SEK|NOK|DKK|PLN|BRL|MXN|ZAR|SGD|HKD|CNY|KRW"

internal const val OPEN_ID_PROOF_TTL_MILLIS = 6 * MILLIS_PER_MINUTE + 30 * MILLIS_PER_SECOND

/** How long after its page closes a browser sign-in may still be answered. */
internal const val OPEN_ID_LATE_ANSWER_MILLIS = 2 * MILLIS_PER_SECOND

internal const val IDENTITY_MISMATCH_ERROR_CODE = "identity_mismatch"

internal const val BUDGET_GROUP_ORDER_SCOPE = "category-groups"

/** Local outbox code written when a `sending` entry is found after the app process restarts. */
internal const val SEND_INTERRUPTED_ERROR_CODE = "process-restarted-during-send"

/** Scope suffix for the separately listed hidden categories of a group. */
internal const val HIDDEN_CATEGORY_SCOPE_SUFFIX = "::hidden"

/** How long reorders wait on the device before they are sent together, unless Sync now is tapped. */
internal const val BUDGET_ORDER_FLUSH_INTERVAL_MS = MILLIS_PER_MINUTE

internal const val BUDGET_PASSWORD_ATTEMPTS_EXCEEDED = "budget_password_attempts_exceeded"

internal const val ACTIVITY_TRANSACTION_PAGE_SIZE = 50

/** The most rows the Activity list holds at once; rows far from the view are dropped as more load. */
internal const val ACTIVITY_WINDOW_MAX_ROWS = 150

/** The most rows Select all picks, so a huge budget can't fill memory with ids. */
internal const val ACTIVITY_SELECT_ALL_LIMIT = 100_000

/** How many matching ids a search reads at a time when it selects every match. */
internal const val ACTIVITY_SEARCH_ID_BATCH = 1_000

/** How long a selection waits after the list changes before it reads its rows again, so a burst of syncs reads once. */
internal const val ACTIVITY_SELECTION_REREAD_DELAY_MS = 300L

/** How long a search list waits after the budget changes before it reads its rows again, so a burst of syncs reads once. */
internal const val ACTIVITY_SEARCH_REFRESH_DELAY_MS = 500L

/** How long changes to the budget stay quiet before a search counts its matches again. */
internal const val ACTIVITY_SEARCH_RECOUNT_QUIET_MS = 3_000L

/** How many rows past the last one on screen a refresh of a search list reads. */
internal const val ACTIVITY_REFRESH_MARGIN = 20

internal const val VAULTS_WITH_UNSENT_EDITS_KEY = "internal:vaults-with-unsent-edits"

internal const val SAVED_SERVER_SESSION_FIELD = "session"
internal const val SAVED_SERVER_OWNER_FIELD = "owner"
internal const val SAVED_SERVER_BUDGETS_FIELD = "budgets"
internal const val SAVED_SERVERS_FIELD = "servers"
internal const val ADDING_SERVER_HEADERS_FIELD = "addingServerHeaders"

/** How often a server switch checks whether a refresh or edit in progress has finished. */
internal const val SERVER_SWITCH_RECHECK_MILLIS = 100L

/** How long a server switch waits for a refresh or edit in progress before asking to try again. */
internal const val SERVER_SWITCH_WAIT_MILLIS = 30_000L

/** How long a sign-in elsewhere waits for the old server to answer before its unsent changes count as lost. */
internal const val OLD_SERVER_CHECK_MILLIS = 10_000L

/** How long an erase waits for a planning sync to stop before leaving the rest to the next start. */
internal const val PLANNING_STOP_MILLIS = 30_000L

internal const val DELETED_RECORD_REVISION = "deleted"

internal const val IMAGE_TYPE = "public.image"

internal const val MAX_NAME_LENGTH = 100

internal const val ACCOUNT_GROUP_RECORD = "account-group"
internal const val ACCOUNT_RECORD = "account"
internal const val BUDGET_MONTH_RECORD = "budget-month"
internal const val BUDGET_MUTATION_RECORD = "budget-mutation"
internal const val CATEGORY_GROUP_RECORD = "category-group"
internal const val CATEGORY_RECORD = "category"
internal const val PAYEE_RECORD = "payee"
internal const val RULE_RECORD = "rule"
internal const val SCHEDULE_RECORD = "schedule"
internal const val SCHEDULE_ACTION_RECORD = "schedule-action"
internal const val TRANSACTION_RECORD = "transaction"

internal const val COMMITTED_STATUS = "committed"
internal const val CONFLICT_STATUS = "conflict"
internal const val SUPERSEDED_STATUS = "superseded"
internal const val DISCARDED_STATUS = "discarded"
internal const val QUEUED_STATUS = "queued"
internal const val REJECTED_STATUS = "rejected"
internal const val SENDING_STATUS = "sending"
internal const val UNCERTAIN_STATUS = "uncertain"

internal const val CREATE_ACTION = "create"
internal const val COMPLETE_ACTION = "complete"
internal const val DELETE_ACTION = "delete"
internal const val EDIT_ACTION = "edit"
internal const val LINKED_BANKS_ACCOUNTS_ACTION = "banks"
internal const val POST_ACTION = "post"
internal const val RENAME_ACTION = "rename"
internal const val RESTART_ACTION = "restart"
internal const val RESTORE_ACTION = "restore"
internal const val SKIP_ACTION = "skip"
internal const val UNPOST_ACTION = "unpost"
internal const val UNSKIP_ACTION = "unskip"

/** Schedule actions that name the occurrence they act on by its date. */
internal val DATED_SCHEDULE_ACTIONS = setOf(POST_ACTION, SKIP_ACTION, UNPOST_ACTION, UNSKIP_ACTION)

internal const val ADD_ACCOUNTS_ACTION = "add"
internal const val APPEND_NOTES_ACTION = "append-notes"
internal const val DEFAULT_CATEGORY_ACTION = "default-category"
internal const val MERGE_ACTION = "merge"
internal const val PREPEND_NOTES_ACTION = "prepend-notes"

internal const val ADDRESS_UNREACHABLE_ERROR_CODE = "address_unreachable"
internal const val BUDGET_PASSWORD_INCORRECT_ERROR_CODE = "budget_password_incorrect"
internal const val CATEGORY_RESTORE_UNAVAILABLE_ERROR_CODE = "category_restore_unavailable"
internal const val BUDGET_PASSWORD_REQUIRED_ERROR_CODE = "budget_password_required"
internal const val DISCARDED_BY_USER_ERROR_CODE = "discarded-by-user"
internal const val IDEMPOTENCY_KEY_REUSED_ERROR_CODE = "idempotency_key_reused"
internal const val INVALID_CREDENTIALS_ERROR_CODE = "invalid_credentials"
internal const val INVALID_DEVICE_CREDENTIAL_ERROR_CODE = "invalid_device_credential"
internal const val INVALID_REQUEST_ERROR_CODE = INVALID_REQUEST
internal const val NETWORK_ERROR_CODE = "network-error"
internal const val OPERATION_IN_PROGRESS_ERROR_CODE = "operation_in_progress"
internal const val OPERATION_NOT_FOUND_ERROR_CODE = "operation_not_found"
internal const val OPERATION_REJECTED_ERROR_CODE = "operation_rejected"
internal const val OPERATION_RESULT_UNAVAILABLE_ERROR_CODE = "operation_result_unavailable"
internal const val OPERATION_UNCERTAIN_ERROR_CODE = "operation_uncertain"
internal const val RATE_LIMITED_ERROR_CODE = "rate_limited"
internal const val SCHEDULE_CHANGED_ERROR_CODE = "schedule_changed"
internal const val SERVER_TIMEOUT_ERROR_CODE = "server_timeout"
internal const val SIGN_IN_EXPIRED_ERROR_CODE = "sign_in_expired"
internal const val SIGN_IN_REQUIRED_ERROR_CODE = "sign_in_required"
internal const val BANK_SYNC_FAILED_ERROR_CODE = "bank_sync_failed"
internal const val BUDGET_UNAVAILABLE_ERROR_CODE = "budget_unavailable"
internal const val CERTIFICATE_UNTRUSTED_ERROR_CODE = "certificate_untrusted"
internal const val FILE_HAS_RESET_ERROR_CODE = "file_has_reset"
internal const val FILE_HAS_NEW_KEY_ERROR_CODE = "file_has_new_key"
internal const val OUT_OF_SYNC_ERROR_CODE = "out_of_sync"
internal const val FILE_NEEDS_UPLOAD_ERROR_CODE = "file_needs_upload"
internal const val FILE_ACCESS_DENIED_ERROR_CODE = "file_access_denied"
internal const val SERVER_UNAVAILABLE_ERROR_CODE = "server_unavailable"
internal const val SPLIT_CHILD_FIELD_NOT_EDITABLE_ERROR_CODE = "split-child-field-not-editable"
internal const val SPLIT_TRANSFER_UNSUPPORTED_ERROR_CODE = "split-transfer-unsupported"

internal const val ACTUAL_UNSUPPORTED_KEY = "actualUnsupported"
internal const val BACKGROUND_SYNC_ENABLED_KEY = "backgroundSyncEnabled"
internal const val CONNECTIONS_ASKED_KEY = "connectionsAsked"
internal const val BIOMETRIC_BUDGETS_KEY = "biometricBudgetIds"
internal const val BIOMETRIC_LOCK_ENABLED_KEY = "biometricLockEnabled"
internal const val BUDGET_CATEGORY_STYLE_KEY = "budgetCategoryStyle"
internal const val CONFLICT_REVIEW_ALERTS_KEY = "conflictReviewAlerts"
internal const val ENCRYPTED_WIDGET_AMOUNTS_KEY = "encryptedWidgetAmounts"
internal const val HAS_COMPLETED_SYNC_ONBOARDING_KEY = "hasCompletedSyncOnboarding"
internal const val LAST_TRANSACTION_ACCOUNT_ID_KEY = "lastTransactionAccountId"
internal const val PINNED_CATEGORY_IDS_KEY = "pinnedCategoryIds"
internal const val PRIVACY_MODE_ENABLED_KEY = "privacyModeEnabled"
internal const val PRIVACY_MASK_NAMES_KEY = "privacyMaskNames"
internal const val READ_ONLY_MODE_KEY = "readOnlyMode"
internal const val REJECTED_EDIT_ALERTS_KEY = "rejectedEditAlerts"
internal const val RULE_FIELD_KEY = "field"
internal const val SELECTED_BUDGET_ENCRYPTED_KEY = "selectedBudgetEncrypted"
internal const val SELECTED_BUDGET_ID_KEY = "selectedBudgetId"
internal const val CACHED_BUDGET_CATALOG_KEY = "cachedBudgetCatalogJson"
internal const val SELECTED_BUDGET_KEY = "selectedBudget"
internal const val SERVER_URL_KEY = "serverUrl"
internal const val SYNC_NETWORK_KEY = "syncNetwork"
internal const val SYNC_ON_OPEN_KEY = "syncOnOpen"
internal const val SYNC_REMINDERS_KEY = "syncReminders"
internal const val ACCENT_KEY = "accent"
internal const val COLOR_VISION_KEY = "colorVision"
internal const val HIGH_CONTRAST_KEY = "highContrast"
internal const val REDUCE_MOTION_ON = "on"
internal const val REDUCE_MOTION_MODE_KEY = "reduceMotionMode"
internal const val REDUCE_MOTION_OVERRIDE_KEY = "reduceMotionOverride"
internal const val THEME_KEY = "theme"

internal const val APOSTROPHE_DOT_NUMBER_FORMAT = "apostrophe-dot"
internal const val COMMA_DOT_IN_NUMBER_FORMAT = "comma-dot-in"
internal const val COMMA_DOT_NUMBER_FORMAT = "comma-dot"
internal const val DOT_COMMA_NUMBER_FORMAT = "dot-comma"
internal const val SPACE_COMMA_NUMBER_FORMAT = "space-comma"

internal const val BALANCE_CURRENT_COLUMN = "balance_current"
internal const val CAT_GROUP_COLUMN = "cat_group"
internal const val GROUP_ID_COLUMN = "group_id"
internal const val IMPORTED_PAYEE_COLUMN = "imported_payee"
internal const val PAYEE_NAME_COLUMN = "payee_name"
internal const val IS_INCOME_COLUMN = "is_income"
internal const val TRANSFER_ACCT_COLUMN = "transfer_acct"
internal const val IS_CHILD_COLUMN = "is_child"
internal const val PARENT_ID_COLUMN = "parent_id"
internal const val SORT_ORDER_COLUMN = "sort_order"

internal const val ACCOUNT_FIELD = "account"
internal const val ACCOUNT_GROUP_ID_FIELD = "accountGroupId"
internal const val ACCOUNT_ID_FIELD = "accountId"
internal const val ACTIONS_FIELD = "actions"
internal const val ACTION_FIELD = "action"
internal const val AMOUNT_FIELD = "amount"
internal const val AMOUNT_MINOR_FIELD = "amountMinor"
internal const val AMOUNT_OP_FIELD = "amountOp"
internal const val DATE_OP_FIELD = "dateOp"
internal const val AMOUNT_RANGE_MINOR_FIELD = "amountRangeMinor"
internal const val ASSIGNMENTS_FIELD = "assignments"
internal const val AT_FIELD = "at"
internal const val BALANCE_FIELD = "balance"
internal const val BASE_ORDER_FIELD = "baseOrder"
internal const val BUDGETED_FIELD = "budgeted"
internal const val BUDGET_ID_FIELD = "budgetId"
internal const val CACHE_OWNER_FIELD = "cacheOwner"
internal const val CARRYOVER_FIELD = "carryover"
internal const val CATEGORIES_FIELD = "categories"
internal const val CATEGORY_FIELD = "category"
internal const val CATEGORY_GROUPS_FIELD = "categoryGroups"
internal const val CATEGORY_IDS_FIELD = "categoryIds"
internal const val CATEGORY_ID_FIELD = "categoryId"
internal const val CLEARED_FIELD = "cleared"
internal const val CLOSED_FIELD = "closed"
internal const val CONDITIONS_FIELD = "conditions"
internal const val DATE_FIELD = "date"
internal const val DELETED_FIELD = "deleted"
internal const val ENABLED_FIELD = "enabled"
internal const val ENCRYPTED_FIELD = "encrypted"
internal const val EXPECTED_NEXT_DATE_FIELD = "expectedNextDate"
internal const val EXPECTED_POSTED_FIELD = "expectedPosted"
internal const val EXTERNAL_FIELD = "external"
internal const val FIELDS_FIELD = "fields"
internal const val FORCE_FIELD = "force"
internal const val FILE_AMOUNT_MINOR_FIELD = "fileAmountMinor"
internal const val FORMAT_FIELD = "format"
internal const val FROM_CATEGORY_ID_FIELD = "fromCategoryId"
internal const val GROUP_FIELD = "group"
internal const val HIDDEN_FIELD = "hidden"
internal const val ID_FIELD = "id"
internal const val IMPORTED_ID_FIELD = "importedId"
internal const val IMPORTED_PAYEE_FIELD = "importedPayee"
internal const val IS_CHILD_FIELD = "isChild"
internal const val IS_INCOME_FIELD = "isIncome"
internal const val IS_PARENT_FIELD = "isParent"
internal const val KIND_FIELD = "kind"
internal const val MATCH_ID_FIELD = "matchId"
internal const val MONTH_FIELD = "month"
internal const val NAME_FIELD = "name"
internal const val NOTES_FIELD = "notes"
internal const val NOTE_AMOUNT_FIELD = "noteAmount"
internal const val NOTE_FIELD = "note"
internal const val NUM1_FIELD = "num1"
internal const val NUM2_FIELD = "num2"
internal const val OFFBUDGET_FIELD = "offbudget"
internal const val OPTIONS_FIELD = "options"
internal const val OP_FIELD = "op"
internal const val ORDER_FIELD = "order"
internal const val PARENT_ID_FIELD = "parentId"
internal const val PAYEE_FIELD = "payee"
internal const val PAYEE_ID_FIELD = "payeeId"

/** What a payee id starts with while the payee is only on this device, before Actual has created it. */
internal const val LOCAL_PAYEE_ID_PREFIX = "local-payee-"

/** Why a queued schedule was ended: the payee it names was refused or never created. */
internal const val PAYEE_NOT_CREATED = "payee-not-created"

internal const val PAYEE_NAME_FIELD = "payeeName"
internal const val POSTS_TRANSACTION_FIELD = "postsTransaction"
internal const val RECONCILED_FIELD = "reconciled"
internal const val REVIEWED_FIELD = "reviewed"
internal const val SCHEDULE_FIELD = "schedule"
internal const val SCOPES_FIELD = "scopes"
internal const val SKIPPED_CATEGORY_IDS_FIELD = "skippedCategoryIds"
internal const val SOURCE_FIELD = "source"
internal const val SPENT_FIELD = "spent"
internal const val STAGE_FIELD = "stage"
internal const val STARTING_BALANCE_FIELD = "startingBalance"
internal const val START_FIELD = "start"
internal const val SUBTRANSACTIONS_FIELD = "subtransactions"

/** What a split shows for its category, as in Actual. */
internal const val SPLIT_CATEGORY = "Split"
internal const val TARGET_ACCOUNT_ID_FIELD = "targetAccountId"
internal const val TARGET_PAYEE_ID_FIELD = "targetPayeeId"
internal const val TOMBSTONE_FIELD = "tombstone"
internal const val TOTAL_BALANCE_FIELD = "totalBalance"
internal const val TOTAL_BUDGETED_FIELD = "totalBudgeted"
internal const val TOTAL_SPENT_FIELD = "totalSpent"
internal const val TO_BUDGET_FIELD = "toBudget"
internal const val TO_CATEGORY_ID_FIELD = "toCategoryId"
internal const val TRANSACTIONS_FIELD = "transactions"
internal const val TRANSFER_ACCOUNT_ID_FIELD = "transferAccountId"
internal const val TRANSFER_CATEGORY_ID_FIELD = "transferCategoryId"
internal const val TRANSFER_ID_FIELD = "transferId"
internal const val TYPE_FIELD = "type"
internal const val VALUES_FIELD = "values"
internal const val VALUE_FIELD = "value"
internal const val ACTIVITY_FIELD = "activity"
internal const val ASSIGNED_FIELD = "assigned"
internal const val CONDITIONS_OP_FIELD = "conditionsOp"
internal const val DESCRIPTION_FIELD = "description"
internal const val FREQUENCY_FIELD = "frequency"
internal const val INFLOW_FIELD = "inflow"
internal const val OFF_BUDGET_FIELD = "offBudget"
internal const val OUTFLOW_FIELD = "outflow"

internal const val AMOUNT_LINK_PARAMETER = "amount"

internal const val AFTER_AMOUNT_SYMBOL_POSITION = "after"
internal const val AMOUNT_SIGN_CHARACTERS = "+-−"
internal const val BACKUP_PASSPHRASE_KEYCHAIN = "backup-passphrase"
internal const val BINARY_MIME_TYPE = "application/octet-stream"
internal const val DEFAULT_STATEMENT_FILE_NAME = "statement.csv"
internal const val EMPTY_JSON_OBJECT = "{}"
internal const val ENGLISH_LANGUAGE_CODE = "en"
internal const val EUR_CURRENCY_CODE = "EUR"
internal const val AUD_CURRENCY_CODE = "AUD"
internal const val BRL_CURRENCY_CODE = "BRL"
internal const val CAD_CURRENCY_CODE = "CAD"
internal const val CHF_CURRENCY_CODE = "CHF"
internal const val CNY_CURRENCY_CODE = "CNY"
internal const val CZK_CURRENCY_CODE = "CZK"
internal const val DKK_CURRENCY_CODE = "DKK"
internal const val GBP_CURRENCY_CODE = "GBP"
internal const val HUF_CURRENCY_CODE = "HUF"
internal const val INR_CURRENCY_CODE = "INR"
internal const val JPY_CURRENCY_CODE = "JPY"
internal const val KRW_CURRENCY_CODE = "KRW"
internal const val MXN_CURRENCY_CODE = "MXN"
internal const val NOK_CURRENCY_CODE = "NOK"
internal const val NZD_CURRENCY_CODE = "NZD"
internal const val PLN_CURRENCY_CODE = "PLN"
internal const val SEK_CURRENCY_CODE = "SEK"
internal const val TRY_CURRENCY_CODE = "TRY"
internal const val USD_CURRENCY_CODE = "USD"
internal const val ZAR_CURRENCY_CODE = "ZAR"
internal const val EU_FLAG_REGION = "EU"
internal const val FULL_MONTH_NAME_PATTERN = "LLLL"
internal const val FULL_WEEKDAY_PATTERN = "EEEE"
internal const val SHORT_WEEKDAY_PATTERN = "EEE"
internal const val INTUIT_QFX_MIME_TYPE = "application/vnd.intu.qfx"
internal const val ISO_DATE_PATTERN = "yyyy-MM-dd"
internal const val IS_BETWEEN_OPERATOR = "isbetween"
internal const val IS_OPERATOR = "is"
internal const val MOVE_MONEY_SHORTCUT = "move-money"
internal const val NARROW_NO_BREAK_SPACE = "\u202F"
internal const val NARROW_WEEKDAY_PATTERN = "EEEEE"
internal const val OFX_MIME_TYPE = "application/x-ofx"
internal const val XLSX_MIME_TYPE = "application/vnd.openxmlformats-officedocument.spreadsheetml.sheet"
internal const val PLAIN_TEXT_MIME_TYPE = "text/plain"
internal const val PNG_MIME_TYPE = "image/png"
internal const val POSIX_LOCALE_ID = "en_US_POSIX"
internal const val QFX_MIME_TYPE = "application/x-qfx"
internal const val NEW_TRANSACTION_SHORTCUT = "new-transaction"

internal const val SCAN_RECEIPT_SHORTCUT = "scan-receipt"
internal const val SET_OPERATOR = "set"
internal const val CONTAINS_OPERATOR = "contains"
internal const val DOES_NOT_CONTAIN_OPERATOR = "doesNotContain"
internal const val GTE_OPERATOR = "gte"
internal const val GT_OPERATOR = "gt"
internal const val ISAPPROX_OPERATOR = "isapprox"
internal const val IS_NOT_OPERATOR = "isNot"
internal const val LTE_OPERATOR = "lte"
internal const val LT_OPERATOR = "lt"
internal const val MATCHES_OPERATOR = "matches"
internal const val NOT_ONE_OF_OPERATOR = "notOneOf"
internal const val ONE_OF_OPERATOR = "oneOf"
internal const val HAS_TAGS_OPERATOR = "hasTags"
internal const val HAS_ANY_TAG_OPERATOR = "hasAnyTag"
internal const val HAS_NONE_OF_TAGS_OPERATOR = "hasNoneOfTags"
internal const val ACCOUNT_GROUP_FIELD = "account_group"
internal const val ON_BUDGET_OPERATOR = "onBudget"
internal const val OFF_BUDGET_OPERATOR = OFF_BUDGET_FIELD
internal const val SHORT_MONTH_NAME_PATTERN = "LLL"
internal const val TRACKING_BUDGET_TYPE = "tracking"

internal const val ACCOUNTS_SCOPE = "accounts"

internal const val COMFORTABLE_HOME_LAYOUT = "Comfortable"

internal const val CSV_EXTENSION = "csv"

internal const val CSV_MIME_TYPE = "text/csv"

internal const val ENVELOPE_BUDGET_TYPE = "envelope"

internal const val GB_COUNTRY_CODE = "GB"

internal const val PRE_STAGE = "pre"
internal const val POST_STAGE = "post"
internal const val DEFAULT_STAGE = "default"
internal const val AND_CONDITIONS_OP = "and"
internal const val CONDITIONS_OP_COLUMN = "conditions_op"
internal const val NEXT_DATE_COLUMN = "next_date"
internal const val SCHEDULES_NEXT_DATE_TABLE = "schedules_next_date"
internal const val LOCAL_NEXT_DATE_COLUMN = "local_next_date"
internal const val BASE_NEXT_DATE_COLUMN = "base_next_date"
internal const val SCHEDULE_ID_COLUMN = "schedule_id"
internal const val POSTS_TRANSACTION_COLUMN = "posts_transaction"
internal const val COMPLETED_COLUMN = "completed"
internal const val ACTIVE_COLUMN = "active"
internal const val FAVORITE_COLUMN = "favorite"
internal const val LEARN_CATEGORIES_COLUMN = "learn_categories"
internal const val GOAL_DEF_COLUMN = "goal_def"
internal const val TAGS_TABLE = "tags"
internal const val TAG_COLUMN = "tag"
internal const val COLOR_COLUMN = "color"
internal const val BUDGET_NOTE_PREFIX = "budget-"
internal const val ACCOUNT_NOTE_PREFIX = "account-"

internal const val OR_CONDITIONS_OP = "or"

internal const val LINK_SCHEDULE_ACTION = "link-schedule"

internal const val QIF_EXTENSION = "qif"

internal const val RECEIPTS_CACHE_FOLDER = "receipts"

internal const val TIMEOUT_LINK_FAILURE = "timeout"

// Features A
internal const val CURRENCY_CODE_LENGTH = 3
internal const val HALF_YEAR_MONTHS = 6
internal const val MAX_BUDGET_TEMPLATE_ASSIGNMENTS = 500
internal const val MAX_BUDGET_TEMPLATE_NAME_LENGTH = 60
internal const val MAX_DEVICE_NAME_LENGTH = 40
internal const val MAX_PERSON_NAME_LENGTH = 30
internal const val MAX_SAVED_SEARCH_NAME_LENGTH = 80
internal const val MUTED_LOGO_ALPHA = 0.48f
internal const val QUARTER_MONTHS = 3

// Features B
internal const val EARLIEST_TYPED_YEAR = 1900
internal const val LATEST_TYPED_YEAR = 2100
internal const val WEEKDAY_REFERENCE_YEAR = 2026
internal const val WEEKDAY_REFERENCE_MONTH = 5
internal const val MAX_PLAN_WHOLE_UNITS = 999_999_999L
internal const val MAX_BALANCE_WHOLE_UNITS = 9_999_999_999L
internal const val MAX_MATCH_RATE_PERCENT = 999
internal const val MAX_SHORT_NUMBER_DIGITS = 2
internal const val MAX_TEMPLATE_NUMBER_DIGITS = 3
internal const val MAX_BULK_ADJUST_PERCENT = 1000
internal const val UNITS_FRACTION_DIGITS = 9
internal const val RATE_FRACTION_DIGITS = 17
internal const val RATE_INTEGER_DIGITS = 9
internal const val MAX_AGE_DIGITS = 3
internal const val MAX_MONTHLY_WHOLE_UNITS = 9_999_999L
internal const val MAX_PERCENT_DIGITS = 3
internal const val QUARTER_TURN_DEGREES = FULL_TURN_DEGREES / 4
internal const val HALF_TURN_DEGREES = FULL_TURN_DEGREES / 2
internal const val THREE_QUARTER_TURN_DEGREES = FULL_TURN_DEGREES * 3 / 4
internal const val MERCHANT_HEADER_LINES = 6
internal const val MIN_MERCHANT_LETTERS = 3
internal const val COMPACT_DATE_LENGTH = 8
internal const val COMPACT_MONTH_END = 6
internal val ISO_DATE = Regex("""\d{4}-\d{2}-\d{2}""")
internal const val SCHEME_SEPARATOR = "://"
internal const val PROJECT_URL = "https://github.com/Nischay-Pro/tandem"

/** Money flow charts fold nodes smaller than this share of the flow into Other, so every bar is thick enough to label. */
internal const val THIN_NODE_SHARE = 0.02

/** How many of the month's top spending categories the Home budget card lists. */
internal const val HOME_TOP_SPENDING_CATEGORIES = 4

/** How many transactions a bulk action reads, plans and queues at a time, so its memory doesn't grow with the selection. */
internal const val BULK_BATCH_SIZE = 500

/** The most bulk actions Change History lists as waiting to send. */
internal const val WAITING_BULK_GROUPS_SHOWN = 20

/** The most changes the sync history of this device lists. */
internal const val DEVICE_HISTORY_LIMIT = 200

/** A bulk action over more transactions than this shows its progress, with a Cancel. */
internal const val BULK_PROGRESS_FROM_ROWS = 1_000
