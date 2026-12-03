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
import app.tandemforactual.ui.design.feedback.AnimatedStatusText
import app.tandemforactual.ui.design.feedback.HapticEvent
import app.tandemforactual.ui.design.feedback.InlineMessage
import app.tandemforactual.ui.design.feedback.InlineMessageKind
import app.tandemforactual.ui.design.feedback.LabelText
import app.tandemforactual.ui.design.feedback.rememberTandemHaptics
import app.tandemforactual.ui.design.icons.labelWords
import app.tandemforactual.ui.design.money.amountAnnotatedString
import app.tandemforactual.ui.design.rows.ListRow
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

internal fun financeIcon(label: String): ImageVector? {
    val words = labelWords(label)

    if (words == listOf("account") || words == listOf("accounts")) return Lucide.WalletCards

    fun matches(vararg phrases: String): Boolean = phrases.any { containsPhrase(words, it) }

    return when {
        matches("biometric", "fingerprint") -> Lucide.FingerprintPattern

        matches("read-only", "read only", "view only") -> Lucide.Eye

        matches("password") -> Lucide.LockKeyhole

        matches("credential", "security key") -> Lucide.KeyRound

        matches("conflict", "attention needed", "needs attention", "review", "reason", "rejected") -> Lucide.CircleAlert

        matches("queued", "pending", "outbox", "changes", "local edits") -> Lucide.CloudSync

        matches("transaction", "transactions", "purchase", "receipt", "payee", "merchant") -> Lucide.Receipt

        matches("local data", "storage", "cached", "records", "snapshot") -> Lucide.Database

        matches("essentials") -> Lucide.House

        matches("upcoming", "due") -> Lucide.CalendarDays

        matches("pet", "pets", "veterinary", "vet clinic", "animal care") -> Lucide.PawPrint

        matches("flight", "flights", "airfare", "airport", "plane", "travel") -> Lucide.Plane

        matches("rent", "mortgage", "housing", "home maintenance", "home repair", "landlord") -> Lucide.House

        matches("electric", "utility", "utilities", "power bill", "water bill", "energy", "internet bill") -> Lucide.Zap

        matches("grocery", "groceries", "supermarket", "produce", "market", "household supplies") -> Lucide.Carrot

        matches("clothing", "clothes", "apparel", "garments", "shirts") -> Lucide.Shirt

        matches("shopping", "retail", "department store") -> Lucide.ShoppingCart

        matches("cafe", "coffee") -> Lucide.Coffee

        matches("dining", "restaurant", "takeout", "food and drink") -> Lucide.Utensils

        matches(
            "transport",
            "transit",
            "car payment",
            "auto repair",
            "fuel",
            "petrol",
            "gas station",
            "parking",
            "train fare",
        ) -> Lucide.CarFront

        matches("insurance", "coverage", "policy premium", "security", "privacy") -> Lucide.ShieldCheck

        matches("medical", "healthcare", "doctor", "pharmacy", "dental", "hospital") -> Lucide.HeartPulse

        matches("paycheck", "payroll", "salary", "income") -> Lucide.BriefcaseBusiness

        matches(
            "balance",
            "currency",
            "money",
            "amount",
            "number format",
            "assigned",
            "available",
            "ready to assign",
        ) -> Lucide.WalletCards

        matches("date", "calendar", "start of week", "planning period", "month", "due", "posted") -> Lucide.CalendarDays

        matches("sync", "synchronization", "cloud") -> Lucide.CloudSync

        matches("server", "connection", "api") -> Lucide.Server

        matches("device", "phone") -> Lucide.Smartphone

        matches("theme", "appearance", "accent", "color", "background", "motion") -> Lucide.Palette

        matches("layout", "home screen") -> Lucide.LayoutDashboard

        matches("storage", "database", "local data", "cache") -> Lucide.Database

        matches("notification", "reminder", "alert") -> Lucide.Bell

        matches("category", "categories", "group", "budget") -> Lucide.Tags

        matches("about", "help", "information", "project", "library", "license") -> Lucide.Info

        matches("notes", "memo") -> Lucide.NotepadText

        matches("payee", "merchant", "transaction", "purchase", "activity", "history") -> Lucide.Receipt

        else -> null
    }
}

internal fun containsPhrase(
    words: List<String>,
    phrase: String,
): Boolean {
    val phraseWords = labelWords(phrase)
    return phraseWords.isNotEmpty() && words.windowed(phraseWords.size).any { it == phraseWords }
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
                    tint = palette.accentContent,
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
    onClick: () -> Unit,
) {
    ListRow(title, subtitle, value, onClick = onClick)
}

@Composable
internal fun PreviewNote(text: String) {
    val palette = tandemPalette
    Row(
        modifier =
            Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(TandemShapes.medium))
                .background(palette.raised)
                .padding(TandemSpacing.medium),
        horizontalArrangement = Arrangement.spacedBy(TandemSpacing.small),
        verticalAlignment = Alignment.Top,
    ) {
        Text("i", color = palette.accent, fontWeight = FontWeight.Bold, fontSize = TandemTypography.body)
        AnimatedStatusText(
            text,
            palette.muted,
            fontSize = TandemTypography.label,
            lineHeight = TandemTypography.compactLineHeight,
            animateSizeChanges = true,
        )
    }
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
            Text(
                amountAnnotatedString(amount),
                color = palette.text,
                fontSize = TandemTypography.amount,
                lineHeight = TandemTypography.amountLineHeight,
                fontWeight = FontWeight.Bold,
            )
            supporting?.let {
                Text(amountAnnotatedString(it), color = palette.muted, fontSize = TandemTypography.label)
            }
        }
    }
}

@Composable
internal fun AnimatedPreviewNote(text: String?) {
    var retainedText by remember { mutableStateOf(text) }
    LaunchedEffect(text) {
        if (text != null) retainedText = text
    }
    AnimatedReveal(visible = text != null) {
        PreviewNote(text ?: retainedText.orEmpty())
    }
}
