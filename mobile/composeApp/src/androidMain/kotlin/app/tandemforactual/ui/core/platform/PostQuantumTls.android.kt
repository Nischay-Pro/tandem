package app.tandemforactual.ui.core.platform

import app.tandemforactual.api.client.NetworkPath
import app.tandemforactual.api.client.PostQuantumTransport

internal actual fun usesPostQuantumTls(serverUrl: String): Boolean? = PostQuantumTransport.pathFor(serverUrl) == NetworkPath.POST_QUANTUM
