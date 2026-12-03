package app.tandemforactual.ui.core.security

private const val AUTHENTICATION_FAILED = -1L
private const val USER_CANCEL = -2L
private const val USER_FALLBACK = -3L
private const val SYSTEM_CANCEL = -4L
private const val PASSCODE_NOT_SET = -5L
private const val BIOMETRY_NOT_AVAILABLE = -6L
private const val BIOMETRY_NOT_ENROLLED = -7L
private const val BIOMETRY_LOCKOUT = -8L
private const val APP_CANCEL = -9L

/** What Apple's LocalAuthentication [errorCode] (an `LAError` code) means for the person. */
internal fun localAuthenticationResult(
    success: Boolean,
    errorCode: Long?,
): DeviceAuthResult =
    when {
        success -> DeviceAuthResult.SUCCESS
        errorCode == AUTHENTICATION_FAILED -> DeviceAuthResult.NOT_RECOGNIZED
        errorCode == BIOMETRY_LOCKOUT -> DeviceAuthResult.LOCKED_OUT
        errorCode in setOf(PASSCODE_NOT_SET, BIOMETRY_NOT_AVAILABLE, BIOMETRY_NOT_ENROLLED) -> DeviceAuthResult.UNAVAILABLE
        errorCode in setOf(USER_CANCEL, USER_FALLBACK, SYSTEM_CANCEL, APP_CANCEL) -> DeviceAuthResult.CANCELLED
        else -> DeviceAuthResult.NOT_RECOGNIZED
    }
