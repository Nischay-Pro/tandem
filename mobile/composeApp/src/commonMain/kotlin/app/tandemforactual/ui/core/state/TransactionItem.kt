@file:Suppress("ktlint:standard:function-naming")

package app.tandemforactual.ui.core.state
import androidx.compose.ui.graphics.vector.ImageVector
import app.tandemforactual.data.store.BudgetDisplaySettings
import org.jetbrains.compose.resources.DrawableResource

internal data class TransactionItem(
    val payee: String,
    val category: String,
    val dateLabel: String,
    val amountMinorUnits: Long,
    val icon: String,
    val categoryIcon: ImageVector? = null,
    val merchantIcon: DrawableResource? = null,
    val account: String = "Checking",
    val accountId: String? = null,
    val recordId: String? = null,
    val notes: String = "",
    val displaySettings: BudgetDisplaySettings? = null,
    val dateIso: String = "",
    val payeeId: String? = null,
    val categoryId: String? = null,
    val cleared: Boolean? = null,
    val reconciled: Boolean? = null,
    val approved: Boolean? = null,
    val matched: Boolean? = null,
    val isTransfer: Boolean = false,
    val isSplitParent: Boolean = false,
    val isPendingSplit: Boolean = false,
    /** Whether Actual gives it a category; a transfer to an off-budget account has one. */
    val takesCategory: Boolean = !isTransfer,
    /** The transaction a change of this one was shown with, which the other side of a waiting transfer follows. */
    val transferOwnerId: String? = null,
    /** The post of a bill that creates this transaction while it waits to be sent. */
    val postedByOperationId: String? = null,
)

/**
 * Transactions still waiting for a category: not transfers between budget accounts, and not split parents, whose lines
 * carry the categories.
 */
internal fun List<TransactionItem>.uncategorized() =
    filter { it.categoryId == null && it.takesCategory && !it.isSplitParent && !it.isPendingSplit }

/** Whether the row at [index] opens a new day, so a short list shows each date heading once. */
internal fun List<TransactionItem>.startsDateGroup(index: Int): Boolean = index == 0 || this[index - 1].dateLabel != this[index].dateLabel
