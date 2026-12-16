package app.tandemforactual.ui.design.rows

import androidx.compose.runtime.Composable
import androidx.compose.runtime.ProvidedValue
import androidx.compose.runtime.ReadOnlyComposable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.layout.layout
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.constrainWidth
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.offset
import app.tandemforactual.ui.design.theme.TandemLayout

/** True for rows placed among fields, in a column padded at least [TandemLayout.listRowHorizontalInset] on each side, which they reach into. */
internal val LocalRowsAmongFields = staticCompositionLocalOf { false }

/** Provide with `CompositionLocalProvider(*rowsAmongFields)` around rows placed among fields, so they line up with the fields' edges. */
internal val rowsAmongFields: Array<ProvidedValue<*>> = arrayOf(LocalRowsFillCard provides false, LocalRowsAmongFields provides true)

/** How far a row reaches past its column on each side: its own inset among fields, otherwise nothing. */
internal val rowBleed: Dp
    @Composable
    @ReadOnlyComposable
    get() = if (LocalRowsAmongFields.current && !LocalRowsFillCard.current) TandemLayout.listRowHorizontalInset else 0.dp

/** Widens the content by [inset] on each side while it takes up only its own column, so its touch area and wash reach past it. */
internal fun Modifier.bleedHorizontally(inset: Dp): Modifier =
    if (inset == 0.dp) {
        this
    } else {
        layout { measurable, constraints ->
            val extra = inset.roundToPx() * 2
            val placeable = measurable.measure(constraints.offset(horizontal = extra))
            layout(constraints.constrainWidth(placeable.width - extra), placeable.height) { placeable.place(-extra / 2, 0) }
        }
    }
