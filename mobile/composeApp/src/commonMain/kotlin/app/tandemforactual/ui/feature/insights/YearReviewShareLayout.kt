@file:Suppress("ktlint:standard:function-naming")

package app.tandemforactual.ui.feature.insights

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.dp
import app.tandemforactual.ui.design.theme.TandemSpacing

/**
 * The share sheet's [picture], [choice] of style and [controls], with the picture always seen whole. A [wide] window
 * shows them side by side; a tall one fits the picture into what the rest leaves; one too short for that scrolls, and
 * first shows just the picture and the choice, so nothing is cut at its foot.
 */
@Composable
internal fun YearReviewShareLayout(
    wide: Boolean,
    picture: @Composable () -> Unit,
    choice: @Composable () -> Unit,
    controls: @Composable ColumnScope.() -> Unit,
) {
    val textSteps = LocalDensity.current.fontScale - 1f
    val spacing = Arrangement.spacedBy(TandemSpacing.medium)
    BoxWithConstraints(Modifier.fillMaxWidth()) {
        val room = maxHeight
        when {
            wide -> {
                Row(horizontalArrangement = Arrangement.spacedBy(TandemSpacing.large)) {
                    Box(Modifier.weight(1f), contentAlignment = Alignment.Center) { picture() }
                    Column(Modifier.weight(1f).verticalScroll(rememberScrollState()), spacing) {
                        choice()
                        controls()
                    }
                }
            }

            room < FITTED_ROOM + FITTED_ROOM_PER_TEXT_STEP * textSteps -> {
                Column(Modifier.verticalScroll(rememberScrollState()), spacing) {
                    Column(Modifier.height(room), verticalArrangement = spacing) {
                        Box(Modifier.weight(1f).fillMaxWidth(), contentAlignment = Alignment.Center) { picture() }
                        choice()
                    }
                    controls()
                }
            }

            else -> {
                Column(verticalArrangement = spacing) {
                    Box(Modifier.weight(1f, fill = false).fillMaxWidth(), contentAlignment = Alignment.Center) { picture() }
                    choice()
                    controls()
                }
            }
        }
    }
}

/** The least height that keeps a fitted picture readable above the controls, which grow with the text. */
private val FITTED_ROOM = 480.dp
private val FITTED_ROOM_PER_TEXT_STEP = 260.dp
