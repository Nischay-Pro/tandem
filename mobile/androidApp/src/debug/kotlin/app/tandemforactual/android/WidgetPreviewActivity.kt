package app.tandemforactual.android

import android.app.Activity
import android.content.Context
import android.content.res.Configuration
import android.os.Bundle
import android.util.SizeF
import android.view.Gravity
import android.view.View
import android.widget.FrameLayout
import android.widget.LinearLayout
import android.widget.RemoteViews
import app.tandemforactual.data.store.AccountBalancesWidgetSummary
import app.tandemforactual.data.store.BudgetDisplaySettings
import app.tandemforactual.data.store.BudgetWidgetSummary
import app.tandemforactual.data.store.CategoryWidgetSummary
import app.tandemforactual.data.store.DueSchedule
import app.tandemforactual.data.store.MonthlySpendingWidgetSummary
import app.tandemforactual.data.store.NetWorthWidgetSummary
import app.tandemforactual.data.store.SpendingCategory
import app.tandemforactual.data.store.UpcomingBillsWidgetSummary
import app.tandemforactual.data.store.WidgetAccountBalance
import app.tandemforactual.data.store.WidgetCategory
import java.time.LocalDate

/** Debug builds only: draws the home-screen widgets with demo amounts so the screenshot workflow can capture them. */
class WidgetPreviewActivity : Activity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val board =
            LinearLayout(this).apply {
                orientation = LinearLayout.VERTICAL
                gravity = Gravity.CENTER
                setBackgroundResource(R.drawable.widget_preview_backdrop)
            }
        when (intent.getStringExtra(EXTRA_PAGE)) {
            "more" -> more(board)
            "cover" -> cover(board)
            "long" -> long(board)
            else -> home(board)
        }
        setContentView(board)
    }

    private fun home(board: LinearLayout) {
        board.addView(
            row(
                widget(widthDp = 200, heightDp = 120) { budgetViews(this, budget, BudgetWidgetSize.SMALL) },
                widget(widthDp = 96, heightDp = 96) { QuickAddWidget.quickAddViews(this, 0) },
            ),
        )
        board.addView(widget(widthDp = 340, heightDp = 120) { budgetViews(this, budget, BudgetWidgetSize.MEDIUM) })
        board.addView(widget(widthDp = 340, heightDp = 220) { budgetViews(this, budget, BudgetWidgetSize.LARGE) })
        board.addView(
            row(
                widget(widthDp = 120, heightDp = 120) { categoryViews(this, 0, categories, it) },
                widget(widthDp = 204, heightDp = 200) { categoryViews(this, 0, categories, it) },
            ),
        )
    }

    private fun more(board: LinearLayout) {
        board.addView(widget(widthDp = 340, heightDp = 120) { netWorthViews(this, netWorth, it) })
        board.addView(widget(widthDp = 340, heightDp = 160) { accountBalancesViews(this, 0, accounts, it) })
        board.addView(widget(widthDp = 340, heightDp = 210) { upcomingBillsViews(this, bills, it) })
        board.addView(widget(widthDp = 340, heightDp = 220) { monthlySpendingViews(this, spending, it) })
    }

    private fun cover(board: LinearLayout) {
        board.addView(widget(widthDp = 352, heightDp = 339) { budgetViews(this, budget, BudgetWidgetSize.LARGE) })
        board.addView(widget(widthDp = 352, heightDp = 339) { categoryViews(this, 0, categories, it) })
    }

    /** Not on the docs pages: long names and amounts, some at a large font size, to check nothing is cut. */
    private fun long(board: LinearLayout) {
        val large = createConfigurationContext(Configuration(resources.configuration).apply { fontScale = LARGE_FONT })
        val huge = -123_456_789L
        val oneCategory = categories.copy(categories = listOf(WidgetCategory("rent", "Rent and household bills", "Bills", huge)))
        val longAccounts =
            accounts.copy(
                accounts =
                    listOf(
                        WidgetAccountBalance("checking", "Joint everyday checking account", 1_234_567),
                        WidgetAccountBalance("loan", "Mortgage", huge),
                    ),
            )
        val bigBudget = budget.copy(readyToAssignMinor = huge, spentMinor = 98_765_432)
        board.addView(
            row(
                widget(widthDp = 110, heightDp = 110) { categoryViews(this, 0, oneCategory, it) },
                widget(widthDp = 120, heightDp = 120, context = large) { categoryViews(large, 0, oneCategory, it) },
                widget(widthDp = 110, heightDp = 180) { accountBalancesViews(this, 0, longAccounts, it) },
            ),
        )
        board.addView(
            row(
                widget(widthDp = 180, heightDp = 120) { budgetViews(this, bigBudget, BudgetWidgetSize.SMALL) },
                widget(widthDp = 180, heightDp = 110, context = large) { netWorthViews(large, netWorth.copy(netWorthMinor = huge), it) },
            ),
        )
        board.addView(widget(widthDp = 250, heightDp = 120) { budgetViews(this, bigBudget, BudgetWidgetSize.MEDIUM) })
        board.addView(
            row(
                widget(widthDp = 180, heightDp = 110, context = large) { accountBalancesViews(large, 0, longAccounts, it) },
                widget(widthDp = 180, heightDp = 180, context = large) {
                    monthlySpendingViews(large, spending.copy(spentMinor = huge), it)
                },
            ),
        )
    }

    private fun widget(
        widthDp: Int,
        heightDp: Int,
        context: Context = this,
        views: (SizeF) -> RemoteViews,
    ): View {
        val host = FrameLayout(this)
        host.addView(views(SizeF(widthDp.toFloat(), heightDp.toFloat())).apply(context, host))
        host.layoutParams = LinearLayout.LayoutParams(dp(widthDp), dp(heightDp)).apply { setMargins(dp(GAP), dp(GAP), dp(GAP), dp(GAP)) }
        return host
    }

    private fun row(vararg cells: View): View =
        LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER
            cells.forEach { addView(it) }
        }

    private fun dp(value: Int): Int = (value * resources.displayMetrics.density).toInt()

    private val dollars = BudgetDisplaySettings("USD", "$", 2, "comma-dot", false, "before", false)
    private val today = LocalDate.now()

    private val budget = BudgetWidgetSummary("Demo household", 84_265, 241_830, amountsHidden = false, displaySettings = dollars)

    private val categories =
        CategoryWidgetSummary(
            "Demo household",
            listOf(
                WidgetCategory("groceries", "Groceries", "Everyday", 18_170),
                WidgetCategory("dining", "Dining out", "Everyday", -2_450),
                WidgetCategory("fuel", "Fuel", "Transport", 8_400),
                WidgetCategory("fun", "Fun money", "Everyday", 6_500),
                WidgetCategory("phone", "Phone", "Bills", 4_500),
                WidgetCategory("coffee", "Coffee", "Everyday", 1_850),
            ),
            amountsHidden = false,
            displaySettings = dollars,
        )

    private val netWorth =
        NetWorthWidgetSummary("Demo household", 4_812_640, 5_236_040, 423_400, amountsHidden = false, displaySettings = dollars)

    private val accounts =
        AccountBalancesWidgetSummary(
            "Demo household",
            listOf(
                WidgetAccountBalance("checking", "Everyday checking", 384_215),
                WidgetAccountBalance("savings", "Emergency fund", 1_250_000),
                WidgetAccountBalance("card", "Rewards credit card", -42_340),
            ),
            amountsHidden = false,
            displaySettings = dollars,
        )

    private val bills =
        UpcomingBillsWidgetSummary(
            "Demo household",
            listOf(
                bill("internet", "Internet", 2, -6_000),
                bill("phone", "Phone", 5, -4_500),
                bill("streaming", "Streaming", 8, -1_599),
                bill("rent", "Rent", 12, -165_000),
            ),
            amountsHidden = false,
            displaySettings = dollars,
        )

    private val spending =
        MonthlySpendingWidgetSummary(
            "Demo household",
            241_830,
            263_410,
            listOf(SpendingCategory("Rent", 165_000), SpendingCategory("Groceries", 41_830), SpendingCategory("Dining out", 22_450)),
            amountsHidden = false,
            displaySettings = dollars,
        )

    private fun bill(
        id: String,
        name: String,
        inDays: Long,
        amountMinor: Long,
    ): DueSchedule {
        val date = today.plusDays(inDays).toString()
        return DueSchedule("$id:$date", id, name, date, amountMinor)
    }

    private companion object {
        const val EXTRA_PAGE = "page"
        const val GAP = 8
        const val LARGE_FONT = 1.3f
    }
}
