package app.tandemforactual.data.actual

/** The bytes free on the storage that holds [path], or [Long.MAX_VALUE] where the platform doesn't say. */
internal expect fun freeStorageBytes(path: String): Long
