@file:Suppress("ktlint:standard:function-naming")

package app.tandemforactual.ui.feature.sync

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.material.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import app.tandemforactual.data.json.longOrNull
import app.tandemforactual.ui.core.ACCOUNT_FIELD
import app.tandemforactual.ui.core.AMOUNT_FIELD
import app.tandemforactual.ui.core.CATEGORY_FIELD
import app.tandemforactual.ui.core.DATE_FIELD
import app.tandemforactual.ui.core.NOTES_FIELD
import app.tandemforactual.ui.core.PAYEE_FIELD
import app.tandemforactual.ui.core.format.formatAmount
import app.tandemforactual.ui.core.state.formatLiveDate
import app.tandemforactual.ui.design.cards.SurfaceCard
import app.tandemforactual.ui.design.rows.DividerLine
import app.tandemforactual.ui.design.theme.TandemSpacing
import app.tandemforactual.ui.design.theme.TandemTypography
import app.tandemforactual.ui.design.theme.isTightWidth
import app.tandemforactual.ui.design.theme.tandemPalette
import app.tandemforactual.ui.generated.resources.Res
import app.tandemforactual.ui.generated.resources.sync_edited_was
import app.tandemforactual.ui.generated.resources.sync_field_account
import app.tandemforactual.ui.generated.resources.sync_field_amount
import app.tandemforactual.ui.generated.resources.sync_field_category
import app.tandemforactual.ui.generated.resources.sync_field_date
import app.tandemforactual.ui.generated.resources.sync_field_notes
import app.tandemforactual.ui.generated.resources.sync_field_payee
import app.tandemforactual.ui.generated.resources.sync_value_none
import app.tandemforactual.ui.generated.resources.sync_value_uncategorized
import app.tandemforactual.ui.generated.resources.sync_value_unknown_account
import app.tandemforactual.ui.generated.resources.sync_value_unknown_payee
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.contentOrNull
import org.jetbrains.compose.resources.stringResource

internal data class TransactionDetailRow(
    val label: String,
    val value: String,
    val previousValue: String?,
)

@Composable
internal fun transactionDetailRows(
    current: JsonObject?,
    previous: JsonObject?,
    editedFields: Collection<String>,
    payeeName: (String) -> String?,
    accountName: (String) -> String?,
    categoryName: (String) -> String?,
    formatAmount: (Long) -> String,
    note: (String) -> String = { it },
): List<TransactionDetailRow> {
    if (current == null) return emptyList()
    val unknownPayee = stringResource(Res.string.sync_value_unknown_payee)
    val unknownAccount = stringResource(Res.string.sync_value_unknown_account)
    val uncategorized = stringResource(Res.string.sync_value_uncategorized)
    val none = stringResource(Res.string.sync_value_none)

    val names =
        DetailNames(
            payee = { payeeName(it) ?: unknownPayee },
            account = { accountName(it) ?: unknownAccount },
            category = { categoryName(it) ?: uncategorized },
            formatAmount = formatAmount,
            note = note,
        )

    fun text(
        version: JsonObject?,
        field: String,
    ): String? = (version?.get(field) as? JsonPrimitive)?.let { detailText(it, field, names) }
    return listOf(
        PAYEE_FIELD to stringResource(Res.string.sync_field_payee),
        ACCOUNT_FIELD to stringResource(Res.string.sync_field_account),
        DATE_FIELD to stringResource(Res.string.sync_field_date),
        AMOUNT_FIELD to stringResource(Res.string.sync_field_amount),
        CATEGORY_FIELD to stringResource(Res.string.sync_field_category),
        NOTES_FIELD to stringResource(Res.string.sync_field_notes),
    ).mapNotNull { (field, label) ->
        val value = text(current, field)
        val edited = field in editedFields
        if (value == null && !edited) return@mapNotNull null
        TransactionDetailRow(
            label = label,
            value = value ?: none,
            previousValue = if (edited) text(previous, field) ?: none else null,
        )
    }
}

private class DetailNames(
    val payee: (String) -> String,
    val account: (String) -> String,
    val category: (String) -> String,
    val formatAmount: (Long) -> String,
    val note: (String) -> String,
)

private fun detailText(
    value: JsonPrimitive,
    field: String,
    names: DetailNames,
): String? {
    if (value.contentOrNull == null) return null
    return when (field) {
        PAYEE_FIELD -> value.contentOrNull?.let(names.payee)
        ACCOUNT_FIELD -> value.contentOrNull?.let(names.account)
        CATEGORY_FIELD -> value.contentOrNull?.let(names.category)
        AMOUNT_FIELD -> value.longOrNull?.let(names.formatAmount)
        DATE_FIELD -> value.contentOrNull?.let(::formatLiveDate)
        NOTES_FIELD -> value.contentOrNull?.takeIf(String::isNotBlank)?.let(names.note)
        else -> value.contentOrNull?.takeIf(String::isNotBlank)
    }
}

@Composable
internal fun TransactionDetailsCard(rows: List<TransactionDetailRow>) {
    if (rows.isEmpty()) return
    SurfaceCard {
        Column(Modifier.fillMaxWidth().padding(vertical = TandemSpacing.extraSmall)) {
            rows.forEachIndexed { index, row ->
                if (index > 0) DividerLine()
                DetailRowLayout(row)
            }
        }
    }
}

/** A label and its value side by side, or the value under the label at large text sizes. */
@Composable
private fun DetailRowLayout(row: TransactionDetailRow) {
    val palette = tandemPalette
    val label: @Composable (Modifier) -> Unit = {
        Text(row.label, it, color = palette.muted, fontSize = TandemTypography.compactBody)
    }
    val value: @Composable (Modifier) -> Unit = { modifier ->
        Column(modifier, verticalArrangement = Arrangement.spacedBy(TandemSpacing.xxSmall)) {
            Text(
                row.value,
                color = if (row.previousValue != null) palette.accent else palette.text,
                fontSize = TandemTypography.compactBody,
                fontWeight = if (row.previousValue != null) FontWeight.SemiBold else FontWeight.Normal,
            )
            row.previousValue?.let {
                Text(stringResource(Res.string.sync_edited_was, it), color = palette.muted, fontSize = TandemTypography.caption)
            }
        }
    }
    val padding = Modifier.fillMaxWidth().padding(horizontal = TandemSpacing.large, vertical = TandemSpacing.medium)
    if (isTightWidth()) {
        Column(padding, verticalArrangement = Arrangement.spacedBy(TandemSpacing.xxSmall)) {
            label(Modifier)
            value(Modifier.fillMaxWidth())
        }
    } else {
        Row(padding, horizontalArrangement = Arrangement.spacedBy(TandemSpacing.medium), verticalAlignment = Alignment.CenterVertically) {
            label(Modifier.widthIn(min = 88.dp))
            value(Modifier.weight(1f))
        }
    }
}
