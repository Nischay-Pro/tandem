@file:Suppress("ktlint:standard:function-naming")

package app.tandemforactual.ui.feature.sync

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.Icon
import androidx.compose.material.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import app.tandemforactual.data.actual.ChangeSet
import app.tandemforactual.data.planning.Undone
import app.tandemforactual.data.planning.UndoneChange
import app.tandemforactual.ui.design.theme.TandemIconSize
import app.tandemforactual.ui.design.theme.TandemSpacing
import app.tandemforactual.ui.design.theme.TandemTypography
import app.tandemforactual.ui.design.theme.tandemPalette
import app.tandemforactual.ui.generated.resources.Res
import app.tandemforactual.ui.generated.resources.sync_extension_label_description
import app.tandemforactual.ui.generated.resources.sync_history_partly_undone
import app.tandemforactual.ui.generated.resources.sync_history_redid
import app.tandemforactual.ui.generated.resources.sync_history_undid
import app.tandemforactual.ui.generated.resources.sync_history_undid_earlier
import app.tandemforactual.ui.generated.resources.sync_history_undone
import com.composables.icons.lucide.Lucide
import com.composables.icons.lucide.Undo2
import org.jetbrains.compose.resources.stringResource

/** How a row shows what was undone: its title, whether it is itself an undo, and how much of it was taken back. */
internal class UndoLook(
    val title: String,
    val isUndo: Boolean,
    val undone: Undone?,
)

/** An undo is titled after the change it took back, from [all] the changes listed, and undoing that says redid. */
@Composable
internal fun changeTitle(
    set: ChangeSet,
    marks: List<UndoneChange>,
    all: List<ChangeSet>,
    texts: ChangeTexts,
): String {
    var original = set
    var undos = 0
    while (true) {
        val mark = marks.lastOrNull { it.wrote(original) } ?: break
        // Only an older change can have been taken back, so this ends.
        val older = original.millis
        original = all.firstOrNull { mark.took(it) && it.millis < older } ?: return stringResource(Res.string.sync_history_undid_earlier)
        undos++
    }
    val title = texts.title(original)
    return when {
        undos == 0 -> title
        undos % 2 == 1 -> stringResource(Res.string.sync_history_undid, title)
        else -> stringResource(Res.string.sync_history_redid, title)
    }
}

@Composable
private fun undoneText(undone: Undone): String =
    stringResource(if (undone == Undone.WHOLE) Res.string.sync_history_undone else Res.string.sync_history_partly_undone)

/** Read as one sentence once a change is undone, with that said right after what the change was. */
@Composable
internal fun rowSentence(
    set: ChangeSet,
    look: UndoLook,
    meta: String,
): Modifier {
    val undone = look.undone ?: return Modifier
    val extension = if (set.extension) stringResource(Res.string.sync_extension_label_description) else null
    val sentence = listOfNotNull(look.title, undoneText(undone), meta, extension).joinToString(". ")
    return Modifier.clearAndSetSemantics { contentDescription = sentence }
}

/** The row's round icon, with an undo badge once the change was taken back. */
@Composable
internal fun ChangeRowIcon(
    icon: ImageVector,
    badged: Boolean,
) {
    val palette = tandemPalette
    Box(Modifier.size(40.dp)) {
        Box(Modifier.size(40.dp).clip(CircleShape).background(palette.surface), contentAlignment = Alignment.Center) {
            Icon(icon, null, Modifier.size(TandemIconSize.medium), tint = palette.text)
        }
        if (badged) {
            Box(
                Modifier
                    .align(Alignment.BottomEnd)
                    .size(TandemIconSize.medium)
                    .clip(CircleShape)
                    .background(palette.text),
                contentAlignment = Alignment.Center,
            ) {
                Icon(Lucide.Undo2, null, Modifier.padding(TandemSpacing.extraSmall), tint = palette.background)
            }
        }
    }
}

/** The word with the undo icon, so it doesn't rely on colour. */
@Composable
internal fun UndoneLabel(
    undone: Undone,
    modifier: Modifier = Modifier,
) {
    Row(modifier, Arrangement.spacedBy(TandemSpacing.xxSmall), Alignment.CenterVertically) {
        Icon(Lucide.Undo2, null, Modifier.size(TandemIconSize.small), tint = tandemPalette.muted)
        Text(undoneText(undone), color = tandemPalette.muted, fontSize = TandemTypography.label, fontWeight = FontWeight.Medium)
    }
}
