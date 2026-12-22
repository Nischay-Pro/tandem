package app.tandemforactual.ui.app

/** The device has no app that can show the sign-in page. */
class NoBrowserException(
    cause: Throwable,
) : Exception(cause)
