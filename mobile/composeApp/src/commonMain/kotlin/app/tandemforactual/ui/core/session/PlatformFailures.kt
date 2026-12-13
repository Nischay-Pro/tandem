package app.tandemforactual.ui.core.session

/** A failure of the platform's key store: Android's `GeneralSecurityException`, or iOS's locked keychain. */
internal expect open class PlatformSecurityException : Exception

/** Android's keystore `ProviderException`; iOS has none. */
internal expect open class PlatformProviderException : RuntimeException

/** Android's `SecurityException`, such as for a folder whose access was revoked; iOS has none. */
internal expect open class PlatformAccessException : RuntimeException
