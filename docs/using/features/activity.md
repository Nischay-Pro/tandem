# Activity

![Activity list of recent transactions grouped by day, with search and sort](../../images/screenshots/pages/page-activity-light.webp)

The **Activity** tab lists every transaction in your budget. Search it, filter it, sort it, and change many transactions at once.

## The Activity list

- Transactions are grouped under date headers. The account name shows when the list has more than one account.
- Each part of a split shows as its own row. Tapping one opens the whole transaction, as in Actual.
- A transaction in an off-budget account shows no category, as in Actual.
- A row shows its sync status, such as **Waiting** or **Unconfirmed**, until Actual has it. See [Sync status names](../sync-status.md). A receipt icon means it has a receipt photo.
- When changes are waiting, a card at the top says how many. A bill posted offline counts as one, and the transactions it adds are listed and marked as waiting. Tap it to see them. If any need review, it says so and opens [Sync Center](../sync-center.md).
- Pull down to sync. More transactions load as you scroll. If loading fails, tap **Retry**.
- Tap a transaction to open its [details](transactions.md#transaction-details).
- Swipe a transaction to delete it. Deleting one part of a split keeps the other parts and leaves its amount to assign, as in Actual. Deleting the last part leaves one transaction without a category. You can undo from the notice, before or after the budget syncs. If the delete is still being sent, Undo waits for it, or says it is still sending and stays so you can tap it again. If Undo fails, the notice stays too. A reconciled one asks **Delete a reconciled transaction?** first.
- With a mouse, right-click a row for **Open**, **Select** and **Delete**.

With no budget open, the tab says **Choose a budget**.

## Sort

Tap **Sort** above the list and choose **Newest first**, **Oldest first**, **Highest amount**, **Lowest amount** or **Payee A–Z**. Amount sorts compare size only, so spending and income mix. Ties are listed newest first. Only **Newest first** and **Oldest first** group rows under date headers. The other orders show each row's date before its category. Any order other than **Newest first** loads all your transactions first. The list and search results start at the top of the new order, so **Oldest first** opens on your earliest transaction.

## Search transactions

Tap **Search transactions** at the top of Activity, or use the [keyboard shortcut](navigation.md#hardware-keyboard-shortcuts-and-ipad-menu-bar). Type in **Payee, account, category or amount**. The keyboard opens only for a new, empty search. A search opened with a filter, such as from a payee, tag or category, shows its results without it, and so does a search you come back to.

Plain text finds transactions whose payee, account, category, notes or date contains it. Capitals and accents don't count, as in Actual, so `cafe` finds "Café" and `strasse` finds "Straße". A typed amount, such as `12.50`, also finds transactions of that size, spending or income. Tandem reads the amount in your budget's number format and ignores currency symbols. A split is also found by its own note and total, as in Actual. It shows as one row marked **Split** when none of its parts match.

### Dates

Type a date to find transactions on it, for example:

- `2026-03-15`, `3/15/2026`, `15.03.2026` or `March 15, 2026` for one day. With dots, the day comes first. With slashes, the month comes first when that's a real date.
- `March 2026` or `3/2026` for a month.
- `March` for March in any year, or `March 15` or `3/15` for that day in any year.
- A range: `Jan 2026 to Mar 2026`, `2026-01-01..2026-01-31`, `between March 1 and March 15, 2026`. A range without years, such as `Nov to Feb`, crosses the new year.

Start with `date:` to match dates only, not text.

### Tags

Type `tag:` and a name, such as `tag:vacation`, to find transactions with exactly that [tag](tags.md) in their notes, with the same capitals, as Actual's tag filter does. Typing `#` and a name finds notes that contain that text, and **Suggestions** lists your tags whose letters appear in that order, best match first.

### Suggestions

While you type, **Suggestions** offers more exact searches. Tap one to add it as a filter:

- **Anything contains**, **Payee contains** and **Notes contain** your text, without regard to capitals or accents.
- **Account is**, **Category is**, **Category group is**, **Payee is** and **Tag** for names that match your text, as in Actual's pickers: categories, payees and tags match your letters in order, best match first, and accounts and groups hold your text. Accents don't count. See [Search in pickers](transactions.md#search-in-pickers). **Category group is** finds transactions in any category of that group, including the parts of split transactions. **Category is Uncategorized** finds only transactions that still need a category. Transfers between your budget accounts and starting balances aren't included.
- **Date is** for matching dates and months.
- For an amount: **Spending is**, **Spending at least**, **Spending at most**, **Income is**, **Income at least** and **Income at most**.
- For a status word: `cleared`, `uncleared`, `reconciled`, `unreconciled`, `approved`, `unapproved`, `matched`, `unmatched`, `transfer`, `receipt` or `no receipt`.

## Filters

Filters show as chips under the search field. Tap a chip to remove it. A transaction must match every filter and the text. Only one date filter applies at a time. Picking another date replaces it.

Before you type, **Quick filters** offers the three most recent months, **Cleared** and **Uncleared**, **Reconciled** and **Unreconciled**, **Approved** and **Unapproved**, **Matched** and **Unmatched**, **Has receipt** and **No receipt**, **Transfer**, and your tags. Only filters your transactions can use are shown, up to eight. Tap one to turn it on. It moves to the active filters above the list, where its cross turns it off.

Reports can open Activity with filters of their own: **Category group**, **Any of** for several payees, categories, groups or accounts, and the **Income** or **Spending** total. Both count as the reports do, in budget accounts only. **Income** is money in income categories plus uncategorized deposits, never starting balances. **Spending** is every transaction in your other categories, refunds included. Categorized transfers to off-budget accounts and hidden categories count unless you turn them off in [What counts in totals](settings.md#what-counts-in-totals). Transfers between budget accounts are in neither. See [Money flow](reports.md#money-flow). A custom report's donut can also add **Category is not** and **Account is not**, which leave out the categories or accounts the report hides and keep transactions without one, and **Tag** for an exact set of tags, which keeps transactions that use those tags and none of the report's others. Tags match with the same capitals. See [Custom reports](reports.md#custom-reports).

The header shows **Results** and how many match, or **All transactions** with no search. Each part of a split counts as one, as in Actual, so with no search the count matches **Transactions** under [Local data and storage](settings.md#local-data-and-storage). When nothing matches, it says **No matching transactions**.

## Saved searches

1. Search or add filters.
2. Tap **Save search**.
3. Enter a **Name** (up to 80 characters). It starts as your text or your filters.
4. Tap **Save**.

Saved searches appear as cards at the top of **Search transactions**, with their text, unless the name already says it, and how many filters they have. Tap one to run it again. Tap its cross to delete it (you can undo). Saving with an existing name replaces that search. While you type in a low window, such as a phone held sideways, the saved searches and active filters make room for the results; the number of active filters stays beside the search field. If too little height is left, the results move beside the search field. The payee and category pickers, choice sheets with a search field and Settings search make room in the same way. In a list where you pick several, **Done** stands beside the search while you type and applies your picks.

Saved searches belong to the budget and are kept with your encrypted planning details, so they reach your other devices through [extension sync](../tandem-extension.md). They aren't sent to Actual.

## Running balance

When you open an account's transactions, the search has that account as its only filter. With **Newest first** and no text, each row also shows the account's balance after that transaction. As in Actual, the balance already counts future-dated transactions, so the newest row shows the account's balance, with changes still waiting to sync, such as a bill posted offline, already in it. The account's scheduled transactions show above the list. See [Accounts](accounts.md#account-register-and-organization).

## Select transactions

Long-press a transaction to start selecting, then tap others. The header shows the total of what you've selected, and **Add transaction** hides while you select. The bar at the bottom says how many are selected, such as **2 selected**, with a cross to **Cancel selection**. Back also ends the selection and stays on the page. The bar has:

- **Select all**, or **Deselect all**. On the Activity tab this loads and selects every transaction. In search it selects the results.
- The pencil to edit the selection.
- The bin to delete it. Picking a split, or every part it has left along with another transaction or part, deletes the whole split. Tandem asks first, with how many you picked and how many are reconciled. Tap **Delete**, or **Keep them**. You can undo until the budget syncs.

With a mouse, right-click a selected row for **Edit selected** and **Delete selected**.

Selecting isn't possible while [read-only mode](../security/app-lock.md#lock-editing-read-only-mode) is on.

## Change many at once

Tap the pencil. The menu shows the **Selected total**, then:

- **Set category**: pick a category, or **No category**. Search matches as in the [category picker](transactions.md#search-in-pickers), group names included. Off-budget transactions and transfers between budget accounts keep theirs.
- **Set payee**: pick a payee, or **No payee**.
- **Move to account**: pick an open account. Off-budget accounts come last and say **Off budget**. Moved transactions are no longer reconciled. A split moves whole. Moving to an off-budget account clears the category.
- **Mark cleared** when any is uncleared, otherwise **Mark uncleared**. Reconciled transactions stay cleared.
- **Add tag**: pick a tag, or type a new one and tap **Add** with its name.
- **Remove tag**: pick one of the tags in the selected notes. It's greyed out with **No tags in these notes** when there are none.
- **Link to schedule**: pick a schedule, or **No schedule** to unlink them. As in Actual, search finds schedules whose name, payee, account or amount holds your text, such as `rent` or `1,200`.
- **Duplicate**: copies each one with the same date and details. A copy is never cleared or reconciled, as in Actual. A split is copied whole, and a transfer once.
- **Merge**: for exactly two transactions with the same amount, neither split. The bank-synced one is kept, then a file-imported one, otherwise the first. It takes the other's payee, category and notes where it has none, and is cleared or reconciled if either was. The other is deleted. Sync both first if either has a change waiting.
- **Delete**.

If any selected transaction is reconciled, **Change reconciled transactions?** asks first. Tap **Continue**. Marking cleared or uncleared doesn't ask.

After a change, a notice says what happened, and how many were left unchanged if any, with undo. If some changes already synced, undo them from [Change history](change-history.md).
