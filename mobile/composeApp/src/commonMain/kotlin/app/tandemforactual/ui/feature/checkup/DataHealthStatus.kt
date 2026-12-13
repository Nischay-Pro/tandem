@file:Suppress("ktlint:standard:function-naming")

package app.tandemforactual.ui.feature.checkup

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.Icon
import androidx.compose.material.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import app.tandemforactual.data.actual.HealthIssue
import app.tandemforactual.ui.design.feedback.EmptyStateCard
import app.tandemforactual.ui.design.rows.SectionCard
import app.tandemforactual.ui.design.templates.tandemListItemModifier
import app.tandemforactual.ui.design.theme.TandemLayout
import app.tandemforactual.ui.design.theme.TandemLogoLoader
import app.tandemforactual.ui.design.theme.TandemMotion
import app.tandemforactual.ui.design.theme.TandemSpacing
import app.tandemforactual.ui.design.theme.TandemTypography
import app.tandemforactual.ui.design.theme.tandemAlloFamily
import app.tandemforactual.ui.design.theme.tandemBreathing
import app.tandemforactual.ui.design.theme.tandemPalette
import app.tandemforactual.ui.design.theme.tandemReduceMotion
import app.tandemforactual.ui.generated.resources.Res
import app.tandemforactual.ui.generated.resources.checkup_all_clear
import app.tandemforactual.ui.generated.resources.checkup_all_clear_detail
import app.tandemforactual.ui.generated.resources.checkup_all_clear_title
import app.tandemforactual.ui.generated.resources.checkup_checked_now
import app.tandemforactual.ui.generated.resources.checkup_checking
import app.tandemforactual.ui.generated.resources.checkup_checking_again
import app.tandemforactual.ui.generated.resources.checkup_checking_progress
import app.tandemforactual.ui.generated.resources.checkup_checking_short
import app.tandemforactual.ui.generated.resources.checkup_failed_message
import app.tandemforactual.ui.generated.resources.checkup_failed_short
import app.tandemforactual.ui.generated.resources.checkup_failed_title
import app.tandemforactual.ui.generated.resources.checkup_things_to_look_at
import com.composables.icons.lucide.CircleCheck
import com.composables.icons.lucide.Lucide
import org.jetbrains.compose.resources.pluralStringResource
import org.jetbrains.compose.resources.stringResource

internal fun LazyListScope.dataHealthStatusItem(
    found: List<HealthIssue>?,
    ruleFindingsCount: Int,
    loading: Boolean,
) {
    when {
        found == null && loading -> {
            item(key = "loading") { Box(tandemListItemModifier(tandemReduceMotion)) { DataHealthCheckingState() } }
        }

        found == null -> {
            item(key = "error") {
                Box(tandemListItemModifier(tandemReduceMotion)) {
                    EmptyStateCard(
                        stringResource(Res.string.checkup_failed_title),
                        stringResource(Res.string.checkup_failed_message),
                    )
                }
            }
        }

        found.isEmpty() && ruleFindingsCount == 0 -> {
            item(key = "clear") { Box(tandemListItemModifier(tandemReduceMotion)) { DataHealthAllClearCard() } }
        }
    }
}

@Composable
internal fun DataHealthCheckingState() {
    val palette = tandemPalette
    Column(
        Modifier.fillMaxWidth().padding(vertical = TandemSpacing.extraLarge),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(TandemSpacing.medium),
    ) {
        TandemLogoLoader(Modifier.size(72.dp), contentDescription = stringResource(Res.string.checkup_checking))
        Text(stringResource(Res.string.checkup_checking_progress), color = palette.muted, fontSize = TandemTypography.compactBody)
    }
}

@Composable
internal fun DataHealthAllClearCard() {
    val palette = tandemPalette
    SectionCard(
        stringResource(Res.string.checkup_all_clear_title),
        stringResource(Res.string.checkup_all_clear_detail),
    ) {
        Row(
            Modifier
                .fillMaxWidth()
                .defaultMinSize(minHeight = TandemLayout.listRowMinHeight)
                .padding(horizontal = TandemLayout.listRowHorizontalInset, vertical = TandemLayout.listRowVerticalInset),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(TandemLayout.listRowGap),
        ) {
            Box(
                Modifier
                    .size(TandemLayout.listRowLeadingSize)
                    .tandemBreathing(
                        minScale = 0.94f,
                        minAlpha = 0.78f,
                        durationMillis = TandemMotion.CALM_BREATH_MILLIS,
                        label = "checkup-clear-breath",
                    ).clip(CircleShape)
                    .background(palette.positive.copy(alpha = 0.14f)),
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    Lucide.CircleCheck,
                    contentDescription = null,
                    modifier = Modifier.size(TandemLayout.compactListRowIconSize),
                    tint = palette.positive,
                )
            }
            Text(
                stringResource(Res.string.checkup_checked_now),
                color = palette.text,
                fontSize = TandemTypography.body,
                fontWeight = FontWeight.Medium,
            )
        }
    }
}

/** The budget name and how many things the checkup found. */
@Composable
internal fun DataHealthSummary(
    budgetName: String,
    found: List<HealthIssue>?,
    ruleFindings: Int,
    loading: Boolean,
) {
    val palette = tandemPalette
    Column(verticalArrangement = Arrangement.spacedBy(TandemSpacing.extraSmall)) {
        Text(
            if (loading && found != null) stringResource(Res.string.checkup_checking_again) else budgetName,
            color = palette.muted,
            fontSize = TandemTypography.body,
        )
        Text(
            when {
                found == null && loading -> {
                    stringResource(Res.string.checkup_checking_short)
                }

                found == null -> {
                    stringResource(Res.string.checkup_failed_short)
                }

                found.isEmpty() && ruleFindings == 0 -> {
                    stringResource(Res.string.checkup_all_clear)
                }

                else -> {
                    val count = found.sumOf { it.rows.size } + ruleFindings
                    pluralStringResource(Res.plurals.checkup_things_to_look_at, count, count)
                }
            },
            color = palette.text,
            fontSize = TandemTypography.heroTitle,
            fontWeight = FontWeight.SemiBold,
            fontFamily = tandemAlloFamily(),
        )
    }
}
