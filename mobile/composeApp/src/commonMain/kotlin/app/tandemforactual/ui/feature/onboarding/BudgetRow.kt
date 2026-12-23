@file:Suppress("ktlint:standard:function-naming")

package app.tandemforactual.ui.feature.onboarding

import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import app.tandemforactual.api.client.BudgetCatalogItem
import app.tandemforactual.ui.core.session.BudgetCopyState
import app.tandemforactual.ui.design.rows.ListRow
import app.tandemforactual.ui.design.rows.ListRowOptions
import app.tandemforactual.ui.design.rows.RowBadge
import app.tandemforactual.ui.design.rows.RowLeading
import app.tandemforactual.ui.design.theme.tandemPalette
import app.tandemforactual.ui.generated.resources.Res
import app.tandemforactual.ui.generated.resources.budget_row_not_downloaded
import app.tandemforactual.ui.generated.resources.setup_budget_current
import app.tandemforactual.ui.generated.resources.setup_encrypted
import com.composables.icons.lucide.Download
import com.composables.icons.lucide.LockKeyhole
import com.composables.icons.lucide.Lucide
import com.composables.icons.lucide.WalletCards
import org.jetbrains.compose.resources.stringResource

/**
 * A budget in any list: its name, then the one thing most worth knowing, with a lock for an encrypted one, a dot while
 * something isn't in Actual yet, and in the same place at the end what tapping does. Where one is chosen before going
 * on, [chosen] says whether it's this one.
 */
@Composable
internal fun BudgetRow(
    budget: BudgetCatalogItem,
    states: BudgetRowStates,
    current: Boolean = false,
    opening: Boolean = false,
    busy: Boolean = false,
    chosen: Boolean? = null,
    onClick: () -> Unit,
) {
    val copy = states.of(budget)
    val detail = states.detail(budget)
    val spoken = budgetDescription(budget, copy, current, detail)
    val palette = tandemPalette
    ListRow(
        budget.name,
        detail ?: HELD_LINE.takeIf { copy == null },
        if (current) stringResource(Res.string.setup_budget_current) else null,
        leading = RowLeading.Icon(if (budget.isEncrypted) Lucide.LockKeyhole else Lucide.WalletCards, meaningful = true),
        options =
            ListRowOptions(
                trailingColor = palette.accent,
                muted = busy || states.cannotOpen(budget),
                badge = detail?.takeIf { copy?.hasUnsent == true }?.let { RowBadge(null, palette.attention, it, dot = true) },
                openIcon = Lucide.Download.takeIf { copy?.downloaded == false },
                opening = opening,
                choice = chosen,
            ),
        modifier = Modifier.semantics { contentDescription = spoken },
        onClick = onClick,
    )
}

/** A blank line that keeps a row its height until what its copy holds is known. */
private const val HELD_LINE = "\u00A0"

/** Everything the row's icons say too: the name, its state, then where or when it synced. */
@Composable
private fun budgetDescription(
    budget: BudgetCatalogItem,
    copy: BudgetCopyState?,
    current: Boolean,
    detail: String?,
): String {
    val notDownloaded = stringResource(Res.string.budget_row_not_downloaded).takeIf { copy?.downloaded == false }
    return listOfNotNull(
        budget.name,
        stringResource(Res.string.setup_budget_current).takeIf { current },
        stringResource(Res.string.setup_encrypted).takeIf { budget.isEncrypted },
        notDownloaded,
        detail.takeIf { it != notDownloaded },
    ).joinToString(", ")
}
