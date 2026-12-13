@file:Suppress("ktlint:standard:function-naming")

package app.tandemforactual.ui.feature.rules

import androidx.compose.foundation.layout.Column
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import app.tandemforactual.data.actual.HealthRow
import app.tandemforactual.data.actual.RULE_PREVIEW_LIMIT
import app.tandemforactual.ui.core.format.formatInteger
import app.tandemforactual.ui.core.session.TandemMobileSession
import app.tandemforactual.ui.core.state.AppState
import app.tandemforactual.ui.core.state.formatLiveDate
import app.tandemforactual.ui.core.state.maskedCurrency
import app.tandemforactual.ui.core.state.parseAmountMinorUnits
import app.tandemforactual.ui.design.rows.DividerLine
import app.tandemforactual.ui.design.rows.ListRow
import app.tandemforactual.ui.design.rows.ListRowOptions
import app.tandemforactual.ui.design.rows.RowLeading
import app.tandemforactual.ui.design.rows.SectionCard
import app.tandemforactual.ui.generated.resources.Res
import app.tandemforactual.ui.generated.resources.accounts_no_payee
import app.tandemforactual.ui.generated.resources.rules_preview_count
import app.tandemforactual.ui.generated.resources.rules_preview_detail
import app.tandemforactual.ui.generated.resources.rules_preview_many
import app.tandemforactual.ui.generated.resources.rules_preview_none
import kotlinx.coroutines.delay
import org.jetbrains.compose.resources.pluralStringResource
import org.jetbrains.compose.resources.stringResource

private const val PREVIEW_DEBOUNCE_MILLIS = 400L
private const val PREVIEW_ROWS_SHOWN = 5

/** Shows which existing transactions the rule's conditions match while it's being edited. */
@Composable
internal fun RulePreview(
    state: AppState,
    mobileSession: TandemMobileSession,
    draft: RuleDraft,
) {
    var matches by remember { mutableStateOf<List<HealthRow>?>(null) }
    LaunchedEffect(draft) {
        delay(PREVIEW_DEBOUNCE_MILLIS)
        val body = draft.toPreviewBody { text -> state.parseAmountMinorUnits(text) }
        matches =
            body?.let {
                mobileSession.insights.previewRule(
                    state.selectedBudgetId,
                    it,
                    state.encryptedPassword.takeIf { p ->
                        p.isNotBlank()
                    },
                )
            }
    }
    val found = matches ?: return
    SectionCard(
        when (found.size) {
            0 -> stringResource(Res.string.rules_preview_none)
            RULE_PREVIEW_LIMIT -> stringResource(Res.string.rules_preview_many)
            else -> pluralStringResource(Res.plurals.rules_preview_count, found.size, formatInteger(found.size))
        },
        stringResource(Res.string.rules_preview_detail),
    ) {
        Column {
            found.take(PREVIEW_ROWS_SHOWN).forEachIndexed { index, row ->
                if (index > 0) DividerLine()
                ListRow(
                    row.name ?: stringResource(Res.string.accounts_no_payee),
                    listOfNotNull(row.date?.let(::formatLiveDate), row.account).joinToString(" · "),
                    row.amount?.let(state::maskedCurrency),
                    leading = RowLeading.Payee(row.name),
                    options = ListRowOptions(showChevron = false, dense = true),
                )
            }
        }
    }
}
