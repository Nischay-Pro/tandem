# Complete feature guide

For anyone using Tandem on Android, iOS, iPadOS, foldables, or tablets. This guide walks through every budgeting, tracking, reporting, and planning feature built into the app.

![Tandem on iPhone and Android showing a budget, recent activity, a spending report, and category insights](../images/screenshots/hero-light.webp)

Tandem is a local-first app for [Actual Budget](https://actualbudget.org). It keeps a complete copy of your budget on this device, runs all budget calculations locally, and syncs directly with your Actual server whenever you are online.

---

## Navigation, modes, and adaptive layouts

### Minimal mode vs. Advanced mode

Tandem adapts its layout density to how you prefer to work. Both modes use the exact same budget and data, and you can switch between them at any time in **Settings** or from the App Menu.

| Mode         | Bottom tabs                                         | Best for                                                                                                                                               |
| ------------ | --------------------------------------------------- | ------------------------------------------------------------------------------------------------------------------------------------------------------ |
| **Minimal**  | `Home`, `Activity`, `Budget`, `Settings`            | Focused, calm day-to-day budgeting with plain-language guidance and fewer distractions. Every feature remains available through Home and the App Menu. |
| **Advanced** | `Home`, `Accounts`, `Activity`, `Budget`, `Reports` | Denser screens with Accounts and Reports always one tap away in the bottom navigation bar.                                                             |

### Customizable Home dashboard

During first-run personalization — or later from **Home → Personalize Home** — you can tailor which sections appear on Home and drag them into your preferred order:

- **Review inbox** — transactions waiting for a category or approval.
- **Spending at a glance** — how this month’s categories are pacing.
- **Safe to spend today** — what’s left this month split over the days to go, the same figure your watch shows.
- **Upcoming bills** — scheduled payments from Actual.
- **Shared bills** — who has paid their share this month.
- **Debt overview** — balances owed across your debt accounts.
- **Savings goals** — progress toward your savings targets.
- **This month** — income, budgeted, and spent totals.
- **Accounts** — balances across your open accounts.
- **Budget** — what is left to budget this month.
- **Recent activity** — your latest transactions.
- **Net worth** — everything you own minus what you owe.

In Minimal mode, your first three active sections lead on Home and the rest sit neatly under **More for you**. A section only appears once it has something to show. You can return to the suggested order or reset personalization in Settings without touching any budget data.

### Searchable App Menu and Pinned features

Tap the menu button in the header to open the **App Menu**:

- **Find a feature**: Type a keyword (such as `Reports`, `bills`, or `retirement`) to jump straight to any screen.
- **Pinned**: Tap **Edit** (or tap the pin icon in search results) to pin the tools you use most to the top of the menu.
- **All features**: Expand the collapsible drawer to browse every remaining feature in one list.

### Balance-after-save toast

Turn on **Balance after saving** in Settings to display a brief confirmation banner whenever you add a transaction. It shows both what is left in the chosen category and the account’s updated balance so you get instant feedback without leaving your current screen.

### Adaptive layouts for foldables, tablets, and iPad

Tandem adjusts automatically to screen size and posture:

- **Phones**: Single-column layouts optimized for one-handed reach and quick entry.
- **Unfolded foldables**: Automatically switches to a two-pane list-detail layout and respects the display hinge and tabletop posture so controls never straddle the fold.
- **Tablets and iPad**: Side-by-side master-detail views across Accounts, Activity, Budget, Reports, and Settings, letting you inspect a transaction or account ledger while keeping the list visible.

![Activity and a transaction side by side on an unfolded foldable](../images/screenshots/foldable-two-pane-light.webp)

_On unfolded foldables and Android tablets, lists and details sit side by side while respecting the hinge._

![Accounts on iPad with an account's balance and recent activity beside the list](../images/screenshots/ipad-accounts-light.webp)

_On iPad, each account shows its balance, quick actions, and recent activity beside the account list._

### Hardware keyboard shortcuts and iPad menu bar

When you connect a hardware keyboard to an iPad, tablet, foldable, or Chromebook, Tandem supports full keyboard navigation and exposes its commands in the **iPad menu bar** (`File`, `Go`, `Help`) and Android’s keyboard shortcuts helper (`Meta + /`):

| Shortcut (`⌘` on iPad, `Ctrl` on Android) | Action                              |
| ----------------------------------------- | ----------------------------------- |
| `⌘/Ctrl + N`                              | New transaction                     |
| `⌘/Ctrl + F`                              | Search activity                     |
| `⌘/Ctrl + R`                              | Sync now                            |
| `⌘/Ctrl + 1` – `5`                        | Switch navigation tabs              |
| `⌘/Ctrl + [` or `Esc`                     | Go back / close form                |
| `⌘/Ctrl + ,`                              | Open Settings                       |
| `⌘/Ctrl + S` or `⌘/Ctrl + Enter`          | Save current form                   |
| `⌘/Ctrl + /` or `?`                       | Show keyboard shortcuts cheat sheet |

On the **Budget grid**, arrow keys move between cells, `Enter` edits a cell, `Esc` cancels, and spreadsheet shortcuts handle copy, paste, fill down, fill right, undo, and redo.

---

## Budgeting (Envelope and Tracking modes)

![Android tablet showing the two-pane monthly budget grid and category details](../images/screenshots/tablet-budget-light.webp)

Tandem supports both budgeting styles available in Actual Budget and calculates every month’s numbers locally on this device.

### Envelope budgeting

In **Envelope** mode, every unit of income is assigned to a category before you spend it:

- **Assigning funds**: Tap any category’s budgeted cell to assign money directly from **Ready to assign** (To budget).
- **Per-category rollover**: Positive balances roll over automatically into next month. You can also toggle overspending rollover per category when tracking reimbursements or intentional carryovers.
- **Move money**: Transfer funds directly between two categories in the same month without returning them to Ready to assign.
- **Hold for next month**: Set aside part or all of Ready to assign so it waits in next month’s budget.
- **Copy last month & bulk grid actions**: Fill an entire month from last month’s budgeted amounts, set categories to last month’s spending, clear budgeted amounts, or apply bulk actions across the budget grid.

### Tracking budgeting

If your Actual budget uses **Tracking** mode, Tandem switches its totals and widgets automatically to focus on income, spending, and **Saved** rather than envelope assignments.

### Category insights, groups, and Goal Templates

- **Category insights**: Open any category to see how this month’s spending is pacing, whether it is on track or overspent, and how it compares against last month.
- **Category groups**: Create, rename, reorder, collapse, or hide category groups and individual categories.
- **Goal Templates and Auto-Assign**: Tandem reads Actual’s `#template` notes on categories and lets you run **Auto-Assign** to fund categories automatically according to your templates, schedules, and priorities.

![A category showing it is over budget and what was spent last month](../images/screenshots/category-insights-light.webp)
<p align="center"><em>Category insights show monthly pacing and a direct comparison with last month’s spending.</em></p>

---

## Accounts, debt, term deposits, and multi-currency

### Account register and organization

- **On-budget, off-budget, and closed accounts**: View all three account groups, open new accounts, close accounts with a zero balance, or reopen closed accounts.
- **Custom account symbols and icons**: Assign custom symbols or icons to accounts (or optionally display linked bank logos under **Settings → Connected services → Show bank logos**). Logos are saved on the device and checked for a new version once a week in the background; turning the setting off deletes them and brings back the built-in icons.
- **Running balance**: Each account register shows the running balance alongside every transaction, plus cleared, uncleared, and working totals.
- **Reconciliation**: Reconcile an account against your bank statement balance with a built-in adjustment option when needed.

### Debt and loan tracking

Track credit cards, mortgages, auto loans, and personal loans with APR, minimum payment, and due-day metadata. Credit cards with a due day and a balance owed can also trigger **Card payments due** reminders.

### Term deposits

Record fixed-term deposits and CDs with principal, interest rate, compounding cadence, and maturity date so you can see projected maturity values and upcoming maturity dates alongside your other accounts.

### Investment holdings

Record what an off-budget investment account holds (ticker or name, units, cost basis and an optional price) to see its market value, gain or loss and mix. Holdings stay in Tandem's encrypted planning details; **Update balance to match** adds the difference as one adjustment in Actual, the way Actual's reconcile updates an asset's value. Prices are entered by hand unless you turn on **Settings → Connected services → Look up investment prices**, which sends only tickers to Yahoo Finance.

### Multi-currency accounts and exchange rates

Manage accounts in different currencies within the same budget:

- Set each account’s currency and view converted totals in your budget’s primary currency.
- Optionally turn on **Settings → Connected services → Fetch exchange rates** to pull daily reference rates from [Frankfurter](https://www.frankfurter.app) (only currency codes and dates are sent, never amounts). You can also point Tandem at your own self-hosted Frankfurter `/v2` server.

---

## Transactions, splits, templates, and on-device receipt OCR

### Adding, editing, and protecting transactions

- **Fast entry**: Add expenses, income, or transfers between accounts with payee autocomplete, category lookup, date picker, cleared toggle, and notes.
- **Split transactions**: Divide a single transaction across multiple categories with a live remaining-amount indicator until the split balances to zero. After scanning a receipt, **Split by item** lists the items Tandem read, lets you send each to a category, spreads tax and discounts across them by price, and saves a standard Actual split.
- **Transaction Templates**: Save recurring or frequent purchases (such as a weekly coffee shop order or a multi-way paycheck split) as one-tap templates so you can log them in seconds.
- **Saved Activity searches**: Filter Activity by payee, category, account, date range, cleared status, or amount, and save frequent searches for one-tap reuse.
- **Reconciled transaction protection**: Tandem warns you before editing or deleting a reconciled transaction so your reconciled balance stays intact.

### On-device receipt OCR scanner

Capture a paper receipt with the camera or share a receipt photo directly into Tandem from another app. Tandem runs bundled on-device machine-learning models (`detect.tflite` and `read.tflite`) to extract the **total amount**, **merchant**, and **date** and prefill a new transaction. With **Keep receipt photos** turned on under **Settings → Receipt photos** (off by default), the photo is kept with the transaction: view, replace or remove it from the transaction's details, or add one to any transaction later. Choose the photo size and colour, how long photos are kept and a storage limit; the oldest photos are deleted first. Tandem stores it encrypted with your planning details, so it travels only through extension sync and Tandem backups and is never sent to Actual, which has no attachments. You can also share an order confirmation or e-receipt, as text, an HTML email, or a PDF, to fill in the merchant, date, total, and items the same way. See [Bank sync, statement imports, and backups](bank-sync-and-imports.md#on-device-receipt-scanning) for details.

### Transaction Review queue

The **Review** queue gathers newly imported, synced, or uncategorized transactions in one place so you can categorize, approve, split, or flag them quickly. You can also turn on **Count on the app icon** under **Settings → Notifications** to show a badge for how many transactions still need a category or approval.

---

## Schedules, rules, and payee management

![Tandem Budget Rules, Upcoming Bills Schedules, Payees, and Bill Calendar screens](../images/screenshots/features/rules-schedules-payees-light.webp)

- **Schedules**: Create, edit, post early, or skip recurring bills and income. Tandem matches incoming transactions to upcoming schedules automatically.
- **Automatic recurring bill discovery**: Tandem scans your transaction history to spot regular payments that do not have a schedule yet and offers to turn them into schedules with one tap.
- **Budget rules**: Open **Settings → Budget rules** to inspect, create, or edit Actual’s rules that automatically rename payees, assign categories, or tag imported transactions.
- **Payee management**: Open **Settings → Manage payees** to rename payees, merge duplicates, set default categories, or clean up unused payees.

---

## Reports, custom dashboards, and insights

![Tandem Monthly Review, Spending Trends, Spending Forecast, and Cash Flow screens](../images/screenshots/features/insights-reports-light.webp)

![Tandem Dashboards, Custom Reports, and Subscriptions screens](../images/screenshots/features/dashboards-subscriptions-light.webp)

![iPad showing Tandem spending and cash flow reports](../images/screenshots/ipad-reports-light.webp)

Tandem includes a full suite of local analytics built directly on your synced budget database:

- **Built-in reports**: Net Worth, Cash Flow, Spending by Category, and Income vs. Expense.
- **Custom Reports builder**: Build and save your own reports with custom date ranges, grouping, filters, and chart types.
- **Custom Dashboards**: Arrange multiple report cards onto personalized dashboards.
- **Formula cards**: Formula cards from Actual’s dashboards (turned on with Actual’s experimental formula mode) show their result in Tandem, worked out on your device from the card’s named queries with `QUERY`, `QUERY_COUNT`, `BALANCE_OF`, `BUDGET_QUERY` and common spreadsheet functions such as `SUM`, `IF` and `ROUND`. A card that uses a function Tandem can’t calculate yet, such as date or finance functions, says which one instead of showing a number. Create and edit formula cards in Actual.
- **Monthly review**: A guided end-of-month recap comparing income, spending, savings rate, and top category changes.
- **Spending trends & Spending forecast**: Track category trends over time and project where this month’s spending is headed based on your current pace.
- **Bill calendar**: A calendar view of every scheduled bill and credit card due date across the month.
- **Subscriptions**: Automatically surfaces recurring subscriptions and their monthly and annual cost, and lists price increases first with the old price and what the rise costs a year. Changes under 2% (such as exchange rates) are ignored.
- **Budget Checkup ("Find things to fix")**: A data-health audit that highlights uncategorized transactions, overspent categories, broken bank links, unused payees, and reconciliation gaps in one checklist.

---

## Financial planning suite

![Tandem What If, Extra Money, Goal Timeline, and Debt Payoff screens](../images/screenshots/features/planning-goals-debt-light.webp)

![Tandem Retirement and Savings, Where You've Lived, Reimbursements, and Shared Bills screens](../images/screenshots/features/retirement-life-light.webp)

Beyond day-to-day budgeting, Tandem includes an integrated planning suite. Planning details are stored locally on this device and can optionally sync end-to-end encrypted across your devices using the [Tandem extension sync service](tandem-extension.md):

- **What-if scenarios**: Model life changes (a raise, a new recurring expense, a lump-sum purchase, or changing savings contributions) and see the impact on your monthly cash flow and goals.
- **Extra money allocator**: Decide where a bonus, tax refund, or windfall goes by prioritizing employer match, high-interest debt, emergency savings, and personal goals.
- **Paycheck planner**: Set how often you’re paid (weekly on the weekday you choose, every two weeks, twice a month on two days you choose, monthly, irregular, or following a pay schedule in Actual; a day a shorter month doesn’t have falls on its last day) and Tandem splits your scheduled bills across paychecks. It shows what each paycheck should set aside, flags months with an extra paycheck, and assigns what the bills before your next payday still need from To budget in one tap.
- **Goal timeline**: Track multiple savings targets with target dates, required monthly contributions, and projected completion dates.
- **Debt payoff planner**: Compare **Debt Snowball** (smallest balance first) vs. **Debt Avalanche** (highest interest rate first) with payoff dates and total interest saved.
- **Retirement & Savings**: Plan across country-aware tax-advantaged accounts — including **401(k)**, **IRA**, **HSA**, and **RRSP** contribution room, employer match and vesting schedules, annual plan limits, and public pensions.
- **Residence & Relocation planner**: Compare living costs, housing, and moving budgets when planning a move.
- **Reimbursements**: Track work or personal expenses you expect to be paid back for, linked directly to your budget transactions.
- **Shared bills**: Split household bills with partners or roommates, tag qualifying transactions automatically, and see who has paid their share each month.
- **Household**: Share a budget with the people you live with. Tandem lists who can open it (from Actual's user directory, on servers that use OpenID sign-in), names each device in change history, and keeps chosen goals and debts private.
- **Who paid what**: Under **Household → Set up people and accounts**, name each person, say whose accounts are whose (or joint), and pick the categories that are shared costs. **Household** then shows this month's spending per person and from joint accounts, and who owes whom to even out shared costs paid from personal accounts. Shares are even by default, or set them as percentages (for example 60/40). This setup is a Tandem-only planning record: it's encrypted, syncs through the Tandem Extension when you use it, and nothing is written to Actual.

---

## Appearance, localization, and notifications

![Tandem Household, Currencies, and Appearance screens](../images/screenshots/features/household-currencies-light.webp)

![Tandem Home, Personalize Home, Budget Checkup, and Change History screens](../images/screenshots/features/budgeting-control-light.webp)

### Themes and accent palettes

Open **Settings → Appearance** to customize how Tandem looks and moves:

- **Theme mode**: Choose **System**, **Light**, **Dark**, or **Pure black** (for OLED screens).
- **8 built-in accent palettes**:
  1. **Tandem violet** (`ACTUAL_PURPLE` — default)
  2. **Clarity green**
  3. **Warm terracotta**
  4. **Lagoon** (teal)
  5. **Cobalt** (blue)
  6. **Orchid** (violet)
  7. **Saffron** (amber)
  8. **Rose**
- **Background and motion**: Choose a subtle background style and reduce motion if preferred.

### In-app language picker

Open **Settings → Language** to follow **Device language** or pick a specific language for Tandem independently of your device’s system language.

### Granular notifications and quiet hours

Open **Settings → Notifications** to choose exactly which alerts you want. In-app banners always appear for items that need attention, even if system notifications are off.

**Settings → Permissions** shows whether notifications, background sync and, for a server on your home network, local network access are allowed on this device, with an **Allow** button for any that aren't.

| Category            | Available alerts                                                                                                                                                                                                                                                                                                                                                                                                                                      |
| ------------------- | ----------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------- |
| **Sync and safety** | **Sync reminders** (background sync failures), **Needs review alerts**, **Rejected edit alerts**, **Changes from other devices** (after a background sync, naming the device as set on Household; Actual records devices, not people), and **Bank sync failures**                                                                                                                                                                                     |
| **Money**           | **Upcoming bills** (1, 3, or 7 days ahead; on iOS, **Break through Focus** sends bills due today as time-sensitive notifications), **Card payments due**, **Overspending alerts**, **Subscription price went up** (once per rise, opens Subscriptions), **New transactions to categorize** (on iOS with a **Categorize** action that opens Review transactions), **Count on the app icon** badge, and **Large transactions** (configurable threshold) |
| **Quiet hours**     | Silence non-urgent notifications during your chosen overnight window                                                                                                                                                                                                                                                                                                                                                                                  |
| **Privacy**         | When **Hide budget amounts** is on, notifications omit amounts automatically. Encrypted budgets also include a **Show details** toggle to keep names and amounts out of alerts.                                                                                                                                                                                                                                                                       |

---

## Related guides

- [Bank sync, statement imports, and backups](bank-sync-and-imports.md)
- [Widgets, Wear OS, and Apple Watch](widgets-and-watches.md)
- [Privacy, security, and server connectivity](security-and-connectivity.md)
- [Use Tandem offline and review conflicts](offline-sync-and-conflicts.md)
- [Automations (Tasker, Shortcuts, and assistants)](automations.md)
- [Syncing planning data with the Tandem extension](tandem-extension.md)
