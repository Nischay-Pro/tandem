@file:Suppress("ktlint:standard:function-naming")

package app.tandemforactual.ui.feature.insights

import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.graphics.layer.GraphicsLayer
import androidx.compose.ui.graphics.layer.drawLayer
import androidx.compose.ui.graphics.rememberGraphicsLayer
import androidx.compose.ui.unit.dp
import app.tandemforactual.ui.core.PNG_MIME_TYPE
import app.tandemforactual.ui.core.format.platformDeviceRegion
import app.tandemforactual.ui.core.platform.rememberFileHandOff
import app.tandemforactual.ui.core.platform.rememberTextSharer
import app.tandemforactual.ui.core.platform.toPngBytes
import app.tandemforactual.ui.core.state.AppState
import app.tandemforactual.ui.design.buttons.SegmentedSelector
import app.tandemforactual.ui.design.buttons.TandemActionButton
import app.tandemforactual.ui.design.buttons.TandemActionButtonTone
import app.tandemforactual.ui.design.buttons.TandemModalHeader
import app.tandemforactual.ui.design.feedback.InlineMessage
import app.tandemforactual.ui.design.feedback.InlineMessageKind
import app.tandemforactual.ui.design.sheets.SHEET_CARD_MAX_WIDTH
import app.tandemforactual.ui.design.sheets.SheetCard
import app.tandemforactual.ui.design.sheets.TandemTaskSheet
import app.tandemforactual.ui.design.templates.ToggleRow
import app.tandemforactual.ui.design.theme.TandemShapes
import app.tandemforactual.ui.design.theme.currentWindowSizeInfo
import app.tandemforactual.ui.generated.resources.Res
import app.tandemforactual.ui.generated.resources.insights_year_review_include_amounts
import app.tandemforactual.ui.generated.resources.insights_year_review_poster_christmas
import app.tandemforactual.ui.generated.resources.insights_year_review_poster_summer
import app.tandemforactual.ui.generated.resources.insights_year_review_poster_winter
import app.tandemforactual.ui.generated.resources.insights_year_review_share_failed
import app.tandemforactual.ui.generated.resources.insights_year_review_share_link
import app.tandemforactual.ui.generated.resources.insights_year_review_share_picture
import app.tandemforactual.ui.generated.resources.insights_year_review_share_tandem
import app.tandemforactual.ui.generated.resources.insights_year_review_share_text
import com.composables.icons.lucide.Lucide
import com.composables.icons.lucide.Share2
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.jetbrains.compose.resources.stringResource

/** A preview of the picture to share. Whether it shows amounts is asked every time and not kept. */
@Composable
internal fun YearReviewShareSheet(
    state: AppState,
    report: YearReviewFigures,
    onDismiss: () -> Unit,
) {
    var includeAmounts by remember { mutableStateOf(false) }
    var style by remember { mutableStateOf(YearReviewPosterStyle.CHRISTMAS) }
    val layer = rememberGraphicsLayer()
    val export = remember { YearReviewExport() }
    val shareText = rememberTextSharer()
    val offersAmounts = yearReviewPosterOffersAmounts(report, state.privacyModeEnabled)
    val invitation = yearReviewShareText(stringResource(Res.string.insights_year_review_share_text))
    val window = currentWindowSizeInfo()
    val wide = window.compactHeight && window.widthDp > window.heightDp
    TandemTaskSheet(visible = true, onDismissRequest = onDismiss, onDismissed = {}) {
        SheetCard(
            maxWidth = if (wide) WIDE_SHEET_WIDTH else SHEET_CARD_MAX_WIDTH,
            scrollBody = false,
            header = { TandemModalHeader(stringResource(Res.string.insights_year_review_share_tandem), onClose = onDismiss) },
        ) {
            YearReviewShareLayout(
                wide,
                picture = {
                    YearReviewPoster(
                        state,
                        report,
                        includeAmounts && offersAmounts,
                        Modifier.clip(RoundedCornerShape(TandemShapes.large)),
                        artwork =
                            Modifier.drawWithContent {
                                val content = this
                                layer.record { content.drawContent() }
                                drawLayer(layer)
                            },
                        style = style,
                    )
                },
                choice = { YearReviewPosterStyleChoice(style) { style = it } },
            ) {
                if (export.failed) {
                    InlineMessage(
                        stringResource(Res.string.insights_year_review_share_failed),
                        InlineMessageKind.ERROR,
                        onDismiss = { export.failed = false },
                    )
                }
                if (offersAmounts) {
                    ToggleRow(
                        stringResource(Res.string.insights_year_review_include_amounts),
                        checked = includeAmounts,
                        onChange = { includeAmounts = it },
                    )
                }
                YearReviewSharePictureButton("tandem-${report.year}.png", layer, export)
                TandemActionButton(
                    stringResource(Res.string.insights_year_review_share_link),
                    TandemActionButtonTone.NEUTRAL,
                    modifier = Modifier.fillMaxWidth(),
                    onClick = { shareText(invitation) },
                )
            }
        }
    }
}

private val WIDE_SHEET_WIDTH = 760.dp

@Composable
private fun YearReviewSharePictureButton(
    fileName: String,
    layer: GraphicsLayer,
    export: YearReviewExport,
) {
    val scope = rememberCoroutineScope()
    val shareFile = rememberFileHandOff()
    TandemActionButton(
        stringResource(Res.string.insights_year_review_share_picture),
        TandemActionButtonTone.PRIMARY,
        modifier = Modifier.fillMaxWidth(),
        icon = Lucide.Share2,
        loading = export.running,
        onClick = {
            export.start(scope) {
                val image = layer.toImageBitmap()
                val png = withContext(Dispatchers.Default) { image.toPngBytes() }
                shareFile(fileName, PNG_MIME_TYPE, png)
            }
        },
    )
}

@Composable
private fun YearReviewPosterStyleChoice(
    chosen: YearReviewPosterStyle,
    onChoose: (YearReviewPosterStyle) -> Unit,
) {
    val labels =
        listOf(
            stringResource(Res.string.insights_year_review_poster_christmas),
            stringResource(
                if (yearReviewIsSouthern(platformDeviceRegion())) {
                    Res.string.insights_year_review_poster_summer
                } else {
                    Res.string.insights_year_review_poster_winter
                },
            ),
        )
    val options = YearReviewPosterStyle.entries.map { labels[it.ordinal] to (it == chosen) }
    SegmentedSelector(options) { onChoose(YearReviewPosterStyle.entries[it]) }
}
