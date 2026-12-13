@file:Suppress("ktlint:standard:function-naming")

package app.tandemforactual.ui.feature.transactions.orders

import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import app.tandemforactual.data.orders.OrderColumnMapping
import app.tandemforactual.data.orders.OrderField
import app.tandemforactual.data.orders.OrderFile
import app.tandemforactual.data.orders.RetailOrder
import app.tandemforactual.data.orders.parseMappedOrders
import app.tandemforactual.ui.core.format.formatInteger
import app.tandemforactual.ui.core.importing.StatementCsvColumn
import app.tandemforactual.ui.core.ui.CsvColumnPicker
import app.tandemforactual.ui.design.buttons.TandemActionButton
import app.tandemforactual.ui.design.buttons.TandemActionButtonTone
import app.tandemforactual.ui.design.buttons.TandemModalHeader
import app.tandemforactual.ui.design.sheets.SheetCard
import app.tandemforactual.ui.design.sheets.TandemTaskSheet
import app.tandemforactual.ui.design.templates.TextFieldCard
import app.tandemforactual.ui.design.templates.TextFieldOptions
import app.tandemforactual.ui.design.templates.ToggleRow
import app.tandemforactual.ui.design.theme.TandemTypography
import app.tandemforactual.ui.design.theme.tandemPalette
import app.tandemforactual.ui.generated.resources.Res
import app.tandemforactual.ui.generated.resources.retail_orders_field_charge_date
import app.tandemforactual.ui.generated.resources.retail_orders_field_date
import app.tandemforactual.ui.generated.resources.retail_orders_field_item
import app.tandemforactual.ui.generated.resources.retail_orders_field_order_id
import app.tandemforactual.ui.generated.resources.retail_orders_field_payment
import app.tandemforactual.ui.generated.resources.retail_orders_field_price
import app.tandemforactual.ui.generated.resources.retail_orders_field_quantity
import app.tandemforactual.ui.generated.resources.retail_orders_field_total
import app.tandemforactual.ui.generated.resources.retail_orders_mapping_day_first
import app.tandemforactual.ui.generated.resources.retail_orders_mapping_found
import app.tandemforactual.ui.generated.resources.retail_orders_mapping_hint
import app.tandemforactual.ui.generated.resources.retail_orders_mapping_import
import app.tandemforactual.ui.generated.resources.retail_orders_mapping_store
import app.tandemforactual.ui.generated.resources.retail_orders_mapping_store_placeholder
import app.tandemforactual.ui.generated.resources.retail_orders_mapping_title
import com.composables.icons.lucide.FileSpreadsheet
import com.composables.icons.lucide.Lucide
import org.jetbrains.compose.resources.StringResource
import org.jetbrains.compose.resources.pluralStringResource
import org.jetbrains.compose.resources.stringResource

private val fieldLabels: List<Pair<OrderField, StringResource>> =
    listOf(
        OrderField.DATE to Res.string.retail_orders_field_date,
        OrderField.ORDER_ID to Res.string.retail_orders_field_order_id,
        OrderField.ITEM to Res.string.retail_orders_field_item,
        OrderField.PRICE to Res.string.retail_orders_field_price,
        OrderField.QUANTITY to Res.string.retail_orders_field_quantity,
        OrderField.TOTAL to Res.string.retail_orders_field_total,
        OrderField.CHARGE_DATE to Res.string.retail_orders_field_charge_date,
        OrderField.PAYMENT to Res.string.retail_orders_field_payment,
    )

/**
 * Reads another store's order export: the store's name and which column holds each detail, checked against the file
 * as they change. The choice is kept for the store's next file.
 */
@Composable
internal fun OrderMappingSheet(
    file: OrderFile.NeedsMapping?,
    onDismiss: () -> Unit,
    onImport: (OrderColumnMapping, List<RetailOrder>) -> Unit,
) {
    var shown by remember { mutableStateOf<OrderFile.NeedsMapping?>(null) }
    var mapping by remember { mutableStateOf<OrderColumnMapping?>(null) }
    if (file != null && file !== shown) {
        shown = file
        mapping = file.mapping
    }
    TandemTaskSheet(visible = file != null, onDismissRequest = onDismiss, onDismissed = { shown = null }, fullScreen = true) {
        val rows = shown?.rows ?: return@TandemTaskSheet
        val current = mapping ?: return@TandemTaskSheet
        val header = rows.first()
        val columns = remember(header) { header.mapIndexed { index, name -> StatementCsvColumn(index, name) } }
        val orders = remember(rows, current) { if (current.ready) parseMappedOrders(rows, current).orders else emptyList() }
        SheetCard(
            header = {
                TandemModalHeader(
                    stringResource(Res.string.retail_orders_mapping_title),
                    onClose = onDismiss,
                    leadingIcon = Lucide.FileSpreadsheet,
                )
            },
            actions = {
                Text(
                    pluralStringResource(Res.plurals.retail_orders_mapping_found, orders.size, formatInteger(orders.size)),
                    color = tandemPalette.muted,
                    fontSize = TandemTypography.compactBody,
                )
                TandemActionButton(
                    stringResource(Res.string.retail_orders_mapping_import),
                    TandemActionButtonTone.PRIMARY,
                    Modifier.fillMaxWidth(),
                    enabled = orders.isNotEmpty(),
                ) { onImport(current.copy(retailer = current.retailer.trim()), orders) }
            },
        ) {
            OrderMappingFields(current, header, columns) { mapping = it }
        }
    }
}

@Composable
private fun OrderMappingFields(
    current: OrderColumnMapping,
    header: List<String>,
    columns: List<StatementCsvColumn>,
    onChange: (OrderColumnMapping) -> Unit,
) {
    Text(
        stringResource(Res.string.retail_orders_mapping_hint),
        color = tandemPalette.muted,
        fontSize = TandemTypography.compactBody,
    )
    TextFieldCard(
        stringResource(Res.string.retail_orders_mapping_store),
        current.retailer,
        { onChange(current.copy(retailer = it)) },
        TextFieldOptions(placeholder = stringResource(Res.string.retail_orders_mapping_store_placeholder)),
    )
    fieldLabels.forEach { (field, label) ->
        CsvColumnPicker(
            stringResource(label),
            columns,
            current.columns[field]?.let(header::indexOf)?.takeIf { it >= 0 },
            enabled = true,
        ) { index ->
            val chosen = index?.let(header::getOrNull)
            onChange(current.copy(columns = if (chosen == null) current.columns - field else current.columns + (field to chosen)))
        }
    }
    ToggleRow(stringResource(Res.string.retail_orders_mapping_day_first), checked = current.dayFirst) {
        onChange(current.copy(dayFirst = it))
    }
}
