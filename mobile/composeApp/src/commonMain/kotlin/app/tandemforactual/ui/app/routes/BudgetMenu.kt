package app.tandemforactual.ui.app.routes

import androidx.compose.ui.graphics.vector.ImageVector
import app.tandemforactual.ui.app.AppMenuItem
import app.tandemforactual.ui.app.MenuContext
import app.tandemforactual.ui.app.MenuEntry
import app.tandemforactual.ui.core.format.uiText
import app.tandemforactual.ui.core.state.BudgetSheetRequest
import app.tandemforactual.ui.generated.resources.Res
import app.tandemforactual.ui.generated.resources.budget_auto_assign
import app.tandemforactual.ui.generated.resources.budget_copy_last_month
import app.tandemforactual.ui.generated.resources.budget_hold_next_month
import app.tandemforactual.ui.generated.resources.budget_plan_templates
import app.tandemforactual.ui.generated.resources.menu_search_keywords_auto_assign
import app.tandemforactual.ui.generated.resources.menu_search_keywords_copy_last_month
import app.tandemforactual.ui.generated.resources.menu_search_keywords_hold
import app.tandemforactual.ui.generated.resources.menu_search_keywords_templates
import com.composables.icons.lucide.CalendarClock
import com.composables.icons.lucide.Copy
import com.composables.icons.lucide.Lucide
import com.composables.icons.lucide.NotepadText
import com.composables.icons.lucide.WandSparkles
import org.jetbrains.compose.resources.StringResource

/** The Budget tab's tools, which Find a feature turns up by name and by what they do. */
internal val budgetMenu: List<MenuEntry> =
    listOf(
        MenuEntry(61) { ctx ->
            ctx.budgetTool(
                BudgetSheetRequest.TEMPLATES,
                Lucide.NotepadText,
                Res.string.budget_plan_templates,
                Res.string.menu_search_keywords_templates,
            )
        },
        MenuEntry(62) { ctx ->
            ctx.budgetTool(
                BudgetSheetRequest.COPY_LAST_MONTH,
                Lucide.Copy,
                Res.string.budget_copy_last_month,
                Res.string.menu_search_keywords_copy_last_month,
            )
        },
        MenuEntry(63) { ctx ->
            ctx
                .budgetTool(
                    BudgetSheetRequest.AUTO_ASSIGN,
                    Lucide.WandSparkles,
                    Res.string.budget_auto_assign,
                    Res.string.menu_search_keywords_auto_assign,
                ).takeUnless { ctx.tracking }
        },
        MenuEntry(64) { ctx ->
            ctx
                .budgetTool(
                    BudgetSheetRequest.HOLD,
                    Lucide.CalendarClock,
                    Res.string.budget_hold_next_month,
                    Res.string.menu_search_keywords_hold,
                ).takeUnless { ctx.tracking }
        },
    )

private fun MenuContext.budgetTool(
    request: BudgetSheetRequest,
    icon: ImageVector,
    label: StringResource,
    words: StringResource,
): AppMenuItem? = if (readOnly) null else AppMenuItem(icon, uiText(label), searchWords = uiText(words)) { openBudgetSheet(request) }
