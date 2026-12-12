@file:Suppress("ktlint:standard:function-naming")

package app.tandemforactual.ui.design.templates

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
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
import app.tandemforactual.ui.design.icons.LabelMemo
import app.tandemforactual.ui.design.icons.labelWords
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
import com.composables.icons.lucide.Bell
import com.composables.icons.lucide.BriefcaseBusiness
import com.composables.icons.lucide.CalendarDays
import com.composables.icons.lucide.CarFront
import com.composables.icons.lucide.Carrot
import com.composables.icons.lucide.Check
import com.composables.icons.lucide.CircleAlert
import com.composables.icons.lucide.CloudSync
import com.composables.icons.lucide.Coffee
import com.composables.icons.lucide.Database
import com.composables.icons.lucide.Eye
import com.composables.icons.lucide.FingerprintPattern
import com.composables.icons.lucide.HeartPulse
import com.composables.icons.lucide.House
import com.composables.icons.lucide.Info
import com.composables.icons.lucide.KeyRound
import com.composables.icons.lucide.LayoutDashboard
import com.composables.icons.lucide.LockKeyhole
import com.composables.icons.lucide.Lucide
import com.composables.icons.lucide.NotepadText
import com.composables.icons.lucide.Palette
import com.composables.icons.lucide.PawPrint
import com.composables.icons.lucide.Plane
import com.composables.icons.lucide.Receipt
import com.composables.icons.lucide.Server
import com.composables.icons.lucide.ShieldCheck
import com.composables.icons.lucide.Shirt
import com.composables.icons.lucide.ShoppingCart
import com.composables.icons.lucide.Smartphone
import com.composables.icons.lucide.Tags
import com.composables.icons.lucide.Utensils
import com.composables.icons.lucide.WalletCards
import com.composables.icons.lucide.Zap

private class FinanceIconRule(
    val icon: ImageVector,
    val phrases: List<List<String>>,
)

private fun rule(
    icon: ImageVector,
    vararg phrases: String,
) = FinanceIconRule(icon, phrases.map(::labelWords))

private val financeIconRules by lazy {
    listOf(
        rule(Lucide.FingerprintPattern, "biometric", "fingerprint"),
        rule(Lucide.Eye, "read-only", "read only", "view only"),
        rule(Lucide.LockKeyhole, "password"),
        rule(Lucide.KeyRound, "credential", "security key"),
        rule(Lucide.CircleAlert, "conflict", "attention needed", "needs attention", "review", "reason", "rejected"),
        rule(Lucide.CloudSync, "queued", "pending", "outbox", "changes", "local edits"),
        rule(Lucide.Receipt, "transaction", "transactions", "purchase", "receipt", "payee", "merchant"),
        rule(Lucide.Database, "local data", "storage", "cached", "records", "snapshot"),
        rule(Lucide.House, "essentials"),
        rule(Lucide.CalendarDays, "upcoming", "due"),
        rule(Lucide.PawPrint, "pet", "pets", "veterinary", "vet clinic", "animal care"),
        rule(Lucide.Plane, "flight", "flights", "airfare", "airport", "plane", "travel"),
        rule(Lucide.House, "rent", "mortgage", "housing", "home maintenance", "home repair", "landlord"),
        rule(Lucide.Zap, "electric", "utility", "utilities", "power bill", "water bill", "energy", "internet bill"),
        rule(Lucide.Carrot, "grocery", "groceries", "supermarket", "produce", "market", "household supplies"),
        rule(Lucide.Shirt, "clothing", "clothes", "apparel", "garments", "shirts"),
        rule(Lucide.ShoppingCart, "shopping", "retail", "department store"),
        rule(Lucide.Coffee, "cafe", "coffee"),
        rule(Lucide.Utensils, "dining", "restaurant", "takeout", "food and drink"),
        rule(
            Lucide.CarFront,
            "transport",
            "transit",
            "car payment",
            "auto repair",
            "fuel",
            "petrol",
            "gas station",
            "parking",
            "train fare",
        ),
        rule(Lucide.ShieldCheck, "insurance", "coverage", "policy premium", "security", "privacy"),
        rule(Lucide.HeartPulse, "medical", "healthcare", "doctor", "pharmacy", "dental", "hospital"),
        rule(Lucide.BriefcaseBusiness, "paycheck", "payroll", "salary", "income"),
        rule(
            Lucide.WalletCards,
            "balance",
            "currency",
            "money",
            "amount",
            "number format",
            "assigned",
            "available",
            "ready to assign",
        ),
        rule(Lucide.CalendarDays, "date", "calendar", "start of week", "planning period", "month", "due", "posted"),
        rule(Lucide.CloudSync, "sync", "synchronization", "cloud"),
        rule(Lucide.Server, "server", "connection", "api"),
        rule(Lucide.Smartphone, "device", "phone"),
        rule(Lucide.Palette, "theme", "appearance", "accent", "color", "background", "motion"),
        rule(Lucide.LayoutDashboard, "layout", "home screen"),
        rule(Lucide.Database, "storage", "database", "local data", "cache"),
        rule(Lucide.Bell, "notification", "reminder", "alert"),
        rule(Lucide.Tags, "category", "categories", "group", "budget"),
        rule(Lucide.Info, "about", "help", "information", "project", "library", "license"),
        rule(Lucide.NotepadText, "notes", "memo"),
        rule(Lucide.Receipt, "payee", "merchant", "transaction", "purchase", "activity", "history"),
    )
}

private val financeIcons = LabelMemo<ImageVector?>(512)

internal fun financeIcon(label: String): ImageVector? = financeIcons.getOrPut(label, ::matchFinanceIcon)

private fun matchFinanceIcon(label: String): ImageVector? {
    val words = labelWords(label)
    if (words.size == 1 && (words[0] == "account" || words[0] == "accounts")) return Lucide.WalletCards
    return financeIconRules.firstOrNull { rule -> rule.phrases.any { containsPhrase(words, it) } }?.icon
}

internal fun containsPhrase(
    words: List<String>,
    phraseWords: List<String>,
): Boolean {
    if (phraseWords.isEmpty()) return false
    for (start in 0..words.size - phraseWords.size) {
        var index = 0
        while (index < phraseWords.size && words[start + index] == phraseWords[index]) index++
        if (index == phraseWords.size) return true
    }
    return false
}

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
    val palette = tandemPalette
    val accent = if (enabled) palette.accent else palette.muted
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
    ) {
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
