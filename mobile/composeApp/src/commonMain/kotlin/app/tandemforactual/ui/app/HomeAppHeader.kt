@file:Suppress("ktlint:standard:function-naming")

package app.tandemforactual.ui.app

import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import app.tandemforactual.ui.core.state.AppRoute
import app.tandemforactual.ui.core.state.LocalInterfaceMode
import app.tandemforactual.ui.design.theme.TandemSpacing

/** Narrower than this, the budget name gets a line of its own under the buttons so long names wrap by whole words. */
private val HOME_TITLE_INLINE_MIN_WIDTH = 600.dp

/** Home's header: the menu button and Home's actions, with the budget name that opens the budget picker. */
@Composable
internal fun HomeAppHeader(
    budgetName: String,
    minHeight: Dp,
    onOpenMenu: (() -> Unit)?,
    onBudget: () -> Unit,
    actions: @Composable () -> Unit,
) {
    BoxWithConstraints(Modifier.fillMaxWidth()) {
        val inline = maxWidth >= HOME_TITLE_INLINE_MIN_WIDTH
        Column(
            Modifier
                .fillMaxWidth()
                .heightIn(min = minHeight)
                .padding(horizontal = TandemSpacing.large, vertical = TandemSpacing.small),
        ) {
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                HeaderMenuButton(AppRoute.HOME, LocalInterfaceMode.current, onOpenMenu)
                if (inline && budgetName.isNotBlank()) {
                    Row(Modifier.weight(1f).padding(end = TandemSpacing.small)) {
                        HeaderTitle(budgetName, choosesBudget = true, beta = false, onBudget = onBudget)
                    }
                } else {
                    Spacer(Modifier.weight(1f))
                }
                actions()
            }
            if (!inline && budgetName.isNotBlank()) {
                HeaderTitle(budgetName, choosesBudget = true, beta = false, onBudget = onBudget)
            }
        }
    }
}
