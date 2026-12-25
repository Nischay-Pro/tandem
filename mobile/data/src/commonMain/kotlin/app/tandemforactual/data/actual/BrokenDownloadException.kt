package app.tandemforactual.data.actual

import kotlinx.io.IOException

/** The staged file isn't an Actual database: a damaged or incomplete download, not a problem with this device's storage. */
class BrokenDownloadException(
    message: String,
    cause: Throwable?,
) : IOException(message, cause)
