package app.tandemforactual.data.store

/** A key or cipher failure from the platform: Java's `GeneralSecurityException`, such as a wrong key's bad tag; iOS has none. */
expect open class PlatformSecurityException : Exception
