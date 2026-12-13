@file:Suppress("ktlint:standard:function-naming")

package app.tandemforactual.ui.feature.reports
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.padding
import androidx.compose.material.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import app.tandemforactual.data.planning.CustomReport
import app.tandemforactual.ui.core.ui.DateField
import app.tandemforactual.ui.design.buttons.TandemActionButton
import app.tandemforactual.ui.design.buttons.TandemActionButtonTone
import app.tandemforactual.ui.design.theme.TandemSpacing
import app.tandemforactual.ui.design.theme.TandemTypography
import app.tandemforactual.ui.design.theme.tandemPalette
import app.tandemforactual.ui.generated.resources.Res
import app.tandemforactual.ui.generated.resources.date_picker_choose_date
import app.tandemforactual.ui.generated.resources.reports_delete
import app.tandemforactual.ui.generated.resources.reports_from
import app.tandemforactual.ui.generated.resources.reports_save_changes
import app.tandemforactual.ui.generated.resources.reports_save_report
import app.tandemforactual.ui.generated.resources.reports_saved
import app.tandemforactual.ui.generated.resources.reports_to
import com.composables.icons.lucide.Lucide
import com.composables.icons.lucide.Save
import com.composables.icons.lucide.Trash2
import org.jetbrains.compose.resources.stringResource

/** The delete and save buttons under a custom report. */
@Composable
internal fun CustomReportActions(
    saved: CustomReport?,
    draft: CustomReport,
    onDelete: () -> Unit,
    onSave: () -> Unit,
) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(TandemSpacing.small),
    ) {
        if (saved != null) {
            TandemActionButton(
                stringResource(Res.string.reports_delete),
                TandemActionButtonTone.DESTRUCTIVE,
                Modifier.weight(1f),
                icon = Lucide.Trash2,
            ) {
                onDelete()
            }
        }
        TandemActionButton(
            when {
                saved == null -> stringResource(Res.string.reports_save_report)
                saved == draft -> stringResource(Res.string.reports_saved)
                else -> stringResource(Res.string.reports_save_changes)
            },
            TandemActionButtonTone.PRIMARY,
            Modifier.weight(1f),
            icon = Lucide.Save,
            enabled = saved != draft,
        ) {
            onSave()
        }
    }
}

/** The from and to date fields shown for a custom period. */
@Composable
internal fun CustomRangeFields(
    draft: CustomReport,
    onChange: (CustomReport) -> Unit,
) {
    Row(
        Modifier.padding(horizontal = TandemSpacing.large),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(TandemSpacing.small),
    ) {
        Column(Modifier.weight(1f)) {
            DateField(
                stringResource(Res.string.reports_from),
                draft.startDate?.ifBlank { null },
                stringResource(Res.string.date_picker_choose_date),
            ) { onChange(draft.copy(startDate = it)) }
        }
        Column(Modifier.weight(1f)) {
            DateField(
                stringResource(Res.string.reports_to),
                draft.endDate?.ifBlank { null },
                stringResource(Res.string.date_picker_choose_date),
            ) { onChange(draft.copy(endDate = it)) }
        }
    }
}

@Composable
internal fun ControlLabel(text: String) {
    Text(
        text,
        Modifier.padding(horizontal = TandemSpacing.large),
        color = tandemPalette.muted,
        fontSize = TandemTypography.caption,
        fontWeight = FontWeight.SemiBold,
    )
}

internal fun String?.isIsoDate() = this != null && Regex("""^\d{4}-\d{2}-\d{2}$""").matches(this)
