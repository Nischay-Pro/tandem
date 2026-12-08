# Budgeting

![Android tablet showing the two-pane monthly budget grid and category details](../../images/screenshots/tablet-budget-light.webp)

Tandem supports both budgeting styles available in Actual Budget and calculates every month’s numbers locally on this device.

## Envelope budgeting

In **Envelope** mode, every unit of income is assigned to a category before you spend it:

- **Assigning funds**: Tap any category’s budgeted cell to assign money directly from **Ready to assign** (To budget).
- **Per-category rollover**: Positive balances roll over automatically into next month. You can also toggle overspending rollover per category when tracking reimbursements or intentional carryovers.
- **Move money**: Transfer funds directly between two categories in the same month without returning them to Ready to assign.
- **Hold for next month**: Set aside part or all of Ready to assign so it waits in next month’s budget.
- **Copy last month & bulk grid actions**: Fill an entire month from last month’s budgeted amounts, set categories to last month’s spending, clear budgeted amounts, or apply bulk actions across the budget grid.

## Tracking budgeting

If your Actual budget uses **Tracking** mode, Tandem switches its totals and widgets automatically to focus on income, spending, and **Saved** rather than envelope assignments.

To switch a budget between the two, open **Settings → Budget preferences → Budget type**. See [Settings reference](settings.md#budget-preferences).

## Category insights, groups, and Goal Templates

- **Category insights**: Open any category to see how this month’s spending is pacing, whether it is on track or overspent, and how it compares against last month.
- **Category groups**: Create, rename, reorder, collapse, or hide category groups and individual categories.
- **Goal Templates and Auto-Assign**: Tandem reads Actual’s `#template` notes on categories and lets you run **Auto-Assign** to fund categories automatically according to your templates, schedules, and priorities.
- **Pinned categories**: Tap **Pin** on a category's page. Pinned categories show in a **Pinned** section at the top of Budget. The watch shows them too, unless you pick its categories under **Settings → Watch**.
- **Category icons**: Tandem picks an icon from the category's name. To choose your own, tap the icon on the category's page, or use **Icon** in **Edit category**. Pick **Automatic** to go back.

![A category showing it is over budget and what was spent last month](../../images/screenshots/category-insights-light.webp)

<p align="center"><em>Category insights show monthly pacing and a direct comparison with last month’s spending.</em></p>

## Goal templates

Add a template from a category's page in Budget:

1. Under **Templates**, tap **Add**.
2. Pick a type and fill in its fields. Tandem shows the line it adds to the note.
3. Tap **Add**. The template is written into the category's note in Actual's `#template` format, so Actual reads it too.

| Type                  | What it budgets                                                                               |
| --------------------- | --------------------------------------------------------------------------------------------- |
| **Fixed amount**      | The same amount **Each month**, optionally **Up to** a limit.                                 |
| **Save by a date**    | Enough each month to reach a **Target** by a month, optionally **Repeat every year**.         |
| **Percent of income** | A **Percent** of all income, one income category or available funds, optionally last month's. |
| **Average spending**  | What you spent on average over recent months, optionally adjusted by a percentage.            |
| **Schedule**          | Enough to cover a named schedule, or its full amount when it's due.                           |
| **Up to a cap**       | Tops the category up to a cap a day, week or month, optionally keeping any extra.             |
| **Remainder**         | A share of what's left after other templates, by **Weight**.                                  |
| **Balance goal**      | Sets a **Balance to reach** as the category's goal.                                           |

Most types take an optional **Priority**: lower numbers are funded first.

The category's page shows whether it's on track or underfunded. Tap **Apply to** and the month to budget this category from its templates, or use **Auto-assign** to share out what's left to budget. To remove a template, tap the remove button next to it.

## Budget view options

Tap the menu button in the Budget header to change how the budget looks. Your choices are saved on this device.

- **Category amounts**: **Rows** shows each category as a compact row. **Cards** shows each one as a card with a progress bar.
- **Show**:
  - **Fully spent categories**: turn off to hide categories whose money is all spent.
  - **Status colours**: show overspent categories in red.
  - **Group totals**: show each group's totals in its header.
- **Expand all** or **Collapse all**: open or close every category group.
- **Hide amounts**: see [Privacy mode](../security/privacy-mode.md).
- **Switch budget** and **Lock budget**: see [Connect to your budget](../install/connect.md#switch-budgets) and [App lock](../security/app-lock.md#lock-budget).

For tighter rows, choose **Compact** under **Settings → Appearance → Budget layout**.
