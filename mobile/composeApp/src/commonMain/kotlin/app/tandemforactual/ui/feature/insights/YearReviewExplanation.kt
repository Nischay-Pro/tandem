@file:Suppress("ktlint:standard:function-naming")

package app.tandemforactual.ui.feature.insights

import androidx.compose.material.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.MutableState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import app.tandemforactual.ui.design.buttons.TandemIconButton
import app.tandemforactual.ui.design.buttons.TandemModalHeader
import app.tandemforactual.ui.design.sheets.SheetCard
import app.tandemforactual.ui.design.sheets.TandemTaskSheet
import app.tandemforactual.ui.design.theme.LocalTandemPalette
import app.tandemforactual.ui.design.theme.TandemIconSize
import app.tandemforactual.ui.design.theme.TandemPalette
import app.tandemforactual.ui.design.theme.TandemTypography
import app.tandemforactual.ui.design.theme.tandemPalette
import com.composables.icons.lucide.Info
import com.composables.icons.lucide.Lucide

/** The app's own palette, which a sheet opened from a page needs: a page's text colours are made for its sky. */
internal val LocalYearReviewAppPalette = staticCompositionLocalOf<TandemPalette?> { null }

/** Set while a fact's sheet is open over the pages. */
internal val LocalYearReviewExplaining = staticCompositionLocalOf<MutableState<Boolean>?> { null }

/** A circled i beside a fact's sentence that opens a sheet with what the sentence leaves out. */
@Composable
internal fun YearReviewExplanation(
    title: String,
    explanation: String,
    tint: Color,
) {
    var open by rememberSaveable(title) { mutableStateOf(false) }
    val explaining = LocalYearReviewExplaining.current
    DisposableEffect(open) {
        // Not read again on the way out, where it already says closed.
        if (open) {
            explaining?.value = true
            onDispose { explaining?.value = false }
        } else {
            onDispose {}
        }
    }
    TandemIconButton(Lucide.Info, title, iconSizeDp = TandemIconSize.medium.value.toInt(), tint = tint) { open = true }
    CompositionLocalProvider(LocalTandemPalette provides (LocalYearReviewAppPalette.current ?: tandemPalette)) {
        TandemTaskSheet(visible = open, onDismissRequest = { open = false }, onDismissed = {}) {
            SheetCard(header = { TandemModalHeader(title, onClose = { open = false }) }) {
                Text(explanation, color = tandemPalette.text, fontSize = TandemTypography.body)
            }
        }
    }
}
