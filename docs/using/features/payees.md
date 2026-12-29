# Payees

![Tandem Budget Rules, Upcoming Schedules, Manage payees, and Bill Calendar screens](../../images/screenshots/features/rules-schedules-payees-light.webp)

Rename payees, merge duplicates, give a payee a default category, and clear out payees you no longer use. Changes go straight to your Actual budget.

## Open your payees

1. Open **Settings**.
2. Tap **Manage payees**.

The list shows every payee in the budget, A to Z, with its merchant icon when Tandem has one. Payees for transfers between your accounts aren't listed. The count above the list says how many payees there are.

- **Find a payee** narrows the list to payees whose name holds your text, ignoring accents, as in Actual.
- Tap a payee to manage it. Its transactions are under **Where is this used?**.
- Tap **Add payee** to add one.
- Tap **Clean up payees** to find duplicates and unused payees. It shows when there are at least two payees.

You can't add, rename, merge or delete payees while [read-only](../security/app-lock.md#lock-editing-read-only-mode) is on.

## Add a payee

1. Tap **Add payee**.
2. Type a **Name**.
3. Tap **Add**.

**Add** stays off while another payee already has that name, ignoring upper and lower case and spaces at either end. Tandem names the payee that has it.

## Manage a payee

Tap a payee. The sheet shows:

- **Where is this used?**: how many transactions and rules use the payee. Tap a count to open those transactions, or the [rules that name it](rules.md#rules-that-name-a-payee-category-or-account).
- **Default category**: see below.
- **Rename**: type a new **Name** and tap **Save**. **Save** stays off until the name changes. Names can be up to 100 characters. If another payee already has the name, ignoring upper and lower case, the button reads **Merge** and Tandem offers to [merge](#merge-payees) this payee into that one instead of making a second payee with the same name. **Cancel** goes back to the payee’s actions.
- **Merge into another**: see below.
- **Delete**: see below.

## Default category

A default category is an Actual rule: when the payee is this payee, set the category. Tandem makes, changes or removes that rule for you.

1. Tap a payee, then **Default category**.
2. Tap **Category** and pick one from the searchable category list, or **No default** to remove it.
3. Tap **Save**.

Choosing **No default** takes the category action out of that rule, and deletes the rule if it has no other actions. If the payee already has more than one rule of this kind, the row shows **Multiple rules** and you can't save here. Edit those rules in Actual or in [Rules](rules.md).

Hidden categories aren't offered.

## Learn categories

Tandem learns a payee's usual category the way Actual does. After you save an entry in the entry form, add, edit or split, Tandem looks at that payee's five newest entries. If at least three of them share a category and your entry is one of the five, it makes the rule "payee is this payee, set the category", or changes the payee's existing rule to that category. Otherwise nothing changes. The rule is an ordinary rule, so it shows in [Rules](rules.md) and reaches every device.

- Only the entry form teaches. Bulk edits, imports, schedules, bank sync, the watch and automations don't, though their entries still count among the five.
- Entries in closed accounts and the parent line of a split don't count. The lines of a split do.
- It happens when the entry reaches Actual, so an entry that is turned down or discarded teaches nothing.
- An entry turned down and sent again still teaches. Saving the form over an unsent entry whose category was set in bulk teaches only when the form gives it a category.
- The switch **Learn categories from payees** at the top of the list turns learning off for the whole budget, as in Actual. Tap a payee to turn it off for that payee only.
- Turning learning off doesn't delete rules already made.

Changing either switch needs a connection to Actual.

## Merge payees

Merging moves one payee's transactions to another and removes the first payee.

1. Tap the payee you want to remove, then **Merge into another**.
2. Choose the payee to keep. A long list has a search.
3. Tandem asks **Merge payees?** Tap **Merge**, or **Choose another** to pick a different payee.

Actual remembers the merge, so anything that still points at the removed payee now points at the one you kept.

## Delete a payee

1. Tap the payee, then **Delete**.
2. The alert shows how many transactions and rules use it. Tap **Delete** to confirm, or **Keep payee**.

Its transactions lose this payee, and rules that name it may stop working. Merge instead if you want to keep the transactions under another name.

## Clean up payees

Tap **Clean up payees** above the list. Tandem checks this device's copy of the budget and shows up to three sections.

### Payees that look alike

Tandem groups payees that look like the same merchant once dates, card numbers, store numbers, reference numbers, times, exchange rates and web-address parts are set aside. It also sets aside words that start or end at least three otherwise different payees in your budget, such as a card type or your home city. **Set aside** under a group lists what it ignored.

In each group:

- Each payee shows how many transactions it has. Untick a payee to leave it out.
- **Keep** is the payee the others merge into. It starts as the most used one.
- **Add a payee** adds another payee to the group.
- **Name** is the name the kept payee gets. It starts as the cleaned name, with all-capitals names turned into title case.
- **Merge into** merges the group. Tandem asks first, then merges the others into the kept payee and moves their transactions with them across the budget.
- **Not the same** hides the group on this device until its payees change. **Show hidden again** brings hidden groups back.

**Merge all … that differ only by bank detail** merges, in one go, every group whose names match once that detail is set aside. It shows when there are at least two such groups.

When nothing matches you see **No payees look alike.**

### No transactions

Lists payees with no transactions that no rule or schedule mentions. **Remove … payees with no transactions** deletes them after you confirm.

### Payees that need a rule

Lists payees whose bank text doesn't match their name and that no rule names yet, so imports won't find them. For each, Tandem suggests a rule: when **Imported payee** contains the shown text, set this payee. It only suggests text that:

- appears in at least two of the payee's past transactions,
- is at least three characters long,
- and never appears in another payee's transactions.

Each suggestion says how many past transactions it would have caught and how many it would have missed. Tap **Add rule** to add it. Tandem adds it as a rule set to run first. See [Rules](rules.md).
