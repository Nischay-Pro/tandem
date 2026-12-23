@file:Suppress("ktlint:standard:function-naming")

package app.tandemforactual.ui.core.ui

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.Icon
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import app.tandemforactual.ui.core.state.AppState
import app.tandemforactual.ui.core.state.categoryIconChoice
import app.tandemforactual.ui.core.state.categoryIconChoices
import app.tandemforactual.ui.core.state.categoryIconFor
import app.tandemforactual.ui.core.state.categoryIconVector
import app.tandemforactual.ui.core.state.setCategoryIconChoice
import app.tandemforactual.ui.design.icons.ConceptIcons
import app.tandemforactual.ui.design.icons.logoTileColor
import app.tandemforactual.ui.design.icons.rememberMerchantArtwork
import app.tandemforactual.ui.design.rows.RowLeading
import app.tandemforactual.ui.design.templates.financeIcon
import app.tandemforactual.ui.design.theme.TandemPalette
import app.tandemforactual.ui.design.theme.TandemShapes
import app.tandemforactual.ui.design.theme.tandemPalette
import app.tandemforactual.ui.generated.resources.Res
import app.tandemforactual.ui.generated.resources.allDrawableResources
import com.composables.icons.lucide.Folder
import com.composables.icons.lucide.Lucide
import com.composables.icons.lucide.Tags
import org.jetbrains.compose.resources.DrawableResource

/** Every symbol a category or category group can show, by the name it's saved under. */
internal val categoryIconLibrary: List<IconChoice> =
    categoryIconChoices.filter { it != "Automatic" }.mapNotNull { name ->
        categoryIconVector(name)?.let { IconChoice(name, name, it, labelRes = iconChoiceLabel(name)) }
    }

/** An account's own symbols first, then the category ones, so accounts can be marked for what they're for. */
internal val accountIconLibrary: List<IconChoice> =
    accountIconChoices.map { (key, icon) ->
        IconChoice(key, key.replace('-', ' ').replaceFirstChar { it.uppercase() }, icon, labelRes = iconChoiceLabel(key))
    } +
        categoryIconLibrary.filter { choice -> accountIconChoices.none { it.first == choice.key } }

internal fun thesvgIconChoiceKey(slug: String): String = "$THESVG_ICON_PREFIX$slug"

internal fun isTheSvgIconChoice(choice: String?): Boolean = choice?.startsWith(THESVG_ICON_PREFIX) == true

/** Looks up a bundled TheSVG mark for an icon choice saved by its stable slug. */
internal fun thesvgIconResourceForChoice(choice: String?): DrawableResource? {
    val slug = choice?.takeIf { it.startsWith(THESVG_ICON_PREFIX) }?.removePrefix(THESVG_ICON_PREFIX) ?: return null
    val resourceName = "merchant_${slug.lowercase().replace(ICON_SLUG_SEPARATOR, "_").trim('_')}"
    return Res.allDrawableResources[resourceName]
}

/** Shows a picked TheSVG mark where an icon-vector fallback is also available. */
@Composable
internal fun SelectedIcon(
    choice: String?,
    fallback: ImageVector,
    modifier: Modifier,
    tint: Color,
    base: Color,
) {
    val resource = thesvgIconResourceForChoice(choice)
    val artwork = rememberMerchantArtwork(resource)
    if (resource != null && artwork != null) {
        Box(
            modifier
                .clip(RoundedCornerShape(TandemShapes.small))
                .background(logoTileColor(artwork, base)),
            contentAlignment = Alignment.Center,
        ) {
            Image(artwork, contentDescription = null, modifier = Modifier.fillMaxSize(), contentScale = ContentScale.Fit)
        }
    } else {
        Icon(fallback, contentDescription = null, modifier = modifier, tint = tint)
    }
}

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
): RowLeading {
    val choice = categoryIconChoice(categoryId)
    val fallback = categoryIconFor(categoryId, categoryName)
    val icon = thesvgIconResourceForChoice(choice)
    return if (icon == null) {
        RowLeading.Icon(fallback, tint = tandemPalette.colorFor(categoryId))
    } else {
        RowLeading.Merchant(icon, fallback)
    }
}

internal fun groupIconKey(groupId: String): String = "group:$groupId"

/** The symbol picked for a category group, else one that fits its name, else a folder; never the tag that marks a category. */
internal fun AppState.groupIconFor(
    groupId: String,
    groupName: String,
): ImageVector =
    categoryIconChoice(groupIconKey(groupId))?.let(::categoryIconVector)
        ?: financeIcon(groupName)?.takeUnless { it == ConceptIcons.category }
        ?: ConceptIcons.categoryGroup

internal fun AppState.groupIconChoice(groupId: String): String? = categoryIconChoice(groupIconKey(groupId))

internal fun AppState.setGroupIconChoice(
    groupId: String,
    choice: String?,
) = setCategoryIconChoice(groupIconKey(groupId), choice ?: "Automatic")

private const val HASH_SEED = 7
private const val HASH_PRIME = 31
private const val THESVG_ICON_PREFIX = "thesvg:"
private val ICON_SLUG_SEPARATOR = Regex("[^a-z0-9]+")
