# Goal templates

![Groceries category with what's available, insights and this month's assigned amount](../../images/screenshots/pages/page-category-groceries-light.webp)

Goal templates budget a category for you. A template is a `#template` or `#goal` line in the category's note, in Actual's own format, or is [set in Actual](#templates-set-in-actual) with its budget automations. Tandem works them out exactly as **Apply budget templates** does in Actual, so both apps give the same amounts. Templates you make in Actual show and apply in Tandem, and templates you add in Tandem work in Actual.

## Add a template

1. Open a category from Budget.
2. Under **Templates**, tap **Add**.
3. Pick a type and fill in its fields. See [Template types](#template-types).
4. Check **Adds to the note**. It shows the exact line Tandem will add, or **Fill in the fields to see it.** until the template is complete.
5. Tap **Add**. The line is added to the end of the category's note.

Most types also take an optional **Priority**. See [Priority](#priority).

## The Templates section

A category's **Templates** section lists each template in plain words, such as "Save $1,200 by June 2027" or "Share of what's left ×2". A line Actual can't read shows as "Can't read" and the line. Template kinds that Tandem's editor doesn't build, such as a repeating amount or a copy of an earlier month, still show and apply.

Above the list, Tandem says how the category stands this month, as Actual colours it:

- **On track**, with what the templates ask for this month, or the goal.
- **Underfunded by** an amount, with what they ask for.
- A list of problems, such as a line that can't be read or a schedule that doesn't exist.

For a template, the category is measured by what's budgeted this month. For a **Balance goal**, it's measured by the category's balance.

To remove a template, tap the remove button next to it. Tandem takes that line out of the note, and a notice offers **Undo**, which puts the note back as it was.

### Templates set in Actual

Actual can also keep a category's templates outside its note, when you set them with its budget automations. Tandem lists and applies those the same way, but you can only add, change or remove them in Actual, so **Add** and the remove buttons aren't shown and the section says so. Actual ignores template lines in that category's note, and Tandem doesn't list or write any.

From Actual 27.1, Actual moves templates out of category notes into budget automations when it opens a budget with goal templates on. This includes templates you added in Tandem. Once Actual has moved a template, it's read-only in Tandem: change or remove it in Actual. A line Actual can't move stays in the note.

On a server running Actual 27.1 or later, the problems under **Plan templates** also cover these categories, as Actual's **Check templates** does: templates that can't work, such as one for a schedule that no longer exists, and template or cleanup lines in the note that Actual ignores.

If Tandem can't check where a category's templates are kept, it says so and doesn't offer to change them.

## Apply templates to one category

Tap **Apply to** and the month, such as **Apply to June 2027**, at the bottom of **Templates**. Tandem budgets this category from its templates for that month, replacing any amount it already has, as Actual does when you apply one category's templates. A notice says what changed, such as "Assigned $140.00 → $25.00 in Household", and offers **Undo**, which puts the earlier amount back. When the category already has what its templates ask for, the notice says so and nothing changes. The button is off while the templates have problems.

## Snooze a target for this month

Some months a target shouldn't ask for anything, such as a holiday fund during the holiday. Snoozing sets it aside for the current month without changing the template.

1. Open the category from Budget while viewing the current month.
2. Under **Templates**, tap **Snooze target this month**. A notice offers **Undo**.

While it's snoozed:

- **Templates** shows **Snoozed this month** instead of **On track** or **Underfunded by**.
- **Apply to** is off for the category, and **Fill empty** and **Overwrite** leave it as it is.
- The category's row on Budget shows a small alarm clock with the slash.

Tap **Unsnooze target** to let it count again. From next month it counts again on its own, and a snooze from an earlier month has no effect. Snoozing again replaces the earlier month, so each category keeps at most one snooze.

Snoozes are Tandem planning data, kept encrypted on this device. They aren't written to the category's note or to Actual, so Actual still shows the target as usual. With [extension sync](../tandem-extension.md) they sync to your other devices, and they appear in [Change history](change-history.md) with the **Extension** label, such as "Snoozed target for Groceries in December 2026". Snoozing is off while the budget is read-only.

## Apply templates to the whole month

1. On Budget, tap **Plan templates**.
2. **Category templates** says how many categories have templates and how many are still empty. Any problems are listed first. Past four, tap **Show more** to read the rest.
3. Tap **Fill empty** to budget only categories that have no amount yet this month.
4. Or tap **Overwrite** to budget every category with templates, replacing amounts already set. If that changes amounts, Tandem asks first: tap **Overwrite amounts** or **Keep amounts**.

Both buttons are off when a template has an error that stops templates from running. Fix it first. In an envelope budget, income categories are left out, as in Actual. Hidden categories and categories in hidden groups are left out too.

## Template types

### Fixed amount

The same amount every month.

- **Each month**: the amount to budget.
- **Up to (optional)**: the most the category may hold. Tandem budgets less if the category would go over it. Empty, it reads **No limit**.

### Save by a date

Saves toward a target by a month.

- **Target**: the amount to have.
- **By month**: the month to reach it, written like `2027-06`.
- **Repeat every year**: once the month passes, aim for the same month next year.

Each month, Tandem budgets what's still missing divided by the months left, counting this one. If the category already has more than the target, it budgets nothing, and the extra stays. A target whose month has passed without **Repeat every year** is skipped.

### Percent of income

A share of income.

- **Percent**: such as `10`.
- Where it comes from: **All income**, one income category by name, or **Available funds**, which is what's left to budget when this template runs.
- **Use last month's income**: use last month's income instead of this month's.

The result is never below zero.

### Average spending

What the category spent on average.

- **3 months**, **6 months** or **12 months**: how far back to look, starting last month. Months before the category was first used are left out.
- **Adjust by % (optional)**: move the average up or down, such as `10` or `-5`.

### Schedule

Money for one of your [schedules](schedules-and-rules.md).

- Pick a named schedule. If the budget has none, Tandem says **This budget has no named schedules yet.**
- **Budget the full amount when it's due**: budget the whole payment in the month it's due.

Without that switch, an envelope budget sets aside a steady amount each month so the category has enough when each payment comes due. A tracking budget always budgets the payment in the month it's due.

### Up to a cap

Tops the category up to a cap.

- **Up to**: the cap.
- **Month**, **Week** or **Day**: how the cap is counted. A daily cap is multiplied by the days in the month. A weekly cap counts each week that starts in the month.
- **Weeks start on**: for a weekly cap, the date the first week starts. Weeks then repeat every seven days.
- **Keep any extra above the cap**: if the category already has more than the cap, keep it. When off, Tandem budgets the extra back out.

A category can have only one cap. **Fixed amount** with **Up to** counts as its cap.

### Remainder

A share of what's left to budget after every other template.

- **Weight**: how big this category's share is. A category with weight 2 gets twice the share of one with weight 1.

### Balance goal

Sets a goal for the category's balance instead of budgeting an amount.

- **Balance to reach**: the balance you want the category to hold.

The category shows as on track once its balance reaches the goal.

## Priority

**Priority (optional)** sets the order templates run in: lower numbers are funded first, as the note under the field says. Once there's nothing left to budget, templates later in the order get less, or nothing. **Remainder** and **Balance goal** have no priority: remainders always run last.
