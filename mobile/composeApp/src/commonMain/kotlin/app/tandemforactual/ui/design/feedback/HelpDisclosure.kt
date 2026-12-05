@file:Suppress("ktlint:standard:function-naming")

package app.tandemforactual.ui.design.feedback

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.Icon
import androidx.compose.material.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.font.FontWeight
import app.tandemforactual.ui.design.buttons.MIN_TOUCH_TARGET
import app.tandemforactual.ui.design.theme.TandemIconSize
import app.tandemforactual.ui.design.theme.TandemMotion
import app.tandemforactual.ui.design.theme.TandemShapes
import app.tandemforactual.ui.design.theme.TandemSpacing
import app.tandemforactual.ui.design.theme.TandemTypography
import app.tandemforactual.ui.design.theme.tandemMotionSpec
import app.tandemforactual.ui.design.theme.tandemPalette
import app.tandemforactual.ui.design.theme.tandemReduceMotion
import app.tandemforactual.ui.generated.resources.Res
import app.tandemforactual.ui.generated.resources.help_disclosure_collapsed
import app.tandemforactual.ui.generated.resources.help_disclosure_expanded
import com.composables.icons.lucide.ChevronRight
import com.composables.icons.lucide.Lucide
import org.jetbrains.compose.resources.stringResource

/** A quiet question that opens a short answer in place, for help that only some people need. */
@Composable
internal fun HelpDisclosure(
    question: String,
    answer: String,
    modifier: Modifier = Modifier,
) {
    val palette = tandemPalette
    var open by rememberSaveable(question) { mutableStateOf(false) }
    val rotation by animateFloatAsState(
        if (open) 90f else 0f,
        tandemMotionSpec(tandemReduceMotion, TandemMotion.CONTROL_MILLIS),
        label = "help-disclosure-chevron",
    )
    val state = stringResource(if (open) Res.string.help_disclosure_expanded else Res.string.help_disclosure_collapsed)
    Column(modifier.fillMaxWidth()) {
        Row(
            Modifier
                .heightIn(min = MIN_TOUCH_TARGET)
                .clip(RoundedCornerShape(TandemShapes.small))
                .clickable(role = Role.Button) { open = !open }
                .semantics { stateDescription = state }
                .padding(end = TandemSpacing.small),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(TandemSpacing.extraSmall),
        ) {
            Icon(
                Lucide.ChevronRight,
                contentDescription = null,
                modifier = Modifier.size(TandemIconSize.small).graphicsLayer { rotationZ = rotation },
                tint = palette.accent,
            )
            Text(question, color = palette.accent, fontSize = TandemTypography.label, fontWeight = FontWeight.SemiBold)
        }
        AnimatedReveal(visible = open) {
            Text(
                answer,
                Modifier.padding(start = TandemIconSize.small + TandemSpacing.extraSmall, bottom = TandemSpacing.small),
                color = palette.muted,
                fontSize = TandemTypography.label,
                lineHeight = TandemTypography.compactLineHeight,
            )
        }
    }
}
