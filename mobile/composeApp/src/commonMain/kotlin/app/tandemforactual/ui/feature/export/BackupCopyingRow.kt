@file:Suppress("ktlint:standard:function-naming")

package app.tandemforactual.ui.feature.export

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.padding
import androidx.compose.material.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import app.tandemforactual.ui.core.format.fileSize
import app.tandemforactual.ui.core.format.resolve
import app.tandemforactual.ui.core.platform.CopyingBackup
import app.tandemforactual.ui.design.buttons.TandemActionButton
import app.tandemforactual.ui.design.buttons.TandemActionButtonTone
import app.tandemforactual.ui.design.feedback.ProgressBar
import app.tandemforactual.ui.design.rows.ListRow
import app.tandemforactual.ui.design.rows.RowLeading
import app.tandemforactual.ui.design.theme.TandemSpacing
import app.tandemforactual.ui.design.theme.TandemTypography
import app.tandemforactual.ui.design.theme.tandemPalette
import app.tandemforactual.ui.generated.resources.Res
import app.tandemforactual.ui.generated.resources.backup_copying
import app.tandemforactual.ui.generated.resources.backup_copying_cancel
import app.tandemforactual.ui.generated.resources.backup_copying_progress
import com.composables.icons.lucide.ArchiveRestore
import com.composables.icons.lucide.Lucide
import kotlinx.coroutines.delay
import org.jetbrains.compose.resources.stringResource

/** A backup being copied from its source, with the megabytes so far and a way to stop. */
@Composable
internal fun BackupCopyingRow(
    copying: CopyingBackup,
    onCancel: () -> Unit,
) {
    var shown by remember(copying) { mutableStateOf(copying.worthShowing(0L)) }
    LaunchedEffect(copying) {
        delay(CopyingBackup.SHOWN_AFTER_MILLIS)
        shown = copying.worthShowing(CopyingBackup.SHOWN_AFTER_MILLIS)
    }
    if (!shown) return
    val total = copying.total?.let { maxOf(it, copying.copied) }
    val copied = fileSize(copying.copied).resolve()
    ListRow(
        stringResource(Res.string.backup_copying),
        if (total == null) copied else stringResource(Res.string.backup_copying_progress, copied, fileSize(total).resolve()),
        leading = RowLeading.Icon(Lucide.ArchiveRestore),
        subtitleContent =
            total?.takeIf { it > 0 }?.let { size ->
                {
                    RowProgress(
                        stringResource(Res.string.backup_copying_progress, copied, fileSize(size).resolve()),
                        copying.copied.toFloat() / size,
                    )
                }
            },
        trailingContent = {
            TandemActionButton(stringResource(Res.string.backup_copying_cancel), TandemActionButtonTone.NEUTRAL, onClick = onCancel)
        },
    )
}

/** The count and the bar under a row's title, as a row draws either its subtitle or this. */
@Composable
internal fun RowProgress(
    count: String,
    fraction: Float,
) {
    Column(Modifier.padding(top = TandemSpacing.extraSmall), verticalArrangement = Arrangement.spacedBy(TandemSpacing.extraSmall)) {
        Text(count, color = tandemPalette.muted, fontSize = TandemTypography.caption)
        ProgressBar(fraction, tandemPalette.accent)
    }
}
