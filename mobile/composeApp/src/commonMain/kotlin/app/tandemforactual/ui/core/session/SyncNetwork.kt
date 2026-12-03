package app.tandemforactual.ui.core.session

import app.tandemforactual.ui.generated.resources.Res
import app.tandemforactual.ui.generated.resources.session_sync_network_any
import app.tandemforactual.ui.generated.resources.session_sync_network_any_detail
import app.tandemforactual.ui.generated.resources.session_sync_network_mobile
import app.tandemforactual.ui.generated.resources.session_sync_network_mobile_detail
import app.tandemforactual.ui.generated.resources.session_sync_network_wifi
import app.tandemforactual.ui.generated.resources.session_sync_network_wifi_detail
import org.jetbrains.compose.resources.StringResource

enum class SyncNetwork(
    internal val shortLabel: StringResource,
    internal val detail: StringResource,
) {
    WIFI(Res.string.session_sync_network_wifi, Res.string.session_sync_network_wifi_detail),
    MOBILE_DATA(Res.string.session_sync_network_mobile, Res.string.session_sync_network_mobile_detail),
    ANY(Res.string.session_sync_network_any, Res.string.session_sync_network_any_detail),
    ;

    fun allows(network: NetworkKind?): Boolean =
        when {
            network == null || this == ANY -> true
            this == WIFI -> network == NetworkKind.UNMETERED
            else -> network == NetworkKind.METERED
        }

    companion object {
        fun restore(
            name: String?,
            legacyWifiOnly: Boolean?,
        ): SyncNetwork? =
            entries.firstOrNull { it.name == name }
                ?: legacyWifiOnly?.let { if (it) WIFI else ANY }
    }
}

enum class NetworkKind {
    UNMETERED,
    METERED,
}
