@file:Suppress("ktlint:standard:function-naming")

package app.tandemforactual.ui.design.templates

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.Icon
import androidx.compose.material.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import app.tandemforactual.ui.design.cards.SurfaceCard
import app.tandemforactual.ui.design.feedback.AnimatedReveal
import app.tandemforactual.ui.design.feedback.HapticEvent
import app.tandemforactual.ui.design.feedback.InlineMessage
import app.tandemforactual.ui.design.feedback.InlineMessageKind
import app.tandemforactual.ui.design.feedback.LabelText
import app.tandemforactual.ui.design.feedback.rememberTandemHaptics
import app.tandemforactual.ui.design.money.PrivacyAmountText
import app.tandemforactual.ui.design.money.amountAnnotatedString
import app.tandemforactual.ui.design.money.tabularTextStyle
import app.tandemforactual.ui.design.rows.ListRow
import app.tandemforactual.ui.design.rows.RowLeading
import app.tandemforactual.ui.design.theme.TandemIconSize
import app.tandemforactual.ui.design.theme.TandemShapes
import app.tandemforactual.ui.design.theme.TandemSpacing
import app.tandemforactual.ui.design.theme.TandemTypography
import app.tandemforactual.ui.design.theme.tandemPalette
import com.composables.icons.lucide.Check
import com.composables.icons.lucide.Lucide

@Composable
internal fun ToggleRow(
    title: String,
    subtitle: String? = null,
    checked: Boolean,
    enabled: Boolean = true,
    onChange: (Boolean) -> Unit,
) {
    ToggleRowContent(title, subtitle, checked, enabled, leadingIcon = null, onChange = onChange)
}

@Composable
internal fun ToggleRow(
    title: String,
    subtitle: String? = null,
    checked: Boolean,
    enabled: Boolean = true,
    leadingIcon: ImageVector,
    onChange: (Boolean) -> Unit,
) {
    ToggleRowContent(title, subtitle, checked, enabled, leadingIcon, onChange)
}

@Composable
private fun ToggleRowContent(
    title: String,
    subtitle: String?,
    checked: Boolean,
    enabled: Boolean,
    leadingIcon: ImageVector?,
    onChange: (Boolean) -> Unit,
) {
    val haptics = rememberTandemHaptics()
    SettingRowLayout(
        title = title,
        subtitle = subtitle,
        enabled = enabled,
        compactTitle = true,
        leadingIcon = leadingIcon,
        interactionModifier =
            Modifier.toggleable(value = checked, enabled = enabled, role = Role.Switch) {
                haptics.perform(HapticEvent.SELECTION)
                onChange(it)
            },
        onActivate = { onChange(!checked) }.takeIf { enabled },
    ) {
        TandemSwitchTrack(checked, enabled)
    }
}

@Composable
internal fun CheckBoxRow(
    title: String,
    subtitle: String,
    checked: Boolean,
    enabled: Boolean,
    onChange: (Boolean) -> Unit,
) {
    val haptics = rememberTandemHaptics()
    SettingRowLayout(
        title = title,
        subtitle = subtitle,
        enabled = enabled,
        interactionModifier =
            Modifier.toggleable(value = checked, enabled = enabled, role = Role.Checkbox) {
                haptics.perform(HapticEvent.SELECTION)
                onChange(it)
            },
        onActivate = { onChange(!checked) }.takeIf { enabled },
    ) {
        CheckBoxMark(checked, enabled)
    }
}

/** The tick box of a checkbox row; the row carries its checkbox semantics. */
@Composable
internal fun CheckBoxMark(
    checked: Boolean,
    enabled: Boolean,
) {
    val palette = tandemPalette
    val accent = if (enabled) palette.accent else palette.muted
    Box(
        Modifier
            .size(24.dp)
            .clip(RoundedCornerShape(TandemShapes.small))
            .background(if (checked) accent else Color.Transparent)
            .border(1.5.dp, accent, RoundedCornerShape(TandemShapes.small))
            .clearAndSetSemantics {},
        contentAlignment = Alignment.Center,
    ) {
        if (checked) {
            Icon(
                Lucide.Check,
                contentDescription = null,
                modifier = Modifier.size(TandemIconSize.small),
                tint = if (enabled) palette.accentContent else palette.surface,
            )
        }
    }
}

@Composable
internal fun SettingRow(
    title: String,
    subtitle: String? = null,
    value: String? = null,
    icon: ImageVector,
    onClick: () -> Unit,
) {
    ListRow(title, subtitle, value, leading = RowLeading.Icon(icon), onClick = onClick)
}

@Composable
internal fun InfoBubble(text: String) {
    InlineMessage(text, InlineMessageKind.INFO)
}

@Composable
internal fun AmountHero(
    label: String,
    amount: String,
    supporting: String?,
    action: (() -> Unit)? = null,
) {
    val palette = tandemPalette
    SurfaceCard(onClick = action) {
        Column(
            modifier = Modifier.fillMaxWidth().padding(horizontal = TandemSpacing.large, vertical = TandemSpacing.large),
            verticalArrangement = Arrangement.spacedBy(TandemSpacing.small),
            horizontalAlignment = Alignment.Start,
        ) {
            LabelText(label)
            PrivacyAmountText(
                amount,
                privacyModeEnabled = false,
                color = palette.text,
                fontSize = TandemTypography.amount,
                fontWeight = FontWeight.Bold,
            )
            supporting?.let {
                Text(amountAnnotatedString(it), color = palette.muted, fontSize = TandemTypography.label, style = tabularTextStyle)
            }
        }
    }
}

@Composable
internal fun AnimatedErrorMessage(text: String?) {
    var retainedText by remember { mutableStateOf(text) }
    LaunchedEffect(text) {
        if (text != null) retainedText = text
    }
    AnimatedReveal(visible = text != null) {
        InlineMessage(text ?: retainedText.orEmpty(), InlineMessageKind.ERROR)
    }
}
