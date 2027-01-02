package app.tandemforactual.ui.core.session

internal object HttpStatus {
    const val BAD_REQUEST = 400
    const val UNAUTHORIZED = 401
    const val FORBIDDEN = 403
    const val NOT_FOUND = 404
    const val METHOD_NOT_ALLOWED = 405
    const val REQUEST_TIMEOUT = 408
    const val CONFLICT = 409
    const val UNPROCESSABLE_CONTENT = 422
    const val TOO_EARLY = 425
    const val TOO_MANY_REQUESTS = 429
    const val INSUFFICIENT_STORAGE = 507
    val SUCCESS_OR_REDIRECT = 200..399
    val SERVER_ERROR = 500..599
}
