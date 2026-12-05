@file:Suppress("ktlint:standard:function-naming")

package app.tandemforactual.ui.feature.settings

import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import app.tandemforactual.ui.core.automation.AutomationApp
import app.tandemforactual.ui.core.automation.AutomationApps
import app.tandemforactual.ui.design.feedback.BodyText
import app.tandemforactual.ui.design.rows.DividerLine
import app.tandemforactual.ui.design.rows.ListRow
import app.tandemforactual.ui.design.rows.RowLeading
import app.tandemforactual.ui.design.rows.SectionCard
import app.tandemforactual.ui.design.rows.SectionCardBody
import app.tandemforactual.ui.design.sheets.DestructiveConfirmationDialog
import app.tandemforactual.ui.generated.resources.Res
import app.tandemforactual.ui.generated.resources.automation_apps_cancel
import app.tandemforactual.ui.generated.resources.automation_apps_none
import app.tandemforactual.ui.generated.resources.automation_apps_revoke
import app.tandemforactual.ui.generated.resources.automation_apps_revoke_detail
import app.tandemforactual.ui.generated.resources.automation_apps_revoke_message
import app.tandemforactual.ui.generated.resources.automation_apps_revoke_title
import app.tandemforactual.ui.generated.resources.automation_apps_title
import com.composables.icons.lucide.KeyRound
import com.composables.icons.lucide.Lucide
import org.jetbrains.compose.resources.stringResource

/** The automation apps holding a key, each removable; removing one stops everything it saved from Tandem. */
@Composable
internal fun AutomationAppsSection(apps: AutomationApps) {
    var holders by remember(apps) { mutableStateOf(apps.list()) }
    var revoking by remember { mutableStateOf<AutomationApp?>(null) }
    SectionCard(stringResource(Res.string.automation_apps_title)) {
        if (holders.isEmpty()) {
            SectionCardBody { BodyText(stringResource(Res.string.automation_apps_none)) }
        }
        holders.forEachIndexed { index, app ->
            if (index > 0) DividerLine()
            ListRow(
                app.name,
                stringResource(Res.string.automation_apps_revoke_detail),
                leading = RowLeading.Icon(Lucide.KeyRound),
                onClick = { revoking = app },
            )
        }
    }
    revoking?.let { app ->
        DestructiveConfirmationDialog(
            title = stringResource(Res.string.automation_apps_revoke_title, app.name),
            message = stringResource(Res.string.automation_apps_revoke_message, app.name),
            confirmLabel = stringResource(Res.string.automation_apps_revoke),
            dismissLabel = stringResource(Res.string.automation_apps_cancel),
            onDismissRequest = { revoking = null },
        ) {
            apps.revoke(app.id)
            holders = apps.list()
            revoking = null
        }
    }
}
