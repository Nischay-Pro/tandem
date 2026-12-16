@file:Suppress("ktlint:standard:function-naming")

package app.tandemforactual.ui.feature.about

import androidx.compose.runtime.Composable
import app.tandemforactual.ui.core.ui.ConnectedServiceRows
import app.tandemforactual.ui.design.rows.SectionCard
import app.tandemforactual.ui.generated.resources.Res
import app.tandemforactual.ui.generated.resources.about_services
import app.tandemforactual.ui.generated.resources.about_services_detail
import org.jetbrains.compose.resources.stringResource

@Composable
internal fun ConnectedServicesSection() {
    SectionCard(stringResource(Res.string.about_services), stringResource(Res.string.about_services_detail)) {
        ConnectedServiceRows()
    }
}
