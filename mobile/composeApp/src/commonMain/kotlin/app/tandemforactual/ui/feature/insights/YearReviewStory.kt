@file:Suppress("ktlint:standard:function-naming")

package app.tandemforactual.ui.feature.insights

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.ProgressBarRangeInfo
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.progressBarRangeInfo
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import app.tandemforactual.ui.design.theme.TandemSpacing
import app.tandemforactual.ui.design.theme.TandemTypography
import app.tandemforactual.ui.design.theme.tandemPalette
import app.tandemforactual.ui.generated.resources.Res
import app.tandemforactual.ui.generated.resources.insights_year_review_progress
import org.jetbrains.compose.resources.stringResource

@Composable
internal fun YearReviewJourneyRail(
    scrollState: androidx.compose.foundation.ScrollState,
    modifier: Modifier = Modifier,
) {
    val progress by remember(scrollState) {
        derivedStateOf {
            if (scrollState.maxValue <= 0) 0f else (scrollState.value.toFloat() / scrollState.maxValue).coerceIn(0f, 1f)
        }
    }
    val label = stringResource(Res.string.insights_year_review_progress)
    BoxWithConstraints(
        modifier
            .width(20.dp)
            .fillMaxHeight()
            .padding(vertical = TandemSpacing.extraLarge + TandemSpacing.extraLarge)
            .semantics {
                contentDescription = label
                progressBarRangeInfo = ProgressBarRangeInfo(progress, 0f..1f)
            },
    ) {
        Box(
            Modifier
                .width(2.dp)
                .fillMaxHeight()
                .align(Alignment.Center)
                .background(tandemPalette.outline, CircleShape),
        )
        Box(
            Modifier
                .align(Alignment.TopCenter)
                .offset(y = ((maxHeight - 18.dp).coerceAtLeast(0.dp)) * progress)
                .size(18.dp)
                .background(tandemPalette.surface, CircleShape)
                .border(2.dp, tandemPalette.accent, CircleShape),
        )
    }
}

@Composable
internal fun YearReviewStoryPage(
    number: Int,
    title: String,
    description: String? = null,
    content: @Composable () -> Unit,
) {
    Column(
        Modifier
            .fillMaxWidth()
            .heightIn(min = 420.dp)
            .padding(vertical = TandemSpacing.extraLarge),
        verticalArrangement = Arrangement.spacedBy(TandemSpacing.extraLarge),
    ) {
        Row(
            Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(TandemSpacing.medium),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                number.toString().padStart(2, '0'),
                color = tandemPalette.accent,
                fontSize = TandemTypography.label,
                fontWeight = FontWeight.SemiBold,
            )
            Box(Modifier.weight(1f).heightIn(min = 1.dp).background(tandemPalette.border))
        }
        Column(verticalArrangement = Arrangement.spacedBy(TandemSpacing.small)) {
            Text(
                title,
                modifier = Modifier.semantics { heading() },
                color = tandemPalette.text,
                fontSize = TandemTypography.heroTitle,
                fontWeight = FontWeight.Medium,
                lineHeight = TandemTypography.headingLineHeight,
            )
            description?.let {
                Text(it, color = tandemPalette.muted, fontSize = TandemTypography.body)
            }
        }
        content()
    }
}
