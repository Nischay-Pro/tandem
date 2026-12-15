package app.tandemforactual.ui.feature.about

import androidx.compose.ui.graphics.vector.ImageVector
import app.tandemforactual.ui.generated.resources.Res
import app.tandemforactual.ui.generated.resources.about_service_actual
import app.tandemforactual.ui.generated.resources.about_service_actual_detail
import app.tandemforactual.ui.generated.resources.about_service_always
import app.tandemforactual.ui.generated.resources.about_service_banks
import app.tandemforactual.ui.generated.resources.about_service_banks_detail
import app.tandemforactual.ui.generated.resources.about_service_browser
import app.tandemforactual.ui.generated.resources.about_service_browser_detail
import app.tandemforactual.ui.generated.resources.about_service_coinlore
import app.tandemforactual.ui.generated.resources.about_service_coinlore_detail
import app.tandemforactual.ui.generated.resources.about_service_extension
import app.tandemforactual.ui.generated.resources.about_service_extension_detail
import app.tandemforactual.ui.generated.resources.about_service_frankfurter
import app.tandemforactual.ui.generated.resources.about_service_frankfurter_detail
import app.tandemforactual.ui.generated.resources.about_service_if_set_up
import app.tandemforactual.ui.generated.resources.about_service_if_turned_on
import app.tandemforactual.ui.generated.resources.about_service_webdav
import app.tandemforactual.ui.generated.resources.about_service_webdav_detail
import app.tandemforactual.ui.generated.resources.about_service_when_tapped
import app.tandemforactual.ui.generated.resources.about_service_yahoo
import app.tandemforactual.ui.generated.resources.about_service_yahoo_detail
import com.composables.icons.lucide.ArrowLeftRight
import com.composables.icons.lucide.Bitcoin
import com.composables.icons.lucide.ChartNoAxesCombined
import com.composables.icons.lucide.Cloud
import com.composables.icons.lucide.CloudSync
import com.composables.icons.lucide.ExternalLink
import com.composables.icons.lucide.Landmark
import com.composables.icons.lucide.Lucide
import com.composables.icons.lucide.Server
import org.jetbrains.compose.resources.StringResource

internal class ConnectedService(
    val name: StringResource,
    val detail: StringResource,
    val icon: ImageVector,
    val whenContacted: StringResource,
)

internal val connectedServices =
    listOf(
        ConnectedService(
            Res.string.about_service_actual,
            Res.string.about_service_actual_detail,
            Lucide.Server,
            Res.string.about_service_always,
        ),
        ConnectedService(
            Res.string.about_service_extension,
            Res.string.about_service_extension_detail,
            Lucide.CloudSync,
            Res.string.about_service_if_set_up,
        ),
        ConnectedService(
            Res.string.about_service_frankfurter,
            Res.string.about_service_frankfurter_detail,
            Lucide.ArrowLeftRight,
            Res.string.about_service_if_turned_on,
        ),
        ConnectedService(
            Res.string.about_service_yahoo,
            Res.string.about_service_yahoo_detail,
            Lucide.ChartNoAxesCombined,
            Res.string.about_service_if_turned_on,
        ),
        ConnectedService(
            Res.string.about_service_coinlore,
            Res.string.about_service_coinlore_detail,
            Lucide.Bitcoin,
            Res.string.about_service_if_turned_on,
        ),
        ConnectedService(
            Res.string.about_service_banks,
            Res.string.about_service_banks_detail,
            Lucide.Landmark,
            Res.string.about_service_if_turned_on,
        ),
        ConnectedService(
            Res.string.about_service_webdav,
            Res.string.about_service_webdav_detail,
            Lucide.Cloud,
            Res.string.about_service_if_set_up,
        ),
        ConnectedService(
            Res.string.about_service_browser,
            Res.string.about_service_browser_detail,
            Lucide.ExternalLink,
            Res.string.about_service_when_tapped,
        ),
    )
