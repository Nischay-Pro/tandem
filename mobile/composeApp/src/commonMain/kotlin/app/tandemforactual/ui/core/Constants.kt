package app.tandemforactual.ui.core

import app.tandemforactual.watch.HIDDEN_AMOUNT as WATCH_HIDDEN_AMOUNT

internal const val MONTHS_PER_YEAR = 12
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
internal const val RING_START_DEGREES = -90f

internal const val MAX_REPORT_CHART_ROWS = 8

internal const val MAX_REPORT_TABLE_ROWS = 50

internal const val QUEUE_RESTORE_RETRY_MILLIS = MILLIS_PER_SECOND

internal const val PICKER_SEARCH_THRESHOLD = 8

internal const val BACKUP_WEBDAV_KEYCHAIN = "backup-webdav"

internal const val APPLE_REFERENCE_DATE_UNIX_SECONDS = 978_307_200.0

internal const val APP_LANGUAGE_LOCALE_KEY = "app.tandemforactual.selectedLanguage"

internal const val ACCOUNT_RECONCILIATION_PAGE_SIZE = 500

internal const val MAX_PEOPLE = 6

internal const val OTHER_CATEGORY_CHART_ID = "__tandem_report_other__"

internal const val EMPTY_BUDGET = "files/empty-budget.sqlite"

/** Stands for To budget on either side of Move money. */
internal const val TO_BUDGET_ID = "to-budget"

internal const val UNSELECTED_GROUP_DELETE_DESTINATION = "__choose_group_delete_destination__"

internal const val BUDGET_MONTHS_HEADER_KEY = "budget-months-header"

internal const val TRANSFER = "Transfer"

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

internal const val LIST_ROW_CHEVRON_TAG = "list-row-chevron"

/** Marks a drawn flag for tests; screen readers never see it. */
internal const val FLAG_TEST_TAG = "flag"

internal const val MAX_TRANSACTION_AMOUNT_MINOR_UNITS = 1_000_000_000L

internal const val MIN_PANE_WIDTH_DP = 280f

internal const val UNDO_NOTICE_MILLIS = 6 * MILLIS_PER_SECOND

/** How often an open budget pulls changes from the server while the app is on screen. */
internal const val BUDGET_PERIODIC_SYNC_INTERVAL_MS = MILLIS_PER_MINUTE

internal const val PANE_DIVIDER_TAG = "pane-divider"

internal const val UNDO_ACTION_NOTICE_MILLIS = 10 * MILLIS_PER_SECOND

/** Joins the ids of a filter that matches any of several records. */
internal const val ACTIVITY_SEARCH_VALUE_SEPARATOR = ","

/** The same length for every name, so a masked list doesn't hint at which name is which. */
internal const val MASKED_NAME = "•••••"

/** How links that open a Tandem feature start, as in `app.tandemforactual://open/scan-receipt`. */
internal const val APP_LINK_PREFIX = "app.tandemforactual://open/"

/** The preference that turns on the app icon's count of transactions needing attention. */
internal const val APP_ICON_BADGE_PREFERENCE = "appIconBadge"

/** The side, in pixels, of the square photo the photo picker hands back. */
internal const val SQUARE_PHOTO_SIZE = 256

internal const val MAX_STATEMENT_IMPORT_CHARS = MAX_STATEMENT_IMPORT_BYTES

internal const val MAX_STATEMENT_IMPORT_BYTES = 10_000_000

internal const val MAX_BINARY_FILE_BYTES = 200_000_000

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

internal const val MENU_PINS_UNSET = "default"

internal const val SUPPORTED_ACTUAL_SERVER_VERSION = "26.12.0"

internal const val HIDDEN_AMOUNT = WATCH_HIDDEN_AMOUNT

internal const val CURRENCY_CODES = "USD|EUR|GBP|INR|CAD|AUD|NZD|JPY|CHF|SEK|NOK|DKK|PLN|BRL|MXN|ZAR|SGD|HKD|CNY|KRW"

internal const val OPEN_ID_PROOF_TTL_MILLIS = 6 * MILLIS_PER_MINUTE + 30 * MILLIS_PER_SECOND

internal const val IDENTITY_MISMATCH_ERROR_CODE = "identity_mismatch"

internal const val BUDGET_GROUP_ORDER_SCOPE = "category-groups"

/** Local outbox code written when a `sending` entry is found after the app process restarts. */
internal const val SEND_INTERRUPTED_ERROR_CODE = "process-restarted-during-send"

/** Scope suffix for the separately listed hidden categories of a group. */
internal const val HIDDEN_CATEGORY_SCOPE_SUFFIX = "::hidden"

/** Status scope for a batched reorder; the lists it covers are named in its payload. */
internal const val ORDER_BATCH_SCOPE = "order-batch"

/** How long reorders wait on the device before they are sent together, unless Sync now is tapped. */
internal const val BUDGET_ORDER_FLUSH_INTERVAL_MS = MILLIS_PER_MINUTE

internal const val BUDGET_CACHE_OWNER_KEY = "internal:budget-cache-owner-v1"

internal const val BUDGET_PASSWORD_ATTEMPTS_EXCEEDED = "budget_password_attempts_exceeded"

internal const val ENCRYPTED_DATABASE_CLOSE_DELAY_MILLIS = 3 * MILLIS_PER_SECOND

internal const val RECENT_PAYEE_COUNT = 5

internal const val MAX_CRASH_REPORTS = 5

internal const val ACTIVITY_TRANSACTION_PAGE_SIZE = 50

internal const val VAULTS_WITH_UNSENT_EDITS_KEY = "internal:vaults-with-unsent-edits"

internal const val CAPABILITIES_REFRESH_MILLIS = 10 * MILLIS_PER_MINUTE

internal const val DELETED_RECORD_REVISION = "deleted"

internal const val IMAGE_TYPE = "public.image"

internal const val MAX_NAME_LENGTH = 100
