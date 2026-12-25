@file:Suppress("ktlint:standard:function-naming")

package app.tandemforactual.ui.feature.about
import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.items
import androidx.compose.material.Icon
import androidx.compose.material.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import app.tandemforactual.data.actual.containsText
import app.tandemforactual.data.actual.normalisedText
import app.tandemforactual.ui.core.format.formatInteger
import app.tandemforactual.ui.core.state.MerchantIconCatalog
import app.tandemforactual.ui.core.state.MerchantIconNotice
import app.tandemforactual.ui.core.ui.ActivitySearchInput
import app.tandemforactual.ui.design.cards.SurfaceCard
import app.tandemforactual.ui.design.feedback.EmptyStateCard
import app.tandemforactual.ui.design.rows.DividerLine
import app.tandemforactual.ui.design.rows.ListRow
import app.tandemforactual.ui.design.rows.ListRowOptions
import app.tandemforactual.ui.design.rows.RowLeading
import app.tandemforactual.ui.design.rows.SectionCard
import app.tandemforactual.ui.design.rows.breakableAddress
import app.tandemforactual.ui.design.theme.TandemMotion
import app.tandemforactual.ui.design.theme.TandemSpacing
import app.tandemforactual.ui.design.theme.TandemTypography
import app.tandemforactual.ui.design.theme.tandemMotionSpec
import app.tandemforactual.ui.design.theme.tandemPalette
import app.tandemforactual.ui.design.theme.tandemReduceMotion
import app.tandemforactual.ui.generated.resources.Res
import app.tandemforactual.ui.generated.resources.about_brand_site
import app.tandemforactual.ui.generated.resources.about_icons_count
import app.tandemforactual.ui.generated.resources.about_icons_loading
import app.tandemforactual.ui.generated.resources.about_libraries
import app.tandemforactual.ui.generated.resources.about_libraries_count
import app.tandemforactual.ui.generated.resources.about_licenses_search
import app.tandemforactual.ui.generated.resources.about_nothing_matches
import app.tandemforactual.ui.generated.resources.about_nothing_matches_detail
import app.tandemforactual.ui.generated.resources.about_registry_source
import app.tandemforactual.ui.generated.resources.about_registry_source_description
import app.tandemforactual.ui.generated.resources.about_tandem_app
import app.tandemforactual.ui.generated.resources.about_tandem_app_detail
import app.tandemforactual.ui.generated.resources.about_tandem_app_license
import app.tandemforactual.ui.generated.resources.setup_tandem
import com.composables.icons.lucide.Info
import com.composables.icons.lucide.Lucide
import com.composables.icons.lucide.Package
import org.jetbrains.compose.resources.painterResource
import org.jetbrains.compose.resources.pluralStringResource
import org.jetbrains.compose.resources.stringResource

@Composable
internal fun MerchantIconLicensesScreen(
    merchantIconCatalog: MerchantIconCatalog?,
    loadError: String?,
) {
    var query by rememberSaveable { mutableStateOf("") }
    val normalizedQuery = normalisedText(query.trim())

    fun matches(vararg text: String) = normalizedQuery.isEmpty() || text.any { it.containsText(normalizedQuery) }
    val purposes = OPEN_SOURCE_LIBRARIES.map { stringResource(it.purpose) }
    val libraries = OPEN_SOURCE_LIBRARIES.filterIndexed { index, library -> matches(library.name, purposes[index], library.license) }
    val filteredNotices =
        remember(merchantIconCatalog, normalizedQuery) {
            merchantIconCatalog?.notices.orEmpty().filter { matches(it.title, it.license, it.registryUrl, it.brandUrl) }
        }
    Column(
        modifier = Modifier.fillMaxSize().padding(horizontal = TandemSpacing.screen, vertical = TandemSpacing.medium),
        verticalArrangement = Arrangement.spacedBy(TandemSpacing.medium),
    ) {
        ActivitySearchInput(query, onValueChange = { query = it }, placeholder = stringResource(Res.string.about_licenses_search))
        LazyColumn(
            modifier = Modifier.fillMaxWidth().weight(1f),
            contentPadding = PaddingValues(bottom = TandemSpacing.large),
            verticalArrangement = Arrangement.spacedBy(TandemSpacing.small),
        ) {
            libraryItems(libraries)
            item(key = "icons-heading") {
                Text(
                    iconsHeading(loadError, merchantIconCatalog, filteredNotices.size),
                    Modifier.padding(top = TandemSpacing.medium),
                    color = tandemPalette.muted,
                    fontSize = TandemTypography.label,
                )
            }
            if (merchantIconCatalog != null && filteredNotices.isEmpty() && libraries.isEmpty()) {
                item(key = "empty") {
                    EmptyStateCard(
                        stringResource(Res.string.about_nothing_matches),
                        stringResource(Res.string.about_nothing_matches_detail),
                    )
                }
            }
            items(filteredNotices, key = { it.resourceName }) { notice ->
                MerchantIconNoticeCard(
                    notice,
                    Modifier.animateItem(
                        fadeInSpec = tandemMotionSpec(tandemReduceMotion, TandemMotion.REVEAL_MILLIS),
                        placementSpec = tandemMotionSpec(tandemReduceMotion, TandemMotion.CONTENT_SIZE_MILLIS),
                        fadeOutSpec = tandemMotionSpec(tandemReduceMotion, TandemMotion.REVEAL_MILLIS),
                    ),
                )
            }
        }
    }
}

@Composable
private fun iconsHeading(
    loadError: String?,
    merchantIconCatalog: MerchantIconCatalog?,
    shownCount: Int,
): String =
    when {
        loadError != null -> {
            loadError
        }

        merchantIconCatalog == null -> {
            stringResource(Res.string.about_icons_loading)
        }

        else -> {
            stringResource(
                Res.string.about_icons_count,
                formatInteger(shownCount),
                formatInteger(merchantIconCatalog.notices.size),
            )
        }
    }

/** One bundled merchant icon with its license and sources. */
@Composable
private fun MerchantIconNoticeCard(
    notice: MerchantIconNotice,
    modifier: Modifier,
) {
    val registryDescription = stringResource(Res.string.about_registry_source_description, notice.registryUrl)
    SurfaceCard(modifier = modifier) {
        Column(
            Modifier.fillMaxWidth().padding(TandemSpacing.medium),
            verticalArrangement = Arrangement.spacedBy(TandemSpacing.small),
        ) {
            Row(
                horizontalArrangement = Arrangement.spacedBy(TandemSpacing.medium),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Image(
                    painter = painterResource(notice.resource),
                    contentDescription = null,
                    modifier = Modifier.size(34.dp),
                    contentScale = ContentScale.Fit,
                )
                Column(verticalArrangement = Arrangement.spacedBy(TandemSpacing.xxSmall)) {
                    Text(
                        notice.title,
                        color = tandemPalette.text,
                        fontSize = TandemTypography.body,
                        fontWeight = FontWeight.SemiBold,
                    )
                    Text(
                        notice.license.replace("Fair Use", "fair use", ignoreCase = true),
                        color = tandemPalette.muted,
                        fontSize = TandemTypography.label,
                    )
                }
            }
            Text(
                stringResource(Res.string.about_registry_source, notice.registryUrl),
                color = tandemPalette.muted,
                fontSize = TandemTypography.micro,
                lineHeight = TandemTypography.tightLineHeight,
                modifier = Modifier.semantics { contentDescription = registryDescription },
            )
            if (notice.brandUrl.isNotBlank()) {
                Text(
                    stringResource(Res.string.about_brand_site, notice.brandUrl),
                    color = tandemPalette.muted,
                    fontSize = TandemTypography.micro,
                    lineHeight = TandemTypography.tightLineHeight,
                )
            }
        }
    }
}

/** The app's own license and the open-source libraries it uses. */
private fun LazyListScope.libraryItems(libraries: List<OpenSourceLibrary>) {
    item(key = "project") {
        SectionCard(stringResource(Res.string.setup_tandem)) {
            ListRow(
                stringResource(Res.string.about_tandem_app),
                stringResource(Res.string.about_tandem_app_detail),
                stringResource(Res.string.about_tandem_app_license),
                leading = RowLeading.Icon(Lucide.Info),
                options = ListRowOptions(showChevron = false),
            )
        }
    }
    if (libraries.isNotEmpty()) {
        item(key = "libraries") {
            SectionCard(
                stringResource(Res.string.about_libraries),
                pluralStringResource(Res.plurals.about_libraries_count, libraries.size, libraries.size),
            ) {
                libraries.forEachIndexed { index, library ->
                    if (index > 0) DividerLine()
                    val purpose = stringResource(library.purpose)
                    val spoken = listOf(library.name, purpose, library.license).joinToString(", ")
                    ListRow(
                        breakableAddress(library.name),
                        purpose,
                        library.license,
                        leading = RowLeading.Icon(Lucide.Package),
                        options = ListRowOptions(showChevron = false),
                        modifier = Modifier.clearAndSetSemantics { contentDescription = spoken },
                    )
                }
            }
        }
    }
}
