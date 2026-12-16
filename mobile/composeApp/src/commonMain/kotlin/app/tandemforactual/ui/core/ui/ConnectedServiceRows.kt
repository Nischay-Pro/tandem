@file:Suppress("ktlint:standard:function-naming")

package app.tandemforactual.ui.core.ui

import androidx.compose.runtime.Composable
import app.tandemforactual.ui.design.rows.DividerLine
import app.tandemforactual.ui.design.rows.ListRow
import app.tandemforactual.ui.design.rows.ListRowOptions
import app.tandemforactual.ui.design.rows.RowLeading
import org.jetbrains.compose.resources.stringResource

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
