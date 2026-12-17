package app.tandemforactual.ui.core.state

import androidx.compose.ui.graphics.vector.ImageVector
import app.tandemforactual.data.database.BudgetRecordEntity
import app.tandemforactual.ui.core.DELETED_FIELD
import app.tandemforactual.ui.design.icons.labelWords
import app.tandemforactual.ui.design.templates.containsPhrase
import com.composables.icons.lucide.Bookmark
import com.composables.icons.lucide.Box
import com.composables.icons.lucide.Clover
import com.composables.icons.lucide.Compass
import com.composables.icons.lucide.Diamond
import com.composables.icons.lucide.Feather
import com.composables.icons.lucide.Gem
import com.composables.icons.lucide.Hexagon
import com.composables.icons.lucide.Layers
import com.composables.icons.lucide.Lucide
import com.composables.icons.lucide.Package
import com.composables.icons.lucide.Puzzle
import com.composables.icons.lucide.Receipt
import com.composables.icons.lucide.Shapes
import com.composables.icons.lucide.Sparkles
import com.composables.icons.lucide.Star

private class CategoryIconRule(
    val choice: String,
    val phrases: List<List<String>>,
)

private fun iconRule(
    choice: String,
    vararg phrases: String,
) = CategoryIconRule(choice, phrases.map(::labelWords))

/** Most specific first, so "Car insurance" reads as insurance and "Car maintenance" as maintenance. */
private val categoryIconRules by lazy {
    listOf(
        iconRule("Insurance", "insurance", "coverage", "premium", "premiums"),
        iconRule("Taxes", "tax", "taxes"),
        iconRule("Maintenance", "maintenance", "repair", "repairs", "servicing", "upkeep", "mechanic"),
        iconRule("Water", "water", "sewer"),
        iconRule("Electricity", "electric", "electricity", "power", "energy"),
        iconRule("Internet", "internet", "wifi", "broadband", "cable"),
        iconRule("Phone", "phone", "phones", "mobile", "cell", "cellphone"),
        iconRule("Utilities", "utility", "utilities", "bills", "gas bill", "trash"),
        iconRule("Fuel", "fuel", "gas", "petrol", "gasoline", "diesel", "charging"),
        iconRule("Train", "train", "trains", "rail", "subway", "metro", "tram"),
        iconRule("Transit", "transit", "bus", "public transport", "commute", "transport", "transportation", "taxi", "rideshare"),
        iconRule("Bike", "bike", "bikes", "bicycle", "cycling", "scooter"),
        iconRule("Car", "car", "cars", "auto", "vehicle", "vehicles", "car payment", "car loan", "parking", "tolls"),
        iconRule("Travel", "travel", "vacation", "vacations", "holiday", "trip", "trips", "flight", "flights", "airfare", "hotel"),
        iconRule("Rent", "rent", "mortgage", "housing", "landlord", "hoa"),
        iconRule("Home", "home", "house", "household"),
        iconRule("Furniture", "furniture", "furnishings", "decor", "appliances", "household"),
        iconRule("Groceries", "grocery", "groceries", "supermarket", "food", "produce"),
        iconRule("Coffee", "coffee", "cafe", "cafes"),
        iconRule("Dining", "dining", "restaurant", "restaurants", "takeout", "eating out", "lunch", "dinner", "meals"),
        iconRule("Clothing", "clothing", "clothes", "apparel", "shoes"),
        iconRule("Shopping", "shopping", "retail", "stuff"),
        iconRule("Dental", "dental", "dentist", "orthodontist"),
        iconRule("Medicine", "medicine", "medication", "medications", "pharmacy", "prescription", "prescriptions"),
        iconRule("Health", "health", "healthcare", "medical", "doctor", "hospital", "wellness", "therapy"),
        iconRule("Fitness", "fitness", "gym", "sport", "sports", "yoga"),
        iconRule("Cat", "cat", "cats"),
        iconRule("Dog", "dog", "dogs"),
        iconRule("Pet", "pet", "pets", "vet", "veterinary", "cat", "dog"),
        iconRule("Family", "kids", "kid", "children", "child", "childcare", "daycare", "baby", "family"),
        iconRule("Education", "education", "school", "tuition", "college", "university", "course", "courses", "student"),
        iconRule("Books", "book", "books", "reading"),
        iconRule("Gifts", "gift", "gifts", "birthday", "birthdays", "christmas", "presents"),
        iconRule("Charity", "charity", "charities", "donation", "donations", "giving", "tithe", "tithing"),
        iconRule("Paycheck", "paycheck", "payroll", "salary", "wages", "pay"),
        iconRule("Income", "income", "bonus", "bonuses", "interest", "dividends"),
        iconRule("Savings", "savings", "saving", "emergency fund", "investment", "investments", "retirement"),
        iconRule("Money", "cash", "allowance", "spending money", "fun money", "money", "debt", "loan", "loans"),
        iconRule("Entertainment", "entertainment", "streaming", "subscription", "subscriptions", "movies", "cinema", "tv", "fun"),
        iconRule("Music", "music", "concert", "concerts"),
        iconRule("Games", "game", "games", "gaming"),
        iconRule("Garden", "garden", "gardening", "lawn", "yard"),
        iconRule("Plants", "plant", "plants", "flowers"),
        iconRule("Business", "business", "work", "office"),
        iconRule("Other", "misc", "miscellaneous", "other", "general"),
    )
}

/** Shapes with no meaning of their own, for categories whose names don't suggest an icon, in the order they're handed out. */
private val genericCategoryIcons by lazy {
    listOf(
        Lucide.Receipt,
        Lucide.Shapes,
        Lucide.Box,
        Lucide.Bookmark,
        Lucide.Star,
        Lucide.Layers,
        Lucide.Puzzle,
        Lucide.Hexagon,
        Lucide.Diamond,
        Lucide.Gem,
        Lucide.Clover,
        Lucide.Feather,
        Lucide.Compass,
        Lucide.Sparkles,
        Lucide.Package,
    )
}

/** The icon choices that fit a category's name, best first. */
internal fun categoryNameIconChoices(name: String): List<String> {
    val words = labelWords(name)
    return categoryIconRules.filter { rule -> rule.phrases.any { containsPhrase(words, it) } }.map { it.choice }.distinct()
}

/**
 * Automatic icons for one group's categories, given as id-name pairs in the group's order: each gets the best icon its
 * name suggests that no other category in the group holds, else a plain shape none of them uses. [chosen] are the icons
 * picked by hand, which keep theirs and are not handed out again.
 */
internal fun distinctCategoryIcons(
    categories: List<Pair<String, String>>,
    chosen: Map<String, ImageVector>,
): Map<String, ImageVector> {
    val used = chosen.values.toMutableSet()
    val open = categories.filter { it.first !in chosen }
    val candidates = open.associate { (id, name) -> id to categoryNameIconChoices(name).mapNotNull(::categoryIconVector).distinct() }
    val icons = mutableMapOf<String, ImageVector>()
    val depth = candidates.values.maxOfOrNull { it.size } ?: 0
    for (rank in 0 until depth) {
        open.forEach { (id, _) ->
            val icon = candidates.getValue(id).getOrNull(rank)
            if (id !in icons && icon != null && used.add(icon)) icons[id] = icon
        }
    }
    open.filter { it.first !in icons }.forEach { (id, _) ->
        icons[id] = genericCategoryIcons.firstOrNull(used::add) ?: Lucide.Receipt
    }
    return icons
}

/** [distinctCategoryIcons] for every group of the saved categories; [choiceFor] gives a category's hand-picked icon. */
internal fun automaticCategoryIcons(
    categoryRecords: List<BudgetRecordEntity>,
    choiceFor: (String) -> String?,
): Map<String, ImageVector> =
    categoryRecords
        .filter { !it.localDeleted && !it.remoteDeleted }
        .mapNotNull { record ->
            val body = record.recordBody()?.takeIf { it.booleanValue(DELETED_FIELD) != true } ?: return@mapNotNull null
            record.recordName()?.let { name -> Triple(body.categoryGroupId().orEmpty(), record, name) }
        }.groupBy { it.first }
        .values
        .flatMap { members -> groupIcons(members.map { it.second to it.third }, choiceFor).entries }
        .associate { it.key to it.value }

private fun groupIcons(
    members: List<Pair<BudgetRecordEntity, String>>,
    choiceFor: (String) -> String?,
): Map<String, ImageVector> {
    val ordered = members.sortedWith(compareBy({ it.first.sortOrder }, { it.second.lowercase() }))
    val chosen = ordered.mapNotNull { (record, _) -> choiceFor(record.recordId)?.let(::categoryIconVector)?.let { record.recordId to it } }
    return distinctCategoryIcons(ordered.map { (record, name) -> record.recordId to name }, chosen.toMap())
}
