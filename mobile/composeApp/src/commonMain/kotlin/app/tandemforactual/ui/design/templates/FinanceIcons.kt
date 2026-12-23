package app.tandemforactual.ui.design.templates

import androidx.compose.ui.graphics.vector.ImageVector
import app.tandemforactual.ui.design.icons.ConceptIcons
import app.tandemforactual.ui.design.icons.LabelMemo
import app.tandemforactual.ui.design.icons.labelWords
import com.composables.icons.lucide.Bell
import com.composables.icons.lucide.BriefcaseBusiness
import com.composables.icons.lucide.CalendarDays
import com.composables.icons.lucide.CarFront
import com.composables.icons.lucide.Carrot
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
        rule(ConceptIcons.payee, "payee", "payees", "merchant"),
        rule(ConceptIcons.transaction, "transaction", "transactions", "purchase", "receipt"),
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
        rule(ConceptIcons.category, "category", "categories", "group", "budget"),
        rule(Lucide.Info, "about", "help", "information", "project", "library", "license"),
        rule(Lucide.NotepadText, "notes", "memo"),
        rule(ConceptIcons.transaction, "activity", "history"),
    )
}

private val financeIcons = LabelMemo<ImageVector?>(512)

internal fun financeIcon(label: String): ImageVector? = financeIcons.getOrPut(label, ::matchFinanceIcon)

private fun matchFinanceIcon(label: String): ImageVector? {
    val words = labelWords(label)
    if (words.size == 1 && (words[0] == "account" || words[0] == "accounts")) return ConceptIcons.account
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
