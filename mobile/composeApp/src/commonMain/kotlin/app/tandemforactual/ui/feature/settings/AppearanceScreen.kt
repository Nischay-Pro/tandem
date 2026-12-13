@file:Suppress("ktlint:standard:function-naming")

package app.tandemforactual.ui.feature.settings
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import app.tandemforactual.ui.core.COMFORTABLE_HOME_LAYOUT
import app.tandemforactual.ui.core.state.AppState
import app.tandemforactual.ui.core.state.homeLayout
import app.tandemforactual.ui.design.rows.DividerLine
import app.tandemforactual.ui.design.rows.ListRow
import app.tandemforactual.ui.design.rows.RowLeading
import app.tandemforactual.ui.design.rows.SectionCard
import app.tandemforactual.ui.design.templates.PageColumn
import app.tandemforactual.ui.design.templates.ToggleRow
import app.tandemforactual.ui.design.theme.AccentChoice
import app.tandemforactual.ui.design.theme.TandemLayout
import app.tandemforactual.ui.design.theme.TandemShapes
import app.tandemforactual.ui.design.theme.TandemSpacing
import app.tandemforactual.ui.design.theme.TandemTypography
import app.tandemforactual.ui.design.theme.ThemeMode
import app.tandemforactual.ui.design.theme.tandemPalette
import app.tandemforactual.ui.design.theme.tandemPaletteFor
import app.tandemforactual.ui.generated.resources.Res
import app.tandemforactual.ui.generated.resources.accent_clarity_green
import app.tandemforactual.ui.generated.resources.accent_cobalt
import app.tandemforactual.ui.generated.resources.accent_lagoon
import app.tandemforactual.ui.generated.resources.accent_orchid
import app.tandemforactual.ui.generated.resources.accent_rose
import app.tandemforactual.ui.generated.resources.accent_saffron
import app.tandemforactual.ui.generated.resources.accent_tandem_violet
import app.tandemforactual.ui.generated.resources.accent_warm_terracotta
import app.tandemforactual.ui.generated.resources.appearance_background_and_motion
import app.tandemforactual.ui.generated.resources.appearance_background_low_motion_glow
import app.tandemforactual.ui.generated.resources.appearance_background_soft_gradient
import app.tandemforactual.ui.generated.resources.appearance_background_solid_surface
import app.tandemforactual.ui.generated.resources.appearance_budget_layout
import app.tandemforactual.ui.generated.resources.appearance_color_theme
import app.tandemforactual.ui.generated.resources.appearance_color_theme_description
import app.tandemforactual.ui.generated.resources.appearance_layout_comfortable
import app.tandemforactual.ui.generated.resources.appearance_layout_compact
import app.tandemforactual.ui.generated.resources.appearance_more_accents
import app.tandemforactual.ui.generated.resources.appearance_more_accents_detail
import app.tandemforactual.ui.generated.resources.appearance_palette_clarity
import app.tandemforactual.ui.generated.resources.appearance_palette_clarity_detail
import app.tandemforactual.ui.generated.resources.appearance_palette_modern
import app.tandemforactual.ui.generated.resources.appearance_palette_modern_detail
import app.tandemforactual.ui.generated.resources.appearance_palette_warm
import app.tandemforactual.ui.generated.resources.appearance_palette_warm_detail
import app.tandemforactual.ui.generated.resources.appearance_reduce_motion
import app.tandemforactual.ui.generated.resources.appearance_reduced_motion_off
import app.tandemforactual.ui.generated.resources.appearance_reduced_motion_on
import app.tandemforactual.ui.generated.resources.appearance_theme
import app.tandemforactual.ui.generated.resources.appearance_use_device_setting
import app.tandemforactual.ui.generated.resources.theme_mode_dark
import app.tandemforactual.ui.generated.resources.theme_mode_light
import app.tandemforactual.ui.generated.resources.theme_mode_pure_black
import app.tandemforactual.ui.generated.resources.theme_mode_system
import com.composables.icons.lucide.Lucide
import com.composables.icons.lucide.Smartphone
import org.jetbrains.compose.resources.StringResource
import org.jetbrains.compose.resources.stringResource

@Composable
internal fun AppearanceScreen(state: AppState) {
    val systemIsDark = isSystemInDarkTheme()
    PageColumn {
        SectionCard(stringResource(Res.string.appearance_theme)) {
            ThemeMode.entries.forEachIndexed { index, mode ->
                if (index > 0) DividerLine()
                AppearanceChoiceRow(
                    stringResource(mode.labelRes),
                    selected = state.theme == mode,
                    onClick = { state.theme = mode },
                )
            }
        }
        SectionCard(stringResource(Res.string.appearance_color_theme)) {
            appearancePalettePresets.forEachIndexed { index, preset ->
                if (index > 0) DividerLine()
                AccentChoiceRow(
                    title = stringResource(preset.title),
                    description = stringResource(preset.description),
                    accent = preset.accent,
                    theme = state.theme,
                    systemIsDark = systemIsDark,
                    selected = state.accent == preset.accent,
                ) { state.accent = preset.accent }
            }
        }
        val presetAccents = appearancePalettePresets.mapTo(mutableSetOf()) { it.accent }
        val additionalAccents = AccentChoice.entries.filterNot { it in presetAccents }
        SectionCard(stringResource(Res.string.appearance_more_accents), stringResource(Res.string.appearance_more_accents_detail)) {
            additionalAccents.forEachIndexed { index, accent ->
                if (index > 0) DividerLine()
                AccentChoiceRow(
                    title = stringResource(accent.labelRes),
                    description = null,
                    accent = accent,
                    theme = state.theme,
                    systemIsDark = systemIsDark,
                    selected = state.accent == accent,
                ) { state.accent = accent }
            }
        }
        BackgroundAndMotionSection(state)
        SectionCard(stringResource(Res.string.appearance_budget_layout)) {
            homeLayouts.forEachIndexed { index, (layout, label) ->
                if (index > 0) DividerLine()
                AppearanceChoiceRow(
                    stringResource(label),
                    selected = state.homeLayout == layout,
                    onClick = { state.homeLayout = layout },
                )
            }
        }
    }
}

/** Background style, the reduce-motion switch and a way back to the device's motion setting. */
@Composable
private fun BackgroundAndMotionSection(state: AppState) {
    SectionCard(stringResource(Res.string.appearance_background_and_motion)) {
        backgroundStyles.forEachIndexed { index, (style, label) ->
            if (index > 0) DividerLine()
            AppearanceChoiceRow(
                stringResource(label),
                selected = state.backgroundStyle == style,
                onClick = { state.backgroundStyle = style },
            )
        }
        DividerLine()
        ToggleRow(
            stringResource(Res.string.appearance_reduce_motion),
            checked = state.reduceMotion,
        ) { state.reduceMotionOverride = it }
        if (state.reduceMotionOverride != null) {
            DividerLine()
            ListRow(
                stringResource(Res.string.appearance_use_device_setting),
                if (state.systemReduceMotionEnabled) {
                    stringResource(Res.string.appearance_reduced_motion_on)
                } else {
                    stringResource(Res.string.appearance_reduced_motion_off)
                },
                onClick = { state.reduceMotionOverride = null },
                leading = RowLeading.Icon(Lucide.Smartphone),
            )
        }
    }
}

internal val ThemeMode.labelRes: StringResource
    get() =
        when (this) {
            ThemeMode.SYSTEM -> Res.string.theme_mode_system
            ThemeMode.LIGHT -> Res.string.theme_mode_light
            ThemeMode.DARK -> Res.string.theme_mode_dark
            ThemeMode.PURE_BLACK -> Res.string.theme_mode_pure_black
        }

internal val AccentChoice.labelRes: StringResource
    get() =
        when (this) {
            AccentChoice.ACTUAL_PURPLE -> Res.string.accent_tandem_violet
            AccentChoice.CLARITY -> Res.string.accent_clarity_green
            AccentChoice.WARM -> Res.string.accent_warm_terracotta
            AccentChoice.TEAL -> Res.string.accent_lagoon
            AccentChoice.BLUE -> Res.string.accent_cobalt
            AccentChoice.VIOLET -> Res.string.accent_orchid
            AccentChoice.AMBER -> Res.string.accent_saffron
            AccentChoice.ROSE -> Res.string.accent_rose
        }

private data class AppearancePalettePreset(
    val title: StringResource,
    val description: StringResource,
    val accent: AccentChoice,
)

private val appearancePalettePresets =
    listOf(
        AppearancePalettePreset(
            Res.string.appearance_palette_modern,
            Res.string.appearance_palette_modern_detail,
            AccentChoice.ACTUAL_PURPLE,
        ),
        AppearancePalettePreset(
            Res.string.appearance_palette_clarity,
            Res.string.appearance_palette_clarity_detail,
            AccentChoice.CLARITY,
        ),
        AppearancePalettePreset(Res.string.appearance_palette_warm, Res.string.appearance_palette_warm_detail, AccentChoice.WARM),
    )

private val backgroundStyles =
    listOf(
        "Soft gradient" to Res.string.appearance_background_soft_gradient,
        "Solid surface" to Res.string.appearance_background_solid_surface,
        "Low-motion glow" to Res.string.appearance_background_low_motion_glow,
    )

private val homeLayouts =
    listOf(
        COMFORTABLE_HOME_LAYOUT to Res.string.appearance_layout_comfortable,
        "Compact" to Res.string.appearance_layout_compact,
    )

@Composable
private fun AppearanceChoiceRow(
    title: String,
    selected: Boolean,
    onClick: () -> Unit,
) {
    val palette = tandemPalette
    Row(
        Modifier
            .fillMaxWidth()
            .heightIn(min = TandemLayout.listRowMinHeight)
            .semantics(mergeDescendants = true) { contentDescription = title }
            .selectable(selected = selected, role = Role.RadioButton, onClick = onClick)
            .padding(horizontal = TandemLayout.listRowHorizontalInset, vertical = TandemLayout.listRowVerticalInset),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(TandemLayout.listRowGap),
    ) {
        Text(
            title,
            modifier = Modifier.weight(1f),
            color = palette.text,
            fontSize = TandemTypography.body,
            fontWeight = FontWeight.Medium,
        )
        AppearanceSelectionIndicator(selected)
    }
}

@Composable
private fun AppearanceSelectionIndicator(selected: Boolean) {
    val palette = tandemPalette
    Box(
        Modifier
            .size(22.dp)
            .border(2.dp, if (selected) palette.accent else palette.muted, CircleShape)
            .padding(TandemSpacing.extraSmall),
    ) {
        Box(
            Modifier
                .fillMaxSize()
                .clip(CircleShape)
                .background(if (selected) palette.accent else palette.surface),
        )
    }
}

@Composable
private fun AccentChoiceRow(
    title: String,
    description: String?,
    accent: AccentChoice,
    theme: ThemeMode,
    systemIsDark: Boolean,
    selected: Boolean,
    onClick: () -> Unit,
) {
    val palette = tandemPalette
    val previewPalette = tandemPaletteFor(theme, systemIsDark, accent)
    val rowShape = RoundedCornerShape(TandemShapes.medium)
    val accentDescription = stringResource(Res.string.appearance_color_theme_description, title)
    Row(
        Modifier
            .fillMaxWidth()
            .heightIn(min = if (description == null) TandemLayout.listRowMinHeight else 76.dp)
            .clip(rowShape)
            .background(if (selected) previewPalette.accentSurface else Color.Transparent)
            .semantics(mergeDescendants = true) {
                contentDescription = listOfNotNull(accentDescription, description).joinToString(", ")
            }.selectable(selected = selected, role = Role.RadioButton, onClick = onClick)
            .padding(horizontal = TandemLayout.listRowHorizontalInset, vertical = TandemLayout.listRowVerticalInset),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(TandemLayout.listRowGap),
    ) {
        if (description == null) {
            Box(Modifier.size(22.dp).clip(CircleShape).background(previewPalette.accent))
        } else {
            Row(
                Modifier
                    .clip(RoundedCornerShape(TandemShapes.small))
                    .background(previewPalette.surface)
                    .border(1.dp, previewPalette.border, RoundedCornerShape(TandemShapes.small))
                    .padding(TandemSpacing.extraSmall),
                horizontalArrangement = Arrangement.spacedBy(TandemSpacing.extraSmall),
            ) {
                Box(Modifier.size(14.dp).clip(RoundedCornerShape(TandemShapes.small)).background(previewPalette.accent))
                Box(Modifier.size(14.dp).clip(RoundedCornerShape(TandemShapes.small)).background(previewPalette.raised))
                Box(Modifier.size(14.dp).clip(RoundedCornerShape(TandemShapes.small)).background(previewPalette.border))
            }
        }
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(TandemSpacing.extraSmall)) {
            Text(
                title,
                color = palette.text,
                fontSize = TandemTypography.body,
                fontWeight = FontWeight.Medium,
            )
            if (description != null) {
                Text(
                    description,
                    color = palette.muted,
                    fontSize = TandemTypography.caption,
                )
            }
        }
        AppearanceSelectionIndicator(selected)
    }
}
