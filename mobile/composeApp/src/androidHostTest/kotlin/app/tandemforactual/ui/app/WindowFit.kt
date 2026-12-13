package app.tandemforactual.ui.app

import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsNode
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.SemanticsPropertyKey
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.SemanticsNodeInteractionsProvider
import androidx.compose.ui.test.isRoot
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.text.style.TextOverflow
import app.tandemforactual.ui.core.format.IsoCalendar.DAYS_PER_WEEK
import app.tandemforactual.ui.design.buttons.MIN_TOUCH_TARGET
import app.tandemforactual.ui.design.rows.ShortenedOnPurpose
import kotlin.math.abs

private const val EDGE_DP = 0.5f

private const val WEEK_LENGTH = DAYS_PER_WEEK

/** Text narrower than this share of the window that breaks a word apart was squeezed; wider, the word is just longer than a line. */
private const val SQUEEZED_SHARE = 0.65f

private val anyNode = SemanticsMatcher("any node") { true }

private val tappableRoles = setOf(Role.Button, Role.Tab, Role.Checkbox, Role.Switch, Role.RadioButton, Role.DropdownList)

/**
 * Everything on screen that doesn't fit a narrow window: windows and dialogs wider than the app's window, controls and
 * text pushed past its edge or cut off by their container, text that doesn't fit its line, and tappable controls
 * smaller than a touch target. Content inside a horizontally scrolling row may run past the edge, and calendar days
 * may be narrower than a touch target. No text is clipped or ends in an ellipsis except a folded note or a middle-cut
 * address, and screen readers hear every word shown. With [strictText], text also may not be squeezed until its words
 * break apart or spill out of the card, row or button around it.
 */
internal fun SemanticsNodeInteractionsProvider.windowFitProblems(
    where: String,
    strictText: Boolean = false,
): List<String> {
    val problems = mutableListOf<String>()
    val roots = onAllNodes(isRoot(), useUnmergedTree = true).fetchSemanticsNodes()
    val windowWidth = roots.maxOfOrNull { it.size.width.toFloat() / it.density() } ?: return problems
    roots.forEach { root ->
        val width = root.size.width / root.density()
        if (width > windowWidth + EDGE_DP) problems += "$where: a dialog ${width.inDp()} wide is wider than the window"
    }
    onAllNodes(anyNode, useUnmergedTree = true).fetchSemanticsNodes().forEach { node ->
        if (node.isRoot || node.size.width == 0 || node.hidden()) return@forEach
        problems += node.edgeProblems(where)
        problems += node.textProblems(where, strictText)
        problems += node.spokenProblems(where)
        if (strictText) problems += node.containerProblems(where)
    }
    val tappable = onAllNodes(anyNode).fetchSemanticsNodes().filter { it.size.width > 0 && !it.hidden() && it.isTappable() }
    val days =
        tappable
            .groupBy { it.rowKey() }
            .values
            .filter { it.size >= WEEK_LENGTH }
            .flatten()
    tappable.forEach { node ->
        if (days.any { it.sameCellAs(node) }) return@forEach
        val density = node.density()
        val width = node.size.width / density
        val height = node.size.height / density
        if (minOf(width, height) < MIN_TOUCH_TARGET.value - EDGE_DP) {
            problems += "$where: '${node.label()}' is ${width.inDp()} x ${height.inDp()}, smaller than a touch target"
        }
    }
    return problems.distinct()
}

private fun SemanticsNode.edgeProblems(where: String): List<String> {
    if (!isContent() || insideHorizontalScroll()) return emptyList()
    val density = density()
    val rootWidth = rootNode().size.width / density
    val left = positionInRoot.x / density
    val right = left + size.width / density
    val shown = boundsInRoot
    return when {
        left < -EDGE_DP || right > rootWidth + EDGE_DP -> {
            listOf("$where: '${label()}' spans ${left.inDp()} to ${right.inDp()}, past the ${rootWidth.inDp()} window")
        }

        shown.height > 0f && shown.width / density < size.width / density - EDGE_DP -> {
            listOf("$where: '${label()}' is cut off, showing ${(shown.width / density).inDp()} of ${(size.width / density).inDp()}")
        }

        else -> {
            emptyList()
        }
    }
}

private fun SemanticsNode.containerProblems(where: String): List<String> {
    if (!isContent()) return emptyList()
    val bounds = unclippedBounds()
    val escaped =
        ancestorsInside(SemanticsProperties.HorizontalScrollAxisRange).firstOrNull { outer ->
            val box = outer.unclippedBounds()
            box.width > 0f && (bounds.left < box.left - EDGE_DP || bounds.right > box.right + EDGE_DP)
        } ?: ancestorsInside(SemanticsProperties.VerticalScrollAxisRange).firstOrNull { outer ->
            val box = outer.unclippedBounds()
            box.height > 0f && (bounds.top < box.top - EDGE_DP || bounds.bottom > box.bottom + EDGE_DP)
        }
    return listOfNotNull(escaped?.let { "$where: '${label()}' spills out of '${it.label()}'" })
}

/** Ancestors up to, but not including, the first one that scrolls along the axis [scroll] describes. */
private fun SemanticsNode.ancestorsInside(scroll: SemanticsPropertyKey<*>): Sequence<SemanticsNode> =
    generateSequence(parent) { it.parent }.takeWhile { !it.isRoot && scroll !in it.config }

private fun SemanticsNode.unclippedBounds(): Rect {
    val density = density()
    val left = positionInRoot.x / density
    val top = positionInRoot.y / density
    return Rect(left, top, left + size.width / density, top + size.height / density)
}

private fun SemanticsNode.textProblems(
    where: String,
    strictText: Boolean,
): List<String> {
    val getLayout = config.getOrNull(SemanticsActions.GetTextLayoutResult)?.action ?: return emptyList()
    if (SemanticsProperties.EditableText in config || insideHorizontalScroll()) return emptyList()
    val layouts = mutableListOf<TextLayoutResult>()
    getLayout(layouts)
    val fits = linesFit(layouts)
    val cut = layouts.any { it.multiParagraph.didExceedMaxLines && it.layoutInput.overflow == TextOverflow.Clip }
    val ellipsized = ShortenedOnPurpose !in config && layouts.any { it.ellipsized() }
    val tall = layouts.any { it.multiParagraph.height > size.height + EDGE_DP * density() }
    val squeezed = strictText && squeezedApart(layouts)
    return when {
        !fits -> listOf("$where: text '${label()}' doesn't fit its line and is clipped")
        cut -> listOf("$where: text '${label()}' runs out of lines and is cut off without an ellipsis")
        ellipsized -> listOf("$where: text '${label()}' is cut short with an ellipsis")
        tall -> listOf("$where: text '${label()}' is taller than its box and is clipped")
        squeezed -> listOf("$where: text '${label()}' is squeezed so narrow that its words break apart")
        else -> emptyList()
    }
}

private fun SemanticsNode.linesFit(layouts: List<TextLayoutResult>): Boolean {
    val widest = layouts.maxOfOrNull { layout -> (0 until layout.lineCount).maxOf { layout.getLineRight(it) - layout.getLineLeft(it) } }
    return widest == null || widest <= size.width + EDGE_DP * density()
}

private fun SemanticsNode.squeezedApart(layouts: List<TextLayoutResult>): Boolean =
    ShortenedOnPurpose !in config &&
        size.width < rootNode().size.width * SQUEEZED_SHARE &&
        layouts.any { it.breaksMidWord() }

/**
 * Every word a text node shows is in what a screen reader says for the row it belongs to: the row's own description,
 * else its text and what each part inside it says. A number may be spoken in another form, so it only needs some number.
 */
private fun SemanticsNode.spokenProblems(where: String): List<String> {
    val getLayout = config.getOrNull(SemanticsActions.GetTextLayoutResult)?.action ?: return emptyList()
    if (SemanticsProperties.EditableText in config) return emptyList()
    val layouts = mutableListOf<TextLayoutResult>()
    getLayout(layouts)
    val speaker = generateSequence(this) { it.parent }.firstOrNull { it.config.isMergingSemanticsOfDescendants } ?: this
    val spoken = spokenForm(speaker.heard())
    val missing =
        layouts
            .flatMap {
                it.layoutInput.text.text
                    .split(nonWord)
            }.map(::spokenForm)
            .filter { word ->
                word.isNotEmpty() && word !in spoken && !(word.all(Char::isDigit) && spoken.any(Char::isDigit))
            }
    return if (missing.isEmpty()) emptyList() else listOf("$where: screen readers don't hear '${missing.first()}' of text '${label()}'")
}

/** What a screen reader says for this node: its description in place of everything inside it, else its text and its parts'; a field says both. */
private fun SemanticsNode.heard(): String {
    val description = config.getOrNull(SemanticsProperties.ContentDescription).orEmpty().joinToString(" ")
    val state = config.getOrNull(SemanticsProperties.StateDescription).orEmpty()
    val text =
        listOfNotNull(config.getOrNull(SemanticsProperties.EditableText)?.text) +
            config.getOrNull(SemanticsProperties.Text).orEmpty().map { it.text }
    val field = SemanticsProperties.EditableText in config
    if (description.isNotBlank() && !field) return "$description $state"
    val parts =
        children
            .filter { !it.config.isMergingSemanticsOfDescendants && SemanticsProperties.HideFromAccessibility !in it.config }
            .map { it.heard() }
    return (listOf(description, state) + text + parts).joinToString(" ")
}

private val nonWord = Regex("[^\\p{L}\\p{N}]+")

private fun spokenForm(text: String): String = text.filter(Char::isLetterOrDigit).lowercase()

private fun TextLayoutResult.ellipsized(): Boolean =
    layoutInput.overflow != TextOverflow.Clip &&
        layoutInput.overflow != TextOverflow.Visible &&
        (multiParagraph.didExceedMaxLines || (0 until lineCount).any { isLineEllipsized(it) })

private fun TextLayoutResult.breaksMidWord(): Boolean {
    val text = layoutInput.text.text
    return (0 until lineCount - 1).any { line ->
        val end = getLineEnd(line)
        end in 1 until text.length && text[end - 1].isLetterOrDigit() && text[end].isLetterOrDigit()
    }
}

private fun SemanticsNode.isContent(): Boolean =
    SemanticsProperties.Text in config ||
        SemanticsProperties.EditableText in config ||
        SemanticsProperties.ContentDescription in config ||
        SemanticsActions.OnClick in config

private fun SemanticsNode.isTappable(): Boolean =
    SemanticsActions.OnClick in config &&
        SemanticsProperties.Disabled !in config &&
        config.getOrNull(SemanticsProperties.Role) in tappableRoles

private fun SemanticsNode.hidden(): Boolean =
    generateSequence(this) { it.parent }.any { SemanticsProperties.HideFromAccessibility in it.config }

private fun SemanticsNode.insideHorizontalScroll(): Boolean =
    generateSequence(parent) { it.parent }.any { SemanticsProperties.HorizontalScrollAxisRange in it.config }

/** Calendar days share a row seven to a week, so in a narrow window they're narrower than a touch target by design. */
private fun SemanticsNode.rowKey(): Pair<Int, Int> = rootNode().id to positionInRoot.y.toInt()

private fun SemanticsNode.sameCellAs(other: SemanticsNode): Boolean =
    rootNode().id == other.rootNode().id && abs(size.height - other.size.height) <= 2 && abs(size.width - other.size.width) <= 2

private fun SemanticsNode.rootNode(): SemanticsNode = generateSequence(this) { it.parent }.last()

private fun SemanticsNode.density(): Float = layoutInfo.density.density

private fun SemanticsNode.label(): String =
    (
        config.getOrNull(SemanticsProperties.ContentDescription)?.firstOrNull()
            ?: config.getOrNull(SemanticsProperties.Text)?.firstOrNull()?.text
            ?: config.getOrNull(SemanticsProperties.EditableText)?.text
            ?: config.getOrNull(SemanticsProperties.TestTag)
            ?: "node $id"
    ).take(48)

private fun Float.inDp(): String = "${"%.1f".format(this)}dp"
