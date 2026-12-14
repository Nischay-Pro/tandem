package app.tandemforactual.watch.link

import java.io.IOException

/** Why a link ended. Every failure closes the connection; the caller may connect again. */
enum class LinkFailure {
    CLOSED,
    MALFORMED,
    TIMEOUT,
    AUTHENTICATION,
    UNKNOWN_LINK,
    UPDATE_PHONE,
    UPDATE_WATCH,
    BUSY,
    REJECTED,
    UNLINKED,
    PHONE_FAILED,
}

/** The link failed for [failure] and its connection is closed. */
class LinkException(
    val failure: LinkFailure,
    cause: Throwable?,
) : IOException(failure.name, cause)

internal fun linkFailure(failure: LinkFailure): Nothing = throw LinkException(failure, null)

internal fun linkFailure(
    failure: LinkFailure,
    cause: Throwable,
): Nothing = throw LinkException(failure, cause)
