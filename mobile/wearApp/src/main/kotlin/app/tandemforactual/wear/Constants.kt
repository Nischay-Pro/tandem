package app.tandemforactual.wear

internal const val STORE_FILE = "tandem_watch"
internal const val STORE_SUMMARY = "summary"
internal const val STORE_SUMMARY_TAG = "summary-tag"
internal const val STORE_QUEUE = "queue"
internal const val STORE_COMPLICATION = "complication-"
internal const val STORE_LINK_STATUS = "link-status"
internal const val STORE_LAST_CONTACT = "last-contact"
internal const val STORE_LOST_COUNT = "lost-count"
internal const val STORE_REFUSALS = "refusals"
internal const val MAX_REFUSALS = 3
internal const val STORE_LOST_MAYBE = "lost-maybe"

internal const val LINK_FILE = "tandem_watch_link"
internal const val LINK_ID = "link-id"
internal const val LINK_KEY = "link-key"
internal const val LINK_PHONE_ADDRESS = "phone-address"
internal const val LINK_PHONE_TURN = "phone-turn"
internal const val LINK_KEY_ALIAS = "tandem-watch-link"
internal const val LINK_TRANSFORMATION = "AES/GCM/NoPadding"
internal const val LINK_KEY_STORE = "AndroidKeyStore"
internal const val LINK_KEY_BITS = 256
internal const val LINK_KEY_TAG_BITS = 128
internal const val LINK_KEY_IV_BYTES = 12

internal const val MINUTE_MS = 60_000L
internal const val TILE_STALE_MS = 15 * MINUTE_MS
internal const val OUT_OF_REACH_MS = 60 * MINUTE_MS
internal const val PULL_INTERVAL_MINUTES = 30L
internal const val FIRST_RETRY_MS = 15_000L
internal const val LONGEST_RETRY_MS = 15 * MINUTE_MS
internal const val MAX_RETRY_DOUBLINGS = 6
internal const val PAIRING_RETRY_MS = 3_000L
internal const val FIRST_SUMMARY_RETRY_MS = 2_000L
internal const val FIRST_SUMMARY_RETRIES = 5
internal const val UNLINK_WAIT_MS = 8_000L
internal const val PHONE_CONNECT_MS = 3_000L
internal const val LINKED_SHOWN_MS = 1_600L
internal const val CLOCK_TICK_MS = MINUTE_MS

internal const val PULL_WORK = "tandem-summary-pull"
internal const val PERIODIC_PULL_WORK = "tandem-summary-pull-periodic"
internal const val QUICK_ADD_WORK = "tandem-quick-add-send"

internal const val CODE_GROUP = 4
internal const val CODE_LETTER_SPACING = 1.5f
internal const val QR_QUIET_ZONE = 2
internal const val QR_CORNER = 10
internal const val QR_SCREEN_FRACTION = 0.62f
internal const val PAGE_DOTS_ABOVE_ADD = 52
internal const val STEP_FADE_MS = 260
internal const val STEP_SCALE = 0.94f
internal const val PROGRESS_SIZE = 28
internal const val OUTCOME_ICON = 36
internal const val LINK_BOTTOM_GAP = 24

internal const val DEBUG_LINK_FILE = "tandem_watch_debug_link"
internal const val DEBUG_LINK_HOST = "host"
internal const val DEBUG_LINK_PORT = "port"
internal const val DEBUG_LINK_LOG_TAG = "TandemDebugLink"
internal const val DEBUG_LINK_MIN_PORT = 1
internal const val DEBUG_LINK_MAX_PORT = 65_535
internal const val STORE_RELINK_PENDING = "relink-pending"
