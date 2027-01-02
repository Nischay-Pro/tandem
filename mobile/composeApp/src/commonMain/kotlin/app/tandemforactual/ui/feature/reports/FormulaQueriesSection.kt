@file:Suppress("ktlint:standard:function-naming")

package app.tandemforactual.ui.feature.reports

import androidx.compose.animation.animateContentSize
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import app.tandemforactual.data.store.FormulaQuery
import app.tandemforactual.data.store.FormulaTimeFrameMode
import app.tandemforactual.data.store.newFormulaQuery
import app.tandemforactual.ui.core.MONTH_LENGTH
import app.tandemforactual.ui.core.format.platformTodayIsoDate
import app.tandemforactual.ui.core.ui.DateField
import app.tandemforactual.ui.design.buttons.TandemActionButton
import app.tandemforactual.ui.design.buttons.TandemActionButtonTone
import app.tandemforactual.ui.design.buttons.TandemIconButton
import app.tandemforactual.ui.design.inputs.PillGrid
import app.tandemforactual.ui.design.templates.TextFieldCard
import app.tandemforactual.ui.design.templates.TextFieldOptions
import app.tandemforactual.ui.design.theme.TandemShapes
import app.tandemforactual.ui.design.theme.TandemSpacing
import app.tandemforactual.ui.design.theme.TandemTypography
import app.tandemforactual.ui.design.theme.tandemPalette
import app.tandemforactual.ui.generated.resources.Res
import app.tandemforactual.ui.generated.resources.report_range_last_year
import app.tandemforactual.ui.generated.resources.report_range_year_to_date
import app.tandemforactual.ui.generated.resources.reports_formula_queries
import app.tandemforactual.ui.generated.resources.reports_formula_queries_hint
import app.tandemforactual.ui.generated.resources.reports_formula_query_add
import app.tandemforactual.ui.generated.resources.reports_formula_query_choose_date
import app.tandemforactual.ui.generated.resources.reports_formula_query_end
import app.tandemforactual.ui.generated.resources.reports_formula_query_filters
import app.tandemforactual.ui.generated.resources.reports_formula_query_match_all
import app.tandemforactual.ui.generated.resources.reports_formula_query_match_any
import app.tandemforactual.ui.generated.resources.reports_formula_query_name
import app.tandemforactual.ui.generated.resources.reports_formula_query_remove
import app.tandemforactual.ui.generated.resources.reports_formula_query_start
import app.tandemforactual.ui.generated.resources.reports_formula_query_taken
import app.tandemforactual.ui.generated.resources.reports_formula_range_all
import app.tandemforactual.ui.generated.resources.reports_formula_range_fixed
import app.tandemforactual.ui.generated.resources.reports_formula_range_last_quarter
import app.tandemforactual.ui.generated.resources.reports_formula_range_live
import app.tandemforactual.ui.generated.resources.reports_formula_range_prior_year
import app.tandemforactual.ui.generated.resources.reports_formula_range_this_quarter
import app.tandemforactual.ui.generated.resources.reports_range_last_month
import com.composables.icons.lucide.Lucide
import com.composables.icons.lucide.Plus
import com.composables.icons.lucide.Trash2
import org.jetbrains.compose.resources.StringResource
import org.jetbrains.compose.resources.pluralStringResource
import org.jetbrains.compose.resources.stringResource

/** The card's named queries: their time frames, how their filters combine, and new ones added as Actual adds them. */
@Composable
internal fun FormulaQueriesSection(
    queries: List<FormulaQuery>,
    onChange: (List<FormulaQuery>) -> Unit,
    onInsert: (String) -> Unit,
) {
    val palette = tandemPalette
    Text(
        stringResource(Res.string.reports_formula_queries),
        Modifier.semantics { heading() },
        color = palette.text,
        fontSize = TandemTypography.body,
        fontWeight = FontWeight.SemiBold,
    )
    Text(stringResource(Res.string.reports_formula_queries_hint), color = palette.muted, fontSize = TandemTypography.caption)
    queries.forEachIndexed { index, query ->
        FormulaQueryCard(
            query,
            onChange = { changed -> onChange(queries.toMutableList().also { it[index] = changed }) },
            onRemove = { onChange(queries.filterIndexed { i, _ -> i != index }) },
            onInsert = onInsert,
        )
    }
    NewQueryRow(queries) { onChange(queries + it) }
}

@Composable
private fun FormulaQueryCard(
    query: FormulaQuery,
    onChange: (FormulaQuery) -> Unit,
    onRemove: () -> Unit,
    onInsert: (String) -> Unit,
) {
    val palette = tandemPalette
    val shape = RoundedCornerShape(TandemShapes.medium)
    Column(
        Modifier
            .fillMaxWidth()
            .border(1.dp, palette.border, shape)
            .padding(TandemSpacing.medium)
            .animateContentSize(),
        verticalArrangement = Arrangement.spacedBy(TandemSpacing.small),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(TandemSpacing.small)) {
            Text(
                query.name,
                Modifier.weight(1f),
                color = palette.text,
                fontSize = TandemTypography.body,
                fontFamily = FontFamily.Monospace,
                fontWeight = FontWeight.SemiBold,
            )
            TandemIconButton(Lucide.Trash2, stringResource(Res.string.reports_formula_query_remove, query.name), onClick = onRemove)
        }
        InsertChips(listOf("QUERY(\"${query.name}\")", "QUERY_COUNT(\"${query.name}\")"), onInsert)
        val today = platformTodayIsoDate()
        PillGrid(
            FormulaTimeFrameMode.entries.map { it to stringResource(it.label) },
            query.mode,
            { mode -> mode?.let { onChange(query.withMode(it, today)) } },
            columns = 3,
        )
        if (query.mode?.usesDates == true) QueryDates(query, onChange)
        if (query.filterCount > 0) {
            Text(
                pluralStringResource(Res.plurals.reports_formula_query_filters, query.filterCount, query.filterCount),
                color = palette.muted,
                fontSize = TandemTypography.caption,
            )
        }
        if (query.filterCount > 1) {
            PillGrid(
                listOf(
                    false to stringResource(Res.string.reports_formula_query_match_all),
                    true to stringResource(Res.string.reports_formula_query_match_any),
                ),
                query.matchesAny,
                { onChange(query.withMatchesAny(it)) },
                columns = 2,
            )
        }
    }
}

@Composable
private fun QueryDates(
    query: FormulaQuery,
    onChange: (FormulaQuery) -> Unit,
) {
    val dates = query.datesOn(platformTodayIsoDate())
    val start = dates.first?.asDay()
    val end = dates.second?.asDay()
    val empty = stringResource(Res.string.reports_formula_query_choose_date)
    DateField(stringResource(Res.string.reports_formula_query_start), start, empty) { picked ->
        picked?.let { onChange(query.withDates(it, end ?: it)) }
    }
    DateField(stringResource(Res.string.reports_formula_query_end), end, empty) { picked ->
        picked?.let { onChange(query.withDates(start ?: it, it)) }
    }
}

@Composable
private fun NewQueryRow(
    queries: List<FormulaQuery>,
    onAdd: (FormulaQuery) -> Unit,
) {
    var name by rememberSaveable { mutableStateOf("") }
    val clean = name.trim()
    val taken = queries.any { it.name == clean }
    val add = {
        if (clean.isNotEmpty() && !taken) {
            onAdd(newFormulaQuery(clean, platformTodayIsoDate()))
            name = ""
        }
    }
    TextFieldCard(stringResource(Res.string.reports_formula_query_name), name, { name = it }, TextFieldOptions(onSubmit = add))
    if (taken) {
        Text(stringResource(Res.string.reports_formula_query_taken), color = tandemPalette.negative, fontSize = TandemTypography.caption)
    }
    TandemActionButton(
        stringResource(Res.string.reports_formula_query_add),
        TandemActionButtonTone.NEUTRAL,
        modifier = Modifier.fillMaxWidth(),
        icon = Lucide.Plus,
        enabled = clean.isNotEmpty() && !taken,
        onClick = add,
    )
}

/** A query saved with a month for its date, read as the month's first day. */
private fun String.asDay() = if (length == MONTH_LENGTH) "$this-01" else this

private val FormulaTimeFrameMode.label: StringResource
    get() =
        when (this) {
            FormulaTimeFrameMode.SLIDING_WINDOW -> Res.string.reports_formula_range_live
            FormulaTimeFrameMode.STATIC -> Res.string.reports_formula_range_fixed
            FormulaTimeFrameMode.FULL -> Res.string.reports_formula_range_all
            FormulaTimeFrameMode.LAST_MONTH -> Res.string.reports_range_last_month
            FormulaTimeFrameMode.LAST_YEAR -> Res.string.report_range_last_year
            FormulaTimeFrameMode.YEAR_TO_DATE -> Res.string.report_range_year_to_date
            FormulaTimeFrameMode.PRIOR_YEAR_TO_DATE -> Res.string.reports_formula_range_prior_year
            FormulaTimeFrameMode.CURRENT_QUARTER -> Res.string.reports_formula_range_this_quarter
            FormulaTimeFrameMode.PREVIOUS_QUARTER -> Res.string.reports_formula_range_last_quarter
        }
