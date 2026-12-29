package app.tandemforactual.ui.feature.insights

import androidx.compose.ui.graphics.vector.ImageVector
import com.composables.icons.lucide.ArrowDownToLine
import com.composables.icons.lucide.ArrowUpFromLine
import com.composables.icons.lucide.Lucide
import com.composables.icons.lucide.PiggyBank
import com.composables.icons.lucide.TriangleAlert

/** The symbol beside each of the year's money amounts, on the page and the share picture: colour never says it alone. */
internal enum class YearReviewMoneySymbol(
    val icon: ImageVector,
) {
    MONEY_IN(Lucide.ArrowDownToLine),
    SPENT(Lucide.ArrowUpFromLine),
    LEFT(Lucide.PiggyBank),
    OVER(Lucide.TriangleAlert),
}
