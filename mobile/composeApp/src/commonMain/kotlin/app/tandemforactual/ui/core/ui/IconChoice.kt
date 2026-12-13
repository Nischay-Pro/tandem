package app.tandemforactual.ui.core.ui

import androidx.compose.ui.graphics.vector.ImageVector
import org.jetbrains.compose.resources.DrawableResource
import org.jetbrains.compose.resources.StringResource

/** A symbol someone can pick, by the [key] it's saved under. */
internal data class IconChoice(
    val key: String,
    val label: String,
    val icon: ImageVector? = null,
    val image: DrawableResource? = null,
    val searchTerms: List<String> = emptyList(),
    val labelRes: StringResource? = null,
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
