package app.tandemforactual.watch.link

internal const val LINK_VERSION = 1

internal const val FRAME_LENGTH_BYTES = 2
internal const val MAX_FRAME_BYTES = 16 * 1024
internal const val BYTE_MASK = 0xff
internal const val HEX_RADIX = 16

internal const val KEY_BYTES = 32
internal const val NONCE_BYTES = 32
internal const val LINK_ID_BYTES = 16
internal const val PUBLIC_KEY_BYTES = 65
internal const val UNCOMPRESSED_POINT: Byte = 4
internal const val KEM_PUBLIC_KEY_BYTES = 1184
internal const val KEM_CIPHERTEXT_BYTES = 1088
internal const val WATCH_TO_PHONE = 1
internal const val PHONE_TO_WATCH = 2

internal const val SHA256_BYTES = 32
internal const val PAIRING_SECRET_BYTES = 32
internal const val MAX_PAIRING_ATTEMPTS = 3
internal const val READ_AHEAD_MESSAGES = 2

internal const val CODE_ALPHABET = "0123456789ABCDEFGHJKMNPQRSTVWXYZ"
internal const val CODE_SYMBOL_BITS = 5
internal const val CODE_SYMBOL_MASK = (1 shl CODE_SYMBOL_BITS) - 1
internal const val CODE_LENGTH = 8
internal const val CODE_BYTES = CODE_LENGTH * CODE_SYMBOL_BITS / Byte.SIZE_BITS
internal const val CODE_SEPARATORS = " -"
internal val CODE_LOOKALIKES = mapOf('O' to '0', 'I' to '1', 'L' to '1')

internal const val QR_METHOD_ID: Byte = 1
internal const val TYPED_METHOD_ID: Byte = 2

internal const val PAKE_GROUP_BITS = 3072
internal const val PAKE_NUMBER_BYTES = PAKE_GROUP_BITS / Byte.SIZE_BITS
internal const val PAKE_WATCH_ID = "tandem-watch"
internal const val PAKE_PHONE_ID = "tandem-phone"

internal const val SERVICE_UUID_PREFIX = "tandem-watch-link:"

internal const val PAIRING_QR_VERSION = 1
internal const val PAIRING_QR_SEPARATOR = '.'
internal const val PAIRING_QR_HEADER = "tandemlink:$PAIRING_QR_VERSION$PAIRING_QR_SEPARATOR"

internal const val CONNECT_TIMEOUT_MS = 6_000L
internal const val HANDSHAKE_TIMEOUT_MS = 3_000L
internal const val SUMMARY_TIMEOUT_MS = 5_000L
internal const val QUICK_ADD_TIMEOUT_MS = 20_000L
internal const val UNLINK_TIMEOUT_MS = SUMMARY_TIMEOUT_MS
internal const val PONG_TIMEOUT_MS = SUMMARY_TIMEOUT_MS
internal const val PING_INTERVAL_MS = 45_000L
internal const val IDLE_TIMEOUT_MS = 10_000L
internal const val SUBSCRIBED_IDLE_TIMEOUT_MS = PING_INTERVAL_MS + PONG_TIMEOUT_MS
internal const val PAIRING_PROOF_TIMEOUT_MS = 60_000L
internal const val PAIRING_PROMPT_TIMEOUT_MS = PAIRING_PROOF_TIMEOUT_MS + HANDSHAKE_TIMEOUT_MS
internal const val PAIRING_ANSWER_TIMEOUT_MS = PAIRING_PROOF_TIMEOUT_MS - HANDSHAKE_TIMEOUT_MS
internal const val SERVER_EVENT_BUFFER = 16
internal const val MAX_CONNECTIONS = 4

internal const val ENVELOPE_TYPE = "t"
internal const val ENVELOPE_ID = "id"
internal const val ENVELOPE_BODY = "b"

private const val LABEL = "tandem-watch-link/v1/"
internal const val COMMIT_LABEL = LABEL + "commit"
internal const val PAIR_TRANSCRIPT_LABEL = LABEL + "pair-transcript"
internal const val LINK_KEY_LABEL = LABEL + "link-key"
internal const val CONFIRM_KEY_LABEL = LABEL + "confirm-key"
internal const val WATCH_CONFIRM_LABEL = LABEL + "confirm-watch"
internal const val PHONE_CONFIRM_LABEL = LABEL + "confirm-phone"
internal const val SESSION_TRANSCRIPT_LABEL = LABEL + "session-transcript"
internal const val WATCH_TO_PHONE_KEY_LABEL = LABEL + "session-watch-to-phone"
internal const val PHONE_TO_WATCH_KEY_LABEL = LABEL + "session-phone-to-watch"
internal const val FINISH_KEY_LABEL = LABEL + "finish-key"
internal const val WATCH_FINISH_LABEL = LABEL + "finish-watch"
internal const val PHONE_FINISH_LABEL = LABEL + "finish-phone"
internal const val SUMMARY_TAG_LABEL = LABEL + "summary-tag"
