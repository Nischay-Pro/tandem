@file:Suppress("ktlint:standard:function-naming")

package app.tandemforactual.ui.core.ui

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.Icon
import androidx.compose.material.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import app.tandemforactual.ui.core.state.loadMerchantIconCatalog
import app.tandemforactual.ui.design.buttons.SelectableTile
import app.tandemforactual.ui.design.buttons.TandemModalHeader
import app.tandemforactual.ui.design.feedback.EmptyState
import app.tandemforactual.ui.design.icons.logoTileColor
import app.tandemforactual.ui.design.icons.rememberMerchantArtwork
import app.tandemforactual.ui.design.sheets.SheetCard
import app.tandemforactual.ui.design.sheets.TandemChoiceDialog
import app.tandemforactual.ui.design.theme.TandemShapes
import app.tandemforactual.ui.design.theme.TandemSpacing
import app.tandemforactual.ui.design.theme.TandemTypography
import app.tandemforactual.ui.design.theme.tandemPalette
import com.composables.icons.lucide.Lucide
import com.composables.icons.lucide.Store
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.withContext
import org.jetbrains.compose.resources.DrawableResource

/** A symbol someone can pick, by the [key] it's saved under. */
internal data class IconChoice(
    val key: String,
    val label: String,
    val icon: ImageVector? = null,
    val image: DrawableResource? = null,
    val searchTerms: List<String> = emptyList(),
)

/** The choices whose label or key holds [query], ignoring case; all of them while it's blank. */
internal fun filterIconChoices(
    choices: List<IconChoice>,
    query: String,
): List<IconChoice> {
    val needle = query.trim()
    if (needle.isEmpty()) return choices
    return choices.filter { choice ->
        choice.label.contains(needle, ignoreCase = true) ||
            choice.key.contains(needle, ignoreCase = true) ||
            choice.searchTerms.any { it.contains(needle, ignoreCase = true) }
    }
}

/**
 * A searchable grid of symbols for accounts, categories and groups. Automatic comes first and picks null; [tint] colours the
 * symbols like the row they're for.
 */
@Composable
internal fun IconPickerSheet(
    visible: Boolean,
    title: String,
    choices: List<IconChoice>,
    selectedKey: String?,
    automaticIcon: ImageVector,
    tint: Color?,
    onPick: (String?) -> Unit,
    onDismiss: () -> Unit,
    extra: (@Composable ColumnScope.() -> Unit)? = null,
) {
    var query by rememberSaveable(title) { mutableStateOf("") }
    var thesvgChoices by remember(title) { mutableStateOf<List<IconChoice>?>(null) }
    val normalizedQuery = query.trim()
    LaunchedEffect(visible, title) {
        if (!visible || thesvgChoices != null) return@LaunchedEffect
        snapshotFlow { query.isNotBlank() || isTheSvgIconChoice(selectedKey) }.first { it }
        thesvgChoices =
            withContext(Dispatchers.Default) {
                runCatching {
                    loadMerchantIconCatalog().notices.map { notice ->
                        IconChoice(
                            key = thesvgIconChoiceKey(notice.slug),
                            label = notice.title,
                            image = notice.resource,
                            searchTerms = listOf(notice.slug) + notice.aliases + notice.categories,
                        )
                    }
                }.getOrDefault(emptyList())
            }
    }
    val close = {
        query = ""
        onDismiss()
    }
    TandemChoiceDialog(visible = visible, onDismissRequest = close) {
        SheetCard(
            scrollBody = false,
            maxWidth = 520.dp,
            spacing = TandemSpacing.small,
            header = { TandemModalHeader(title = title, titleSize = TandemTypography.cardTitle, onClose = close) },
        ) {
            extra?.invoke(this)
            ActivitySearchInput(query, onValueChange = { query = it }, placeholder = "Search icons")
            if (normalizedQuery.isNotEmpty() && thesvgChoices == null) {
                Text("Searching TheSVG icons…", color = tandemPalette.muted, fontSize = TandemTypography.label)
            }
            val shown =
                remember(choices, normalizedQuery, selectedKey, thesvgChoices) {
                    val automatic = IconChoice("", "Automatic", automaticIcon)
                    val merchantChoices =
                        if (normalizedQuery.isEmpty()) {
                            listOfNotNull(thesvgChoices?.firstOrNull { it.key == selectedKey })
                        } else {
                            thesvgChoices.orEmpty()
                        }
                    filterIconChoices(listOf(automatic) + choices + merchantChoices, normalizedQuery)
                }
            if (shown.isEmpty() && (thesvgChoices != null || normalizedQuery.isEmpty())) {
                EmptyState("No icons match", "Try another word.", Modifier.padding(TandemSpacing.large))
            }
            LazyVerticalGrid(
                GridCells.Adaptive(ICON_TILE_MIN),
                Modifier.weight(1f, fill = false).heightIn(max = 440.dp),
                horizontalArrangement = Arrangement.spacedBy(TandemSpacing.small),
                verticalArrangement = Arrangement.spacedBy(TandemSpacing.small),
            ) {
                items(shown, key = { it.key.ifEmpty { "automatic" } }) { choice ->
                    IconTile(choice, selected = choice.key == selectedKey.orEmpty(), tint) {
                        onPick(choice.key.ifEmpty { null })
                        close()
                    }
                }
            }
        }
    }
}

@Composable
private fun IconTile(
    choice: IconChoice,
    selected: Boolean,
    tint: Color?,
    onSelect: () -> Unit,
) {
    val palette = tandemPalette
    val color = tint ?: palette.accent
    val artwork = rememberMerchantArtwork(choice.image)
    SelectableTile(
        selected = selected,
        contentDescription = choice.label,
        onSelect = onSelect,
        modifier = Modifier.heightIn(min = 72.dp),
        shape = RoundedCornerShape(TandemShapes.control),
        selectedBackground = color.copy(alpha = 0.18f),
        unselectedBackground = palette.surface,
        selectedBorder = color,
        unselectedBorder = palette.border,
    ) {
        Column(
            Modifier.padding(vertical = TandemSpacing.small),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(TandemSpacing.xxSmall),
        ) {
            if (choice.image != null) {
                Box(
                    Modifier
                        .size(34.dp)
                        .clip(RoundedCornerShape(TandemShapes.small))
                        .background(logoTileColor(artwork, palette.surface)),
                    contentAlignment = Alignment.Center,
                ) {
                    if (artwork != null) {
                        Image(artwork, contentDescription = null, modifier = Modifier.size(30.dp), contentScale = ContentScale.Fit)
                    } else {
                        Icon(choice.icon ?: Lucide.Store, contentDescription = null, modifier = Modifier.size(24.dp), tint = color)
                    }
                }
            } else {
                Icon(choice.icon ?: Lucide.Store, contentDescription = null, modifier = Modifier.size(24.dp), tint = color)
            }
            Text(
                choice.label,
                color = palette.text,
                fontSize = TandemTypography.micro,
                textAlign = TextAlign.Center,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}

private val ICON_TILE_MIN = 76.dp
