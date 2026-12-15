@file:Suppress("ktlint:standard:function-naming")

package app.tandemforactual.ui.feature.about

import androidx.compose.runtime.Composable
import app.tandemforactual.ui.design.rows.DividerLine
import app.tandemforactual.ui.design.rows.ListRow
import app.tandemforactual.ui.design.rows.ListRowOptions
import app.tandemforactual.ui.design.rows.RowLeading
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

/** Each service Tandem can contact, what it gets and when, one row each. */
@Composable
internal fun ConnectedServiceRows() {
    connectedServices.forEachIndexed { index, service ->
        if (index > 0) DividerLine()
        ListRow(
            stringResource(service.name),
            stringResource(service.detail),
            stringResource(service.whenContacted),
            leading = RowLeading.Icon(service.icon),
            options = ListRowOptions(showChevron = false),
        )
    }
}
