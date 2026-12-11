@file:Suppress("ktlint:standard:function-naming")

package app.tandemforactual.ui.core.ui

import androidx.compose.foundation.layout.Box
import androidx.compose.material.DropdownMenu
import androidx.compose.material.DropdownMenuItem
import androidx.compose.material.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import app.tandemforactual.ui.core.importing.StatementCsvColumn
import app.tandemforactual.ui.design.rows.ListRow
import app.tandemforactual.ui.design.rows.ListRowOptions
import app.tandemforactual.ui.design.rows.RowLeading
import app.tandemforactual.ui.design.theme.TandemTypography
import app.tandemforactual.ui.design.theme.tandemPalette
import app.tandemforactual.ui.generated.resources.Res
import app.tandemforactual.ui.generated.resources.accounts_import_choose_column
import app.tandemforactual.ui.generated.resources.accounts_import_not_used
import org.jetbrains.compose.resources.stringResource

/** A row naming what a CSV column is for and which column holds it, picked from a menu of the file's columns. */
@Composable
internal fun CsvColumnPicker(
    title: String,
    columns: List<StatementCsvColumn>,
    selectedIndex: Int?,
    enabled: Boolean,
    modifier: Modifier = Modifier,
    onSelect: (Int?) -> Unit,
) {
    var expanded by remember(title, columns) { mutableStateOf(false) }
    Box(modifier) {
        ListRow(
            title,
            trailing = columns.firstOrNull { it.index == selectedIndex }?.name ?: stringResource(Res.string.accounts_import_choose_column),
            leading = RowLeading.None,
            options =
                ListRowOptions(dense = true),
            onClick = if (enabled) ({ expanded = true }) else null,
        )
        DropdownMenu(expanded = expanded, onDismissRequest = { expanded = false }) {
            DropdownMenuItem(onClick = {
                expanded = false
                onSelect(null)
            }) {
                Text(
                    stringResource(Res.string.accounts_import_not_used),
                    color = tandemPalette.text,
                    fontSize = TandemTypography.compactBody,
                )
            }
            columns.forEach { column ->
                DropdownMenuItem(onClick = {
                    expanded = false
                    onSelect(column.index)
                }) {
                    Text(column.name, color = tandemPalette.text, fontSize = TandemTypography.compactBody)
                }
            }
        }
    }
}
