@file:Suppress("ktlint:standard:function-naming")

package app.tandemforactual.ui.design.sheets

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.semantics.paneTitle
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import app.tandemforactual.ui.design.buttons.TandemModalCloseButton
import app.tandemforactual.ui.design.buttons.TandemModalHeader
import app.tandemforactual.ui.design.rows.LocalShortRows
import app.tandemforactual.ui.design.templates.FieldAndResults
import app.tandemforactual.ui.design.templates.searchPageCompacts
import app.tandemforactual.ui.design.theme.TandemSpacing

/** How wide a sheet may grow while typing in a low window, so its results have room beside the field. */
private val TYPING_SHEET_MAX_WIDTH = 720.dp

/** How a [SearchSheetCard] looks while it isn't being typed into. */
internal class SearchSheetFrame(
    val modifier: Modifier = Modifier,
    val maxWidth: Dp = SHEET_CARD_MAX_WIDTH,
    val header: (@Composable ColumnScope.() -> Unit)? = null,
    val actions: (@Composable ColumnScope.() -> Unit)? = null,
    val above: (@Composable ColumnScope.() -> Unit)? = null,
    val spacing: Dp = TandemSpacing.small,
)

/**
 * A sheet with a search [field] over its [results]. While typing in a low window its title and header go, so the field and
 * the results get the room, with [fieldEnd] beside the field and [title] kept for screen readers.
 */
@Composable
internal fun SearchSheetCard(
    title: String,
    onClose: () -> Unit,
    field: (@Composable () -> Unit)?,
    frame: SearchSheetFrame = SearchSheetFrame(),
    fieldEnd: @Composable (typing: Boolean) -> Unit = { typing -> if (typing) TandemModalCloseButton(onClick = onClose) },
    results: @Composable ColumnScope.(typing: Boolean) -> Unit,
) {
    var focused by remember { mutableStateOf(false) }
    val typing = searchPageCompacts(focused)
    val header = frame.header ?: { TandemModalHeader(title, onClose = onClose) }
    SheetCard(
        modifier = if (typing) Modifier.semantics { paneTitle = title } else frame.modifier,
        maxWidth = if (typing) TYPING_SHEET_MAX_WIDTH else frame.maxWidth,
        spacing = if (typing) TandemSpacing.small else frame.spacing,
        scrollBody = false,
        slim = typing,
        header = header.takeUnless { typing },
        actions = frame.actions.takeUnless { typing },
    ) {
        val spacing = if (typing) TandemSpacing.small else frame.spacing
        FieldAndResults(
            typing,
            spacing,
            Modifier.weight(1f, fill = false),
            field = {
                Column(verticalArrangement = Arrangement.spacedBy(spacing)) {
                    frame.above?.takeUnless { typing }?.invoke(this)
                    if (field != null) {
                        Row(
                            horizontalArrangement = Arrangement.spacedBy(TandemSpacing.small),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Box(Modifier.weight(1f).onFocusChanged { focused = it.hasFocus }) { field() }
                            fieldEnd(typing)
                        }
                    }
                }
            },
        ) {
            CompositionLocalProvider(LocalShortRows provides typing) {
                Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(spacing)) { results(typing) }
            }
        }
    }
}
