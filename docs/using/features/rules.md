# Rules

![Budget rules list with each rule's conditions and linked schedule](../../images/screenshots/pages/page-rules-light.webp)

Rules are Actual's budget rules. They change transactions that match their conditions, for example to set a category or rename a payee. Tandem lets you find, add, edit and delete them. The rules live in your Actual budget, so Actual and every other device use the same ones.

## Open your rules

1. Open **Settings**.
2. Tap **Budget rules**.

Each rule shows its conditions, its actions and, when it isn't **Normal**, a **Runs first** or **Runs last** badge. Several values for one field read as a list, such as **Payee is one of Noodle House, Pizza Place or Taco Stand**, and conditions of a rule where any match is enough are joined with **or**. A schedule's rule names its schedule and the date it's due, such as **Link to the Rent schedule**. The count above the list says how many rules there are.

- **Find a rule** searches the conditions and actions as you see them.
- Tap **+** (**Add rule**) to make a new rule.
- Tap a rule to edit it.

When there are no rules you see **No rules**. On a wide screen the editor opens beside the list.

### Rules that name a payee, category or account

Open a payee, category or account and tap **Where is this used?**, then the rules count. The list then shows only those rules, with **Only rules that name it** at the top. Tap **Show all rules** to clear the filter.

## Add or edit a rule

1. Tap **Add rule**, or tap a rule.
2. Choose a **Run order**.
3. Under **If**, choose **All match** or **Any match**, then set up each condition.
4. Under **Then**, set up each action.
5. Check the preview, then tap **Add rule** or **Save rule**.

Use **Add condition** and **Add action** for more rows. Each condition and action has its own numbered group, with a remove button once there is more than one. Rows that open a list end in a chevron. If you close the editor with unsaved changes, Tandem asks before discarding them.

A rule needs at least one condition and one action. If something is missing, Tandem names it when you save, for example **Enter an amount for “Amount”.** or **Add at least one action.**

You can't add or edit rules while [read-only](../security/app-lock.md#lock-editing-read-only-mode) is on. If you see **Update your Tandem server to add or edit rules here.**, your server is too old for rule editing.

## Run order

**Run order** decides when a rule runs compared with the others:

- **First**: runs before other rules, so later rules can build on what it sets.
- **Normal**: runs with most rules, after any set to run first.
- **Last**: runs after every other rule, so its changes win.

Within the same run order, Actual runs broader rules before more specific ones, so the more specific rule's changes win. More conditions make a rule more specific, and so do exact comparisons such as **is** or **is one of** compared with ranges such as **is more than**.

## Conditions

**All match** needs every condition to match the transaction. **Any match** needs just one.

For each condition, choose a **Field**, then a **Comparison**, then the value.

### Payee, Account and Category

Pick one or more items from your budget. Comparisons:

- **is** and **is not**: one item.
- **is one of** and **is not one of**: several items. Tick them, then tap **Done**.

**Account** also has **is on budget** and **is off budget**, which match any transaction in an on-budget or off-budget account. They need no value.

From Actual 27.1, **Account group** compares the group the transaction's account is in, with the same comparisons as **Payee**. A rule that already uses it shows, and runs, whatever your server's version.

### Imported payee and Notes

**Imported payee** is the text your bank or import sent before any renaming. Comparisons:

- **is** and **is not**: the whole text.
- **contains** and **doesn’t contain**: part of the text.
- **matches pattern**: a regular expression. Tandem checks that the pattern is valid before saving.

**Imported payee** also has **is one of** and **is not one of**: type each text on its own line, and the whole imported payee is compared with each.

**Notes** also has **has all tags** and **has any tag**: type the tags, such as `#food #drink`. The `#` is optional. **has all tags** needs every tag in the notes, and **has any tag** needs at least one. A tag only matches whole, so `#food` doesn’t match `#foodie`. From Actual 27.1, **has none of tags** needs every one of the tags to be missing; a rule that already uses it shows, and runs, whatever your server’s version. Also from 27.1, the matches Tandem lists for a rule count a split’s note for each of its parts, though the rule itself still reads only the part’s own note when it runs.

Text comparisons ignore upper and lower case.

### Amount, Money out and Money in

- **Amount** compares the signed amount. Money out is negative, so type a minus sign for spending, for example `-50`.
- **Money out** only matches spending, and compares its size without the sign.
- **Money in** only matches income, and compares its size without the sign.

Comparisons:

- **is**: exactly this amount.
- **is about**: within 7.5% of the amount either way.
- **is between**: from one amount to another, both included. For **Amount**, enter the lower amount first.
- **is more than**, **is at least**, **is less than**, **is at most**.

### Date

Comparisons: **is**, **is about** (within two days either way), **is between** (both dates included), **is more than**, **is at least**, **is less than** and **is at most**. **is between** for dates needs Actual 26.12 or later.

## Actions

- **Set category**: sets the category.
- **Set payee**: sets the payee. Use it with an **Imported payee** condition to rename what your bank sends.
- **Set account**: moves the transaction to an account.
- **Set notes**: replaces the notes. Leave the text empty to clear them.
- **Add to start of notes** and **Add to end of notes**: add text before or after the existing notes. Adding a `#tag` this way tags the transaction.
- **Set cleared**: marks the transaction **Cleared** or **Not cleared**.

A rule can set each field only once. Two actions that set the same field show **Each field can only be set once in a rule.**

Rules are saved to Actual straight away, so adding, changing or deleting one offline shows **Rules need a connection.** and keeps nothing.

## Preview

While you edit, Tandem shows which transactions the finished conditions match, newest first, from this budget. It looks at your most recent 5,000 transactions, lists the first five, and shows **Matches no transactions yet** or **Matches 50 or more transactions** at the ends of the range. Tap **Show all** to list all of them, up to 50. When the rule sets a category, payee or account, each match shows what it has now and what the rule would set for each of them, such as **Groceries → Eating out**, a payee being renamed as **Costco → Costco Wholesale**, or **Already Eating out**. The preview only checks conditions. It doesn't change anything.

## Apply a rule to existing transactions

After you save a rule that matches existing transactions, Tandem asks **Apply this rule now?** Tap **Apply to 12 transactions** to make the rule’s changes to every transaction it matches among your most recent 5,000, even past the 50 the preview lists, or **Not now** to leave them as they are. Tandem only asks when every action is one it can apply in bulk: setting the category, payee or account, setting cleared, or linking a schedule. When the budget has more than 5,000 transactions, the alert says that only the newest 5,000 were checked. The changes are one action, so one **Undo** takes back every field the rule set. If Tandem can’t make the changes, for example because the transactions already have changes waiting to sync, it says so instead.

## Rules that belong to a schedule

Actual gives each schedule its own rule, which links matching transactions to the schedule. Opening that rule shows **This rule belongs to the Rent schedule. Change it by editing the schedule.** Tap **Edit schedule** to open it. These rules have no **Delete rule** button. Delete the schedule instead.

## Rules Tandem can't edit

Actual rules can use options Tandem doesn't edit yet, such as splits, formulas, other fields, or other comparisons. Tandem shows **This rule uses options Tandem can’t edit yet, such as splits or formulas. Edit it in Actual.** You can still delete it.

## Delete a rule

1. Open the rule.
2. Tap **Delete rule**.
3. The alert shows how many schedules use the rule. Tap **Delete** to confirm, or **Keep rule**.

Actual stops applying the rule to new and imported transactions. Transactions it already changed stay as they are.

**Where is this used?** under a saved rule shows the schedules that use it.

## When rules run

Actual applies rules when a transaction is added or imported, including transactions that schedules post. When you add a transaction in Tandem, rules can change the category you picked only if you turn off **Keep my category over rules** in [Settings](settings.md).

To set a payee's usual category without building a rule yourself, use [Default category](payees.md#default-category). To get suggested rename rules from your history, see [Payees that need a rule](payees.md#payees-that-need-a-rule).
