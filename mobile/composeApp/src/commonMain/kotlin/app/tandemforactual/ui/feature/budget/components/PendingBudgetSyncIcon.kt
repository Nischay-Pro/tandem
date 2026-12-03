@file:Suppress("ktlint:standard:function-naming")

package app.tandemforactual.ui.feature.budget.components

import androidx.compose.foundation.layout.size
import androidx.compose.material.Icon
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import app.tandemforactual.ui.design.theme.TandemIconSize
import app.tandemforactual.ui.design.theme.tandemPalette
import app.tandemforactual.ui.generated.resources.Res
import app.tandemforactual.ui.generated.resources.budget_waiting_to_sync
import com.composables.icons.lucide.CloudSync
import com.composables.icons.lucide.Lucide
import org.jetbrains.compose.resources.stringResource

/** Cloud icon marking a budget amount that is still waiting to sync. */
@Composable
internal fun PendingBudgetSyncIcon() {
    Icon(
        imageVector = Lucide.CloudSync,
        contentDescription = stringResource(Res.string.budget_waiting_to_sync),
        modifier = Modifier.size(TandemIconSize.medium),
        tint = tandemPalette.accent,
    )
}
