@file:Suppress("ktlint:standard:function-naming")

package app.tandemforactual.ui.feature.settings

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import app.tandemforactual.data.migration.MigrationDateOrder
import app.tandemforactual.data.migration.MigrationSource
import app.tandemforactual.ui.design.buttons.TandemActionButton
import app.tandemforactual.ui.design.buttons.TandemActionButtonTone
import app.tandemforactual.ui.design.feedback.BodyText
import app.tandemforactual.ui.design.feedback.InlineMessage
import app.tandemforactual.ui.design.feedback.InlineMessageKind
import app.tandemforactual.ui.design.rows.DividerLine
import app.tandemforactual.ui.design.rows.ListRow
import app.tandemforactual.ui.design.rows.ListRowOptions
import app.tandemforactual.ui.design.rows.LocalRowLogos
import app.tandemforactual.ui.design.rows.RowLeading
import app.tandemforactual.ui.design.rows.RowLogos
import app.tandemforactual.ui.design.rows.SectionCard
import app.tandemforactual.ui.design.templates.ChoiceRow
import app.tandemforactual.ui.design.templates.ToggleRow
import app.tandemforactual.ui.design.theme.TandemPalette
import app.tandemforactual.ui.design.theme.TandemSpacing
import app.tandemforactual.ui.design.theme.tandemPalette
import app.tandemforactual.ui.generated.resources.Res
import app.tandemforactual.ui.generated.resources.migration_back
import app.tandemforactual.ui.generated.resources.migration_change_file
import app.tandemforactual.ui.generated.resources.migration_choose_file
import app.tandemforactual.ui.generated.resources.migration_continue
import app.tandemforactual.ui.generated.resources.migration_date_format_auto
import app.tandemforactual.ui.generated.resources.migration_date_format_day_first
import app.tandemforactual.ui.generated.resources.migration_date_format_month_first
import app.tandemforactual.ui.generated.resources.migration_date_format_title
import app.tandemforactual.ui.generated.resources.migration_destination_current
import app.tandemforactual.ui.generated.resources.migration_destination_new
import app.tandemforactual.ui.generated.resources.migration_done_button
import app.tandemforactual.ui.generated.resources.migration_done_message
import app.tandemforactual.ui.generated.resources.migration_guide_firefly
import app.tandemforactual.ui.generated.resources.migration_guide_mint
import app.tandemforactual.ui.generated.resources.migration_guide_monarch
import app.tandemforactual.ui.generated.resources.migration_guide_simplifi
import app.tandemforactual.ui.generated.resources.migration_guide_ynab
import app.tandemforactual.ui.generated.resources.migration_guide_ynab4
import app.tandemforactual.ui.generated.resources.migration_option_run_rules
import app.tandemforactual.ui.generated.resources.migration_option_run_rules_detail
import app.tandemforactual.ui.generated.resources.migration_option_unreviewed
import app.tandemforactual.ui.generated.resources.migration_review_note
import app.tandemforactual.ui.generated.resources.migration_source_firefly
import app.tandemforactual.ui.generated.resources.migration_source_firefly_detail
import app.tandemforactual.ui.generated.resources.migration_source_mint
import app.tandemforactual.ui.generated.resources.migration_source_mint_detail
import app.tandemforactual.ui.generated.resources.migration_source_monarch
import app.tandemforactual.ui.generated.resources.migration_source_monarch_detail
import app.tandemforactual.ui.generated.resources.migration_source_simplifi
import app.tandemforactual.ui.generated.resources.migration_source_simplifi_detail
import app.tandemforactual.ui.generated.resources.migration_source_ynab
import app.tandemforactual.ui.generated.resources.migration_source_ynab4
import app.tandemforactual.ui.generated.resources.migration_source_ynab4_detail
import app.tandemforactual.ui.generated.resources.migration_source_ynab_detail
import app.tandemforactual.ui.generated.resources.migration_step_instructions
import app.tandemforactual.ui.generated.resources.migration_step_source
import app.tandemforactual.ui.generated.resources.migration_target_current
import app.tandemforactual.ui.generated.resources.migration_target_new
import app.tandemforactual.ui.generated.resources.migration_target_title
import com.composables.icons.lucide.ArrowRightLeft
import com.composables.icons.lucide.Check
import com.composables.icons.lucide.Crown
import com.composables.icons.lucide.Flame
import com.composables.icons.lucide.FolderArchive
import com.composables.icons.lucide.Leaf
import com.composables.icons.lucide.Lucide
import com.composables.icons.lucide.Sparkles
import com.composables.icons.lucide.Sprout
import org.jetbrains.compose.resources.stringResource

@Composable
internal fun SourceStepContent(
    selected: MigrationSource,
    intoNewBudget: Boolean,
    budgetName: String,
    onSelectSource: (MigrationSource) -> Unit,
    onSelectTarget: (Boolean) -> Unit,
) {
    BodyText(stringResource(Res.string.migration_step_source))
    val logos = LocalRowLogos.current
    val palette = tandemPalette
    SectionCard("") {
        val entries =
            listOf(
                Triple(MigrationSource.YNAB, Res.string.migration_source_ynab, Res.string.migration_source_ynab_detail),
                Triple(MigrationSource.YNAB4, Res.string.migration_source_ynab4, Res.string.migration_source_ynab4_detail),
                Triple(MigrationSource.MINT, Res.string.migration_source_mint, Res.string.migration_source_mint_detail),
                Triple(MigrationSource.MONARCH, Res.string.migration_source_monarch, Res.string.migration_source_monarch_detail),
                Triple(MigrationSource.SIMPLIFI, Res.string.migration_source_simplifi, Res.string.migration_source_simplifi_detail),
                Triple(MigrationSource.FIREFLY, Res.string.migration_source_firefly, Res.string.migration_source_firefly_detail),
            )
        entries.forEachIndexed { index, (item, titleRes, detailRes) ->
            if (index > 0) DividerLine()
            val isSelected = item == selected
            ListRow(
                title = stringResource(titleRes),
                subtitle = stringResource(detailRes),
                leading = sourceLeading(item, logos, palette),
                options = ListRowOptions(choice = isSelected, selected = isSelected),
                onClick = { onSelectSource(item) },
            )
        }
    }
    SectionCard(stringResource(Res.string.migration_target_title)) {
        ListRow(
            title = stringResource(Res.string.migration_target_new, budgetName),
            leading = RowLeading.Icon(if (intoNewBudget) Lucide.Check else Lucide.ArrowRightLeft),
            onClick = { onSelectTarget(true) },
        )
        DividerLine()
        ListRow(
            title = stringResource(Res.string.migration_target_current, budgetName),
            leading = RowLeading.Icon(if (!intoNewBudget) Lucide.Check else Lucide.ArrowRightLeft),
            onClick = { onSelectTarget(false) },
        )
    }
}

@Composable
internal fun FileStepContent(
    source: MigrationSource,
    pickedFile: String?,
    enabled: Boolean,
    onPickFile: () -> Unit,
) {
    BodyText(stringResource(Res.string.migration_step_instructions, stringResource(sourceLabelRes(source))))
    val guideRes =
        when (source) {
            MigrationSource.YNAB -> Res.string.migration_guide_ynab
            MigrationSource.YNAB4 -> Res.string.migration_guide_ynab4
            MigrationSource.MINT -> Res.string.migration_guide_mint
            MigrationSource.MONARCH -> Res.string.migration_guide_monarch
            MigrationSource.SIMPLIFI -> Res.string.migration_guide_simplifi
            MigrationSource.FIREFLY -> Res.string.migration_guide_firefly
        }
    InlineMessage(stringResource(guideRes), InlineMessageKind.INFO)
    val fileButtonLabel =
        pickedFile?.let { stringResource(Res.string.migration_change_file, it) }
            ?: stringResource(Res.string.migration_choose_file)
    TandemActionButton(
        label = fileButtonLabel,
        tone = TandemActionButtonTone.NEUTRAL,
        modifier = Modifier.fillMaxWidth(),
        enabled = enabled,
        onClick = onPickFile,
    )
}

@Composable
internal fun ReviewStepContent(
    source: MigrationSource,
    intoNewBudget: Boolean,
    busy: Boolean,
    options: MigrationReviewOptions,
    onOptionsChange: (MigrationReviewOptions) -> Unit,
) {
    val destination = stringResource(if (intoNewBudget) Res.string.migration_destination_new else Res.string.migration_destination_current)
    BodyText(stringResource(Res.string.migration_review_note, stringResource(sourceLabelRes(source)), destination))
    SectionCard("") {
        ToggleRow(
            stringResource(Res.string.migration_option_run_rules),
            stringResource(Res.string.migration_option_run_rules_detail),
            checked = options.runRules,
            enabled = !busy,
            onChange = { onOptionsChange(options.copy(runRules = it)) },
        )
        DividerLine()
        ToggleRow(
            stringResource(Res.string.migration_option_unreviewed),
            checked = options.markUnreviewed,
            enabled = !busy,
            onChange = { onOptionsChange(options.copy(markUnreviewed = it)) },
        )
    }
    if (source != MigrationSource.YNAB4) {
        SectionCard(stringResource(Res.string.migration_date_format_title)) {
            val choices =
                listOf(
                    MigrationDateOrder.AUTO to Res.string.migration_date_format_auto,
                    MigrationDateOrder.MONTH_FIRST to Res.string.migration_date_format_month_first,
                    MigrationDateOrder.DAY_FIRST to Res.string.migration_date_format_day_first,
                )
            choices.forEachIndexed { index, (order, labelRes) ->
                if (index > 0) DividerLine()
                ChoiceRow(
                    title = stringResource(labelRes),
                    selected = options.dateOrder == order,
                    onClick = { if (!busy) onOptionsChange(options.copy(dateOrder = order)) },
                )
            }
        }
    }
}

@Composable
internal fun DoneStepContent(
    summary: String?,
    source: MigrationSource,
    intoNewBudget: Boolean,
) {
    val target = stringResource(if (intoNewBudget) Res.string.migration_destination_new else Res.string.migration_destination_current)
    InlineMessage(
        summary ?: stringResource(Res.string.migration_done_message, stringResource(sourceLabelRes(source)), target),
        if (summary != null) InlineMessageKind.SUCCESS else InlineMessageKind.INFO,
    )
}

@Composable
internal fun WizardActions(
    step: WizardStep,
    busy: Boolean,
    onBack: () -> Unit,
    onNext: () -> Unit,
    onDone: () -> Unit,
) {
    Row(
        Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(TandemSpacing.small),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (step != WizardStep.SOURCE && step != WizardStep.DONE) {
            TandemActionButton(
                stringResource(Res.string.migration_back),
                TandemActionButtonTone.NEUTRAL,
                Modifier.weight(1f),
                enabled = !busy,
                onClick = onBack,
            )
        }
        TandemActionButton(
            stringResource(if (step == WizardStep.DONE) Res.string.migration_done_button else Res.string.migration_continue),
            TandemActionButtonTone.PRIMARY,
            Modifier.weight(1f),
            enabled = !busy,
            loading = busy,
            onClick = if (step == WizardStep.DONE) onDone else onNext,
        )
    }
}

internal fun sourceLabelRes(source: MigrationSource) =
    when (source) {
        MigrationSource.YNAB -> Res.string.migration_source_ynab
        MigrationSource.YNAB4 -> Res.string.migration_source_ynab4
        MigrationSource.MINT -> Res.string.migration_source_mint
        MigrationSource.MONARCH -> Res.string.migration_source_monarch
        MigrationSource.SIMPLIFI -> Res.string.migration_source_simplifi
        MigrationSource.FIREFLY -> Res.string.migration_source_firefly
    }

private fun sourceLeading(
    source: MigrationSource,
    logos: RowLogos?,
    palette: TandemPalette,
): RowLeading =
    when (source) {
        MigrationSource.YNAB -> RowLeading.Merchant(logos?.bySlug?.invoke("you-need-a-budget-badge"), Lucide.Sprout)
        MigrationSource.YNAB4 -> RowLeading.Icon(Lucide.FolderArchive, tint = palette.syncing)
        MigrationSource.MINT -> RowLeading.Icon(Lucide.Leaf, tint = palette.positive)
        MigrationSource.MONARCH -> RowLeading.Icon(Lucide.Crown, tint = palette.warning)
        MigrationSource.SIMPLIFI -> RowLeading.Icon(Lucide.Sparkles, tint = palette.accent)
        MigrationSource.FIREFLY -> RowLeading.Merchant(logos?.bySlug?.invoke("firefly-iii-badge"), Lucide.Flame)
    }
