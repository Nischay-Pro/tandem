package app.tandemforactual.ui.core.state

import androidx.compose.ui.graphics.vector.ImageVector
import app.tandemforactual.ui.design.templates.financeIcon
import com.composables.icons.lucide.Baby
import com.composables.icons.lucide.Banknote
import com.composables.icons.lucide.Bike
import com.composables.icons.lucide.BookOpen
import com.composables.icons.lucide.BriefcaseBusiness
import com.composables.icons.lucide.Building2
import com.composables.icons.lucide.BusFront
import com.composables.icons.lucide.CarFront
import com.composables.icons.lucide.Carrot
import com.composables.icons.lucide.Cat
import com.composables.icons.lucide.Coffee
import com.composables.icons.lucide.Dog
import com.composables.icons.lucide.Droplets
import com.composables.icons.lucide.Dumbbell
import com.composables.icons.lucide.Flower2
import com.composables.icons.lucide.Fuel
import com.composables.icons.lucide.Gamepad2
import com.composables.icons.lucide.Gift
import com.composables.icons.lucide.GraduationCap
import com.composables.icons.lucide.HeartHandshake
import com.composables.icons.lucide.HeartPulse
import com.composables.icons.lucide.House
import com.composables.icons.lucide.Landmark
import com.composables.icons.lucide.Leaf
import com.composables.icons.lucide.Lucide
import com.composables.icons.lucide.Music2
import com.composables.icons.lucide.NotepadText
import com.composables.icons.lucide.PawPrint
import com.composables.icons.lucide.PiggyBank
import com.composables.icons.lucide.Pill
import com.composables.icons.lucide.Plane
import com.composables.icons.lucide.PlugZap
import com.composables.icons.lucide.Receipt
import com.composables.icons.lucide.ShieldCheck
import com.composables.icons.lucide.Shirt
import com.composables.icons.lucide.ShoppingBag
import com.composables.icons.lucide.Smartphone
import com.composables.icons.lucide.Sofa
import com.composables.icons.lucide.Stethoscope
import com.composables.icons.lucide.TrainFront
import com.composables.icons.lucide.Tv
import com.composables.icons.lucide.Utensils
import com.composables.icons.lucide.WalletCards
import com.composables.icons.lucide.Wifi
import com.composables.icons.lucide.Wrench
import com.composables.icons.lucide.Zap

internal val categoryIconChoices =
    listOf(
        "Automatic",
        "Home",
        "Rent",
        "Furniture",
        "Maintenance",
        "Utilities",
        "Water",
        "Groceries",
        "Dining",
        "Coffee",
        "Shopping",
        "Clothing",
        "Travel",
        "Car",
        "Fuel",
        "Transit",
        "Train",
        "Bike",
        "Health",
        "Medicine",
        "Dental",
        "Pet",
        "Cat",
        "Dog",
        "Family",
        "Education",
        "Books",
        "Gifts",
        "Income",
        "Paycheck",
        "Savings",
        "Money",
        "Insurance",
        "Phone",
        "Internet",
        "Electricity",
        "Entertainment",
        "Music",
        "Games",
        "Fitness",
        "Garden",
        "Plants",
        "Charity",
        "Business",
        "Taxes",
        "Other",
    )

private val categoryIconVectors: Map<String, () -> ImageVector> =
    mapOf(
        "Home" to { Lucide.House },
        "Food" to { Lucide.Carrot },
        "Transport" to { Lucide.CarFront },
        "Rent" to { Lucide.Building2 },
        "Furniture" to { Lucide.Sofa },
        "Maintenance" to { Lucide.Wrench },
        "Utilities" to { Lucide.PlugZap },
        "Water" to { Lucide.Droplets },
        "Groceries" to { Lucide.Carrot },
        "Dining" to { Lucide.Utensils },
        "Coffee" to { Lucide.Coffee },
        "Shopping" to { Lucide.ShoppingBag },
        "Clothing" to { Lucide.Shirt },
        "Travel" to { Lucide.Plane },
        "Car" to { Lucide.CarFront },
        "Fuel" to { Lucide.Fuel },
        "Transit" to { Lucide.BusFront },
        "Train" to { Lucide.TrainFront },
        "Bike" to { Lucide.Bike },
        "Health" to { Lucide.HeartPulse },
        "Medicine" to { Lucide.Pill },
        "Dental" to { Lucide.Stethoscope },
        "Pet" to { Lucide.PawPrint },
        "Cat" to { Lucide.Cat },
        "Dog" to { Lucide.Dog },
        "Family" to { Lucide.Baby },
        "Education" to { Lucide.GraduationCap },
        "Books" to { Lucide.BookOpen },
        "Gifts" to { Lucide.Gift },
        "Income" to { Lucide.BriefcaseBusiness },
        "Paycheck" to { Lucide.Banknote },
        "Savings" to { Lucide.PiggyBank },
        "Money" to { Lucide.WalletCards },
        "Insurance" to { Lucide.ShieldCheck },
        "Phone" to { Lucide.Smartphone },
        "Internet" to { Lucide.Wifi },
        "Electricity" to { Lucide.Zap },
        "Entertainment" to { Lucide.Tv },
        "Music" to { Lucide.Music2 },
        "Games" to { Lucide.Gamepad2 },
        "Fitness" to { Lucide.Dumbbell },
        "Garden" to { Lucide.Flower2 },
        "Plants" to { Lucide.Leaf },
        "Charity" to { Lucide.HeartHandshake },
        "Business" to { Lucide.Landmark },
        "Taxes" to { Lucide.Receipt },
        "Other" to { Lucide.NotepadText },
    )

internal fun categoryIconVector(choice: String): ImageVector? = categoryIconVectors[choice]?.invoke()

internal fun AppState.categoryIconChoice(categoryId: String): String? {
    val key = categoryPinKey(categoryId)
    return categoryIconOverrides
        .split('\u001f')
        .firstNotNullOfOrNull { entry ->
            val delimiter = entry.indexOf('\u001e')
            if (delimiter < 0 || entry.substring(0, delimiter) != key) null else entry.substring(delimiter + 1)
        }
}

internal fun AppState.setCategoryIconChoice(
    categoryId: String,
    choice: String,
    budgetId: String = selectedBudgetId,
) {
    val key = categoryPinKey(categoryId, budgetId)
    val choices =
        categoryIconOverrides
            .split('\u001f')
            .mapNotNull { entry ->
                val delimiter = entry.indexOf('\u001e')
                if (delimiter < 0) null else entry.substring(0, delimiter) to entry.substring(delimiter + 1)
            }.toMap()
            .toMutableMap()
    if (choice == "Automatic") choices.remove(key) else choices[key] = choice
    categoryIconOverrides = choices.entries.joinToString("\u001f") { (id, icon) -> "$id\u001e$icon" }
}

internal fun AppState.categoryIconFor(
    categoryId: String,
    categoryName: String,
): ImageVector = categoryIconChoice(categoryId)?.let(::categoryIconVector) ?: automaticCategoryIcon(categoryId, categoryName)

/** The icon a category shows when none is picked: its own within its group, else the one its name suggests. */
internal fun AppState.automaticCategoryIcon(
    categoryId: String,
    categoryName: String,
): ImageVector =
    automaticCategoryIcons[categoryId]
        ?: categoryNameIconChoices(categoryName).firstNotNullOfOrNull(::categoryIconVector)
        ?: financeIcon(categoryName)
        ?: Lucide.Receipt

/** A transaction's category icon, honouring the icon chosen for its category. */
internal fun AppState.categoryIconFor(item: TransactionItem): ImageVector =
    item.categoryId?.let { categoryIconFor(it, item.category) } ?: item.categoryIcon ?: Lucide.Receipt
