package app.tandemforactual.ui.core.platform

/** Whether requests to [serverUrl] use post-quantum TLS, or null where the platform has no such choice. */
internal expect fun usesPostQuantumTls(serverUrl: String): Boolean?
