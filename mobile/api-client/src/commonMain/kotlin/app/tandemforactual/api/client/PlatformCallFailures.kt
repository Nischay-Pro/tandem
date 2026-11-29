package app.tandemforactual.api.client

/** Whether a platform HTTP engine reports its request timeout through a platform-specific exception. */
internal expect fun isPlatformTimeoutFailure(error: Throwable): Boolean
