package app.tandemforactual.ui.core.platform

/** Whether requests to [serverUrl] use Cronet's post-quantum TLS; null where the platform has no such choice. */
internal expect fun usesPostQuantumTls(serverUrl: String): Boolean?
