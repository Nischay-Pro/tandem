# Review queue

![Review transactions showing a purchase that needs a category, with Skip for now and Categorize](../../images/screenshots/pages/page-review-transactions-light.webp)

**Review transactions** shows your uncategorized transactions as a stack of cards, one at a time, so you can give each a category quickly.

## Open it

- Tap the **Review inbox** card on [Home](home.md). It shows the first few transactions waiting.
- Tap a **New transactions to categorize** notification. On iPhone and iPad its **Categorize** action opens the queue. See [Appearance and alerts](appearance.md#granular-notifications-and-quiet-hours).
- Use the **Review transactions** shortcut or link. See [Apple Shortcuts](../automations/apple-shortcuts.md) and [Gemini and Google Assistant](../automations/gemini.md).

On iPhone and iPad, turn on **Count on the app icon** under **Settings → Notifications** to see how many transactions need a category or approval on the app icon.

## What's in the queue

Every transaction in an on-budget account that has no category. As in Actual, that includes a transfer to an off-budget account, since the money leaves the budget. Transfers between budget accounts, and off-budget accounts, never need one, so they aren't included. Each part of a split that has no category appears on its own.

The queue keeps up while it's open: transactions that arrive join the end, and ones categorized elsewhere, such as on another device, drop out. The top says how many are left, or **All done**.

## Categorize a transaction

Each card shows the payee, amount, account, date and notes. Under them is the suggested category, or **Category needed** when Tandem has none.

The suggestion is the category from the payee's default-category rule, or else the category last used with that payee.

- Tap **Use** and the suggested category, or swipe the card right, to give it that category.
- With no suggestion, tap **Categorize** or swipe right to pick one.
- Tap the suggestion, **Other** or **Category needed** to pick another category. **Choose category** lists this month's categories. Type in **Search** to narrow them, as in the [category picker](transactions.md#search-in-pickers).
- Tap **Skip for now**, or swipe left, to move on without a category.
- Tap **Open transaction** to see its details or edit it fully.

After each one, a notice says **Categorized** with the payee and category. Tap undo to put it back at the front of the queue without a category. Undo takes back only the category: an amount, payee, date or note that a sync changed stays. If the transaction is gone or has another category by then, nothing is changed and a notice says so. If saving fails, Tandem says **Couldn't categorize** and puts it back in the queue to try again.

Categorizing works offline. It's saved like any edit and sent on the next sync.

**Choose category** stays with the transaction you opened it for. If that one left the queue meanwhile, nothing is saved and a notice says **1 transaction skipped: changed meanwhile**.

## When you're done

**All caught up** shows when nothing is left. Tap **Revisit** with the number skipped, such as **Revisit 3 skipped**, to go through them again, or **Done** to leave.

While [read-only mode](../security/app-lock.md#lock-editing-read-only-mode) is on, you can look through the queue and skip, but not categorize.
