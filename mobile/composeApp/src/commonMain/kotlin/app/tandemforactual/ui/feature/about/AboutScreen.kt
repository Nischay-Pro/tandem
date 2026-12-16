@file:Suppress("ktlint:standard:function-naming")

package app.tandemforactual.ui.feature.about
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material.Icon
import androidx.compose.material.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import app.tandemforactual.ui.core.format.platformAppVersionName
import app.tandemforactual.ui.core.session.LocalCrashReports
import app.tandemforactual.ui.core.session.LocalShareText
import app.tandemforactual.ui.core.session.SUPPORTED_ACTUAL_RELEASES
import app.tandemforactual.ui.core.state.AppNavigation
import app.tandemforactual.ui.core.state.AppRoute
import app.tandemforactual.ui.design.cards.SurfaceCard
import app.tandemforactual.ui.design.feedback.Badge
import app.tandemforactual.ui.design.feedback.InlineMessage
import app.tandemforactual.ui.design.feedback.InlineMessageKind
import app.tandemforactual.ui.design.rows.DividerLine
import app.tandemforactual.ui.design.rows.ListRow
import app.tandemforactual.ui.design.rows.RowLeading
import app.tandemforactual.ui.design.rows.SectionCard
import app.tandemforactual.ui.design.templates.AnimatedErrorMessage
import app.tandemforactual.ui.design.templates.Heading
import app.tandemforactual.ui.design.templates.PageColumn
import app.tandemforactual.ui.design.theme.TandemBrandMark
import app.tandemforactual.ui.design.theme.TandemSpacing
import app.tandemforactual.ui.design.theme.TandemTypography
import app.tandemforactual.ui.design.theme.tandemAlloFamily
import app.tandemforactual.ui.design.theme.tandemPalette
import app.tandemforactual.ui.generated.resources.Res
import app.tandemforactual.ui.generated.resources.about_app_icon
import app.tandemforactual.ui.generated.resources.about_crash_reports
import app.tandemforactual.ui.generated.resources.about_crash_reports_delete
import app.tandemforactual.ui.generated.resources.about_crash_reports_detail
import app.tandemforactual.ui.generated.resources.about_crash_reports_none
import app.tandemforactual.ui.generated.resources.about_crash_reports_none_detail
import app.tandemforactual.ui.generated.resources.about_crash_reports_saved
import app.tandemforactual.ui.generated.resources.about_crash_reports_share
import app.tandemforactual.ui.generated.resources.about_disclaimer
import app.tandemforactual.ui.generated.resources.about_licenses
import app.tandemforactual.ui.generated.resources.about_licenses_detail
import app.tandemforactual.ui.generated.resources.about_offline_note
import app.tandemforactual.ui.generated.resources.about_project
import app.tandemforactual.ui.generated.resources.about_project_license
import app.tandemforactual.ui.generated.resources.about_supported_server
import app.tandemforactual.ui.generated.resources.about_supported_server_detail
import app.tandemforactual.ui.generated.resources.about_supported_server_range
import app.tandemforactual.ui.generated.resources.about_tagline
import app.tandemforactual.ui.generated.resources.about_title
import app.tandemforactual.ui.generated.resources.about_version
import app.tandemforactual.ui.generated.resources.setup_tandem
import com.composables.icons.lucide.Info
import com.composables.icons.lucide.Lucide
import com.composables.icons.lucide.Server
import com.composables.icons.lucide.Share2
import com.composables.icons.lucide.ShieldCheck
import com.composables.icons.lucide.Trash2
import org.jetbrains.compose.resources.pluralStringResource
import org.jetbrains.compose.resources.stringResource

@Composable
internal fun AboutScreen(
    merchantIconMatcherLoadError: String?,
    navigation: AppNavigation,
) {
    PageColumn {
        Heading(stringResource(Res.string.about_title), stringResource(Res.string.about_tagline))
        SurfaceCard {
            Column(
                Modifier.fillMaxWidth().padding(horizontal = TandemSpacing.extraLarge, vertical = TandemSpacing.extraLarge),
                verticalArrangement = Arrangement.spacedBy(TandemSpacing.medium),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                TandemBrandMark(Modifier.size(84.dp), contentDescription = stringResource(Res.string.about_app_icon))
                Text(
                    stringResource(Res.string.setup_tandem),
                    color = tandemPalette.text,
                    fontSize = TandemTypography.pageTitle,
                    fontWeight = FontWeight.Bold,
                    fontFamily = tandemAlloFamily(),
                )
                Badge(stringResource(Res.string.about_version, platformAppVersionName()))
                InlineMessage(stringResource(Res.string.about_offline_note), InlineMessageKind.INFO)
                InlineMessage(stringResource(Res.string.about_disclaimer), InlineMessageKind.INFO)
            }
        }
        SectionCard(stringResource(Res.string.about_project)) {
            ListRow(
                stringResource(Res.string.about_supported_server),
                stringResource(Res.string.about_supported_server_detail),
                supportedActualServers(),
                leading = RowLeading.Icon(Lucide.Server),
            )
            DividerLine()
            ListRow(stringResource(Res.string.about_project_license), "GNU AGPL-3.0-or-later", leading = RowLeading.Icon(Lucide.Info))
        }
        ConnectedServicesSection()
        CrashReportsSection()
        SurfaceCard {
            ListRow(
                stringResource(Res.string.about_licenses),
                stringResource(Res.string.about_licenses_detail),
                leading = RowLeading.Icon(Lucide.Info),
                onClick = { navigation.open(AppRoute.MERCHANT_ICON_LICENSES) },
            )
        }
        AnimatedErrorMessage(merchantIconMatcherLoadError)
    }
}

@Composable
private fun CrashReportsSection() {
    val reports = LocalCrashReports.current ?: return
    val share = LocalShareText.current
    var count by remember { mutableStateOf(reports.count()) }
    SectionCard(stringResource(Res.string.about_crash_reports), stringResource(Res.string.about_crash_reports_detail)) {
        if (count == 0) {
            ListRow(
                stringResource(Res.string.about_crash_reports_none),
                stringResource(Res.string.about_crash_reports_none_detail),
                leading = RowLeading.Icon(Lucide.ShieldCheck),
            )
        } else {
            ListRow(
                stringResource(Res.string.about_crash_reports_share),
                pluralStringResource(Res.plurals.about_crash_reports_saved, count, count),
                leading = RowLeading.Icon(Lucide.Share2),
                onClick = share?.let { send -> { reports.latest()?.let(send) } },
            )
            DividerLine()
            ListRow(
                stringResource(Res.string.about_crash_reports_delete),
                leading = RowLeading.Icon(Lucide.Trash2),
                onClick = {
                    reports.clear()
                    count = reports.count()
                },
            )
        }
    }
}

/** The oldest and newest Actual release Tandem supports, such as “26.11 to 26.12”. */
@Composable
private fun supportedActualServers(): String {
    val oldest = SUPPORTED_ACTUAL_RELEASES.first().substringBeforeLast('.')
    val newest = SUPPORTED_ACTUAL_RELEASES.last().substringBeforeLast('.')
    return if (oldest == newest) oldest else stringResource(Res.string.about_supported_server_range, oldest, newest)
}
