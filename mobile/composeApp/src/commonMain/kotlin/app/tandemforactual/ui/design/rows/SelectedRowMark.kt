package app.tandemforactual.ui.design.rows

import androidx.compose.foundation.background
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp

/** A selected row's wash and the accent bar at its start, which stays visible where the wash alone is too faint. */
internal fun Modifier.selectedRowMark(
    wash: Color,
    bar: Color,
): Modifier =
    background(wash).drawBehind {
        val width = SELECTED_BAR_WIDTH.toPx()
        drawRect(bar, Offset(if (layoutDirection == LayoutDirection.Rtl) size.width - width else 0f, 0f), Size(width, size.height))
    }

private val SELECTED_BAR_WIDTH = 4.dp
