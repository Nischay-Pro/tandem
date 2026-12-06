package app.tandemforactual.api.client

data class ServerCapabilities(
    val features: Set<String>,
) {
    fun supports(feature: String): Boolean = feature in features
}
