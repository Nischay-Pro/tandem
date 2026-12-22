# Budget checkup

![Budget checkup with uncategorized, uncleared and unreconciled findings](../../images/screenshots/pages/page-budget-checkup-light.webp)

Budget checkup looks through the open budget for bookkeeping problems worth a look, such as uncategorized transactions, possible duplicates and rules that don't work. Checking changes nothing. You decide what to fix.

## Open Budget checkup

- Open the App Menu and tap **Budget checkup** ("Find things to fix").
- On Android, press and hold the Tandem icon and tap **Budget checkup**. See [Android widgets](../widgets/android.md).
- Ask your assistant or use a shortcut to open Budget checkup. See [Gemini](../automations/gemini.md) and [Apple Shortcuts](../automations/apple-shortcuts.md).

Budget checkup reads the budget from your Actual server, so it needs a connection. If it can't check, it says **Couldn’t check this budget**. Connect, then pull down to try again.

## Read the results

The top shows the budget's name and how many things there are to look at, or **All clear**.

Each check with findings has its own card, with the count in its title and a short reason under it. Tap a card, or **Show**, to list what it found. Long lists show 25 at a time. Tap **Show 25 more** for the next ones.

Tap a transaction to open it and fix it. Possible duplicates and unused payees open a short list of actions instead (see below).

Pull down at any time to check again. When nothing needs attention, the checkup says **Nothing needs attention**: categories, payees, rules and reconciliation all look good.

## The checks

### Uncategorized

On-budget transactions with no category, so they don't count toward any category yet. Transfers between budget accounts, split parents, starting balances and transactions dated after today are left out. Only open on-budget accounts are checked.

### Possible duplicates

Transactions with the same account, date, payee and amount. Reconciled transactions, transfers and zero amounts are left out. Copies are listed next to each other.

Tap a copy to choose:

- **Open transaction**: compare it with the others.
- **Delete this copy**: deletes only the copy you tapped. It says **Keeps the other copy**, or how many others it keeps. You can undo the delete.
- **Not a duplicate**: stops listing that group here.

### Dated in the future

Transactions dated after today that didn't come from a schedule, so the date may be a typo. All accounts are checked.

### Uncleared for over a month

Transactions in open on-budget accounts that are more than 30 days old and still not cleared. Each shows its payee, or for a transfer the other account. Check them against your bank and clear them.

### Accounts to reconcile

Open accounts with transactions but no reconciled transaction in the last 60 days. Tap one to open the account and reconcile it. See [Reconcile](reconcile.md).

### Without a payee

Transactions that have no payee. Starting balances and split lines are left out. Adding a payee helps rules and reports.

### Unused payees

Payees no transaction or rule uses. Transfer payees aren't listed.

Tap a payee to choose:

- **Delete payee**: removes it from your payee list. Tandem asks you to confirm. Tap **Keep payee** to cancel.
- **Ignore**: stops listing that payee here.

## Rules to check

**Rules to check** looks at your budget rules the way Actual runs them, in order and by stage. Its subtitle says how many won't work as written, or "They run, but may not do what you meant".

Each finding has a label:

- **Needs fixing**: the rule won't work as written.
- **Worth a look**: the rule runs, but may not do what you meant.
- **Suggestion**: the rule works, but could be simpler.

The findings:

- **Points to something deleted**: the rule uses a category, payee, account or other item that no longer exists. When an action uses it, the rule can't make its change (**Needs fixing**). When a condition uses it, that part never matches (**Worth a look**).
- **Never runs**: the rule's conditions can't all be true at once (**Needs fixing**), or it has no conditions, and Actual only runs rules that have at least one (**Worth a look**).
- **Does nothing**: the rule has no actions, so the transactions it matches stay as they are.
- **Changes nothing** or **Has a step that changes nothing**: setting a field has no effect, because the value is empty, matches what the rule looks for, or a later step in the same rule replaces it.
- **Always overridden**: whenever the rule runs, a rule after it in the same stage sets the same field, so its changes never stick.
- **Duplicate rule** or **_n_ identical rules**: the rules match the same transactions and make the same changes. One is enough.
- **Could be one rule**: the rules make the same changes and differ only in the value they look for. One rule that matches any of them does the same job.
- **Matches most transactions**: the rule matches 40% or more of your recent transactions (up to the last 2,000), so check its conditions are as narrow as you meant. Rules from schedules aren't flagged.

Tap a finding to see why it matters and the rules involved. Then:

- Tap a rule to open it in the rule editor. See [Rules](rules.md#add-or-edit-a-rule).
- For duplicates, tap **Keep one rule** to keep the first and delete the others.
- For rules that could be one, tap **Merge into one rule** to update the first rule to match any of the values and delete the others.
- Tap **Ignore** to stop listing the finding here.

Merging asks you to confirm first. It isn't offered in read-only mode or when you can't edit rules.

## Ignored items

**Not a duplicate** and **Ignore** hide an item from Budget checkup for this budget. Tandem keeps the choice with the budget's planning data. There's no list in Tandem to bring an ignored item back.
