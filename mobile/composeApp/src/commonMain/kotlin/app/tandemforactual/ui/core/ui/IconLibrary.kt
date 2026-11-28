package app.tandemforactual.ui.core.ui

import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import app.tandemforactual.ui.core.state.AppState
import app.tandemforactual.ui.core.state.categoryIconChoice
import app.tandemforactual.ui.core.state.categoryIconChoices
import app.tandemforactual.ui.core.state.categoryIconFor
import app.tandemforactual.ui.core.state.categoryIconVector
import app.tandemforactual.ui.core.state.setCategoryIconChoice
import app.tandemforactual.ui.design.rows.RowLeading
import app.tandemforactual.ui.design.templates.financeIcon
import app.tandemforactual.ui.design.theme.TandemPalette
import app.tandemforactual.ui.design.theme.tandemPalette
import com.composables.icons.lucide.Folder
import com.composables.icons.lucide.Lucide

/** Every symbol a category or category group can show, by the name it's saved under. */
internal val categoryIconLibrary: List<IconChoice> =
    categoryIconChoices.filter { it != "Automatic" }.mapNotNull { name -> categoryIconVector(name)?.let { IconChoice(name, name, it) } }

/** An account's own symbols first, then the category ones, so accounts can be marked for what they're for. */
internal val accountIconLibrary: List<IconChoice> =
    accountIconChoices.map { (key, icon) -> IconChoice(key, key.replace('-', ' ').replaceFirstChar { it.uppercase() }, icon) } +
        categoryIconLibrary.filter { choice -> accountIconChoices.none { it.first == choice.key } }

/** A colour from the theme's category set that stays the same for [key], so a category keeps its colour everywhere. */
internal fun TandemPalette.colorFor(key: String): Color {
    val hash = key.fold(HASH_SEED) { sum, char -> sum * HASH_PRIME + char.code } and Int.MAX_VALUE
    return categories[hash % categories.size]
}

/** A category's symbol, tinted in its own colour, for its rows. */
@Composable
internal fun AppState.categoryLeading(
    categoryId: String,
    categoryName: String,
): RowLeading = RowLeading.Icon(categoryIconFor(categoryId, categoryName), tint = tandemPalette.colorFor(categoryId))

internal fun groupIconKey(groupId: String): String = "group:$groupId"

/** The symbol picked for a category group, else one that fits its name. */
internal fun AppState.groupIconFor(
    groupId: String,
    groupName: String,
): ImageVector = categoryIconChoice(groupIconKey(groupId))?.let(::categoryIconVector) ?: financeIcon(groupName) ?: Lucide.Folder

internal fun AppState.groupIconChoice(groupId: String): String? = categoryIconChoice(groupIconKey(groupId))

internal fun AppState.setGroupIconChoice(
    groupId: String,
    choice: String?,
) = setCategoryIconChoice(groupIconKey(groupId), choice ?: "Automatic")

private const val HASH_SEED = 7
private const val HASH_PRIME = 31
