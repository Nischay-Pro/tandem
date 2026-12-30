# Schedules

![Schedules listing each schedule with its next date, account and amount](../../images/screenshots/pages/page-schedules-light.webp)

Schedules are Actual's scheduled transactions: bills, subscriptions, pay and other money that comes and goes on a pattern. Tandem lists them on the **Schedules** screen, and lets you post, skip, complete, add, edit and delete them.

## Schedules screen

Open the menu and tap **Schedules**. The menu shows how many are upcoming.

Each schedule shows its name, its next date and account, and its amount. Income shows with a + in green, the way Activity shows it. The list is sorted by next date. A schedule already paid for today shows **Paid** and the date it goes to next, and stays there until that date has passed, as in Actual. A schedule whose next date has passed shows **Overdue** with **Overdue · due** and the date. An amount range shows both amounts in the order Actual keeps them, such as `-$30.00 to -$15.00`, or `+$200.00 to +$500.00` for income.

- Tap **Find recurring payments** to find bills already in your transactions.
- Tap **Add schedule** to add one.
- Tap **Upcoming length** to change how far ahead scheduled transactions show. See [Upcoming length](#upcoming-length).
- Tap a schedule for its actions.

Completed schedules are folded under **Completed** at the end of the list. Tap one to restart or delete it.

When there are none you see **No upcoming schedules**. On a wide screen the schedule opens beside the list.

Account pages and Activity show a **Scheduled** card with the next few, or how many are **Missed**. Tap **See all** to open Schedules. The card lists each date from the schedule's next date through the end of the upcoming length, as Actual does. A schedule that repeats and was missed shows every missed date as **Missed**, not just the first. Only the next date reads **Due today** on its day. Its later dates read as coming, even one that falls today. A schedule already paid for its next date drops that date but keeps its later ones, and a later date that has passed reads **Paid**. A repeat rule Tandem can't read shows no dates. A schedule shows at most 400 dates, so a very long length on a daily schedule stays quick.

## Upcoming length

**Upcoming length** is how many days before its date a scheduled transaction shows in an account's **Scheduled** card. It's Actual's **Change upcoming length** setting, saved in the budget, so changing it in Tandem or Actual changes it for both. The row shows the current length. Tap it, choose a length, then tap **Save**, or **Cancel** to keep the old one. **Save** is off until you choose a different length. Saving needs your server. If it can't be saved, a message under the row says why and the length stays as it was.

- **1 day**, **1 week** (the default), **2 weeks** or **1 month**. **1 month** is the number of days in this month.
- **End of the current month**: through the last day of this month. On the last day, nothing after today shows.
- **Custom length**: a **Length** and **Days**, **Weeks**, **Months** or **Years**. As in Actual, months and years count from the first of this month, plus one day. So **1** month on December 21 shows 32 days ahead, through January 22.

A schedule with its own upcoming length, set in Actual, uses that one. This only changes what shows, not your budget data. It's off in [read-only](../security/app-lock.md#lock-editing-read-only-mode) mode.

## Post, skip, complete, edit or delete

Tap a schedule, then:

- **Post now**: adds the transaction for the next date to the schedule's account, uncleared, linked to the schedule. Actual's [rules](rules.md) run on it, so the schedule's category is set. Posted ahead of its date, a server on Actual 26.12 or later moves the schedule straight on to its following date, or completes it if it has none; Actual 26.11 leaves the date as it was. Otherwise it moves on once the date has passed. For an amount range, Tandem posts the middle of the range. If the date already has a transaction linked to the schedule, Tandem asks before posting another. **Undo** in the notice takes the post back and returns the schedule to that date.
- **Post with today’s date**: the same, with today's date on the transaction, for a bill paid early or late. It shows when the next date isn't today.
- **Skip next date**: moves the schedule to its following date without adding a transaction. One-time schedules can't be skipped. A notice offers **Undo**, which puts the skipped date back. Later, undo the skip from [Change history](change-history.md), where it reads like "Moved the next date of Phone plan to January 18, 2027". As in Actual, there's no separate action to restore a skipped date.
- **Complete**: ends the schedule without deleting it, and moves it to **Completed**. **Restart** on a completed schedule brings it back with the same next date. Both offer **Undo**.
- **Edit schedule**: opens the form below.
- **Delete**: asks **Delete schedule?** Tap **Delete** to confirm, or **Keep schedule**. This also deletes the rule Actual keeps for the schedule. The notice then offers **Undo**, which brings back the schedule and its rule as they were, still linked to the transactions it posted. Tapped while the delete is still being sent, the schedule shows again at once. If the schedule changed or another schedule took its name since, Undo changes nothing and **Pending changes** says why.

The notice after a post, skip, complete, restart or delete starts its countdown once the change has been sent and the list shows it, so there's time to check it and tap **Undo**. These work offline. Tandem queues them and sends them when it next syncs. A queued post shows its transaction at once, in the Activity tab, lists, search, account balances, reports and your budget figures, with the date, account, payee, category and split your rules give it, and for a transfer payee both sides. The schedule moves on at once when it's posted ahead of its date. Once Actual has it, the synced transaction replaces the waiting one. Rules Tandem can't run on the device, such as formulas, apply only once Actual does. A post that was stopped, rejected or undone takes its transaction back out. The schedule shows a notice while one is waiting. If the schedule moved on elsewhere before your post or skip arrived, Tandem doesn't apply it and tells you, so a bill is never posted twice. These, apart from **Edit schedule** and **Delete**, are off while an earlier change for the same schedule is still waiting.

## Add or edit a schedule

1. Tap **Add schedule**, or a schedule and then **Edit schedule**.
2. Fill in the form.
3. Check **Next:** under the repeat settings. It lists the next four dates.
4. Tap **Add schedule** or **Save schedule**.

The form has:

- **Name**: optional for a new schedule (when empty, Actual uses the payee). Required when editing. Up to 100 characters, and each schedule needs a different name.
- **Money out** or **Money in**: the direction. Type the amount without a sign, in the large amount field.
- **Amount** and **Amount rule**: see [Amount matching](#amount-matching).
- **Payee**: required. Transfer payees show as **Transfer:** and the account, at the end of the list. If no payee has the name you typed, the picker offers **Add** and the name, which creates the payee and picks it. Offline, Tandem keeps the new payee and the schedule together and sends the payee first. When nothing matches a search, the picker says **No matches** and shows nothing else.
- **Category**: the category posted transactions get, or **No category**. The picker groups categories under their groups, as the transaction form's does. Hidden categories aren't offered.
- **Account**: an open account. Required. The picker lists accounts under **On budget** and **Off budget**, as the transaction form's does.
- **Repeats** and its settings: see [Repeat options](#repeat-options).
- **Add automatically**: see [Adding automatically](#adding-automatically).

Payee, category and account sit together in one card, with the same rows, icons and pickers as a transaction. The other choices, such as **Amount rule**, **Repeats** and **Ends**, are rows of the same kind, and **Starts** has the same **Previous day** and **Next day** arrows as a transaction's date.

The amounts, **Every** and **Ends after** use Tandem's own keypad, the same one as a transaction. A sum still waiting, such as `15 + 2`, is worked out when you tap **Save schedule** or close the keypad.

If something is missing or wrong, Tandem points at the field, only after you have typed in it or tried to save, for example **Choose a payee.** or **The end date must be on or after the start date.**

### Make a schedule from a transaction

Open a transaction and tap **Make this a schedule**. Tandem opens a new monthly schedule filled from it: amount, direction, account, payee, category and start date. Saving links that transaction to the new schedule. Split transactions can't be used.

## Amount matching

**Amount rule** decides which transactions count as this bill:

- **Exact amount**: the amount must match.
- **About this amount**: within 7.5% either way. This is the default.
- **Between two amounts**: from **Minimum amount** to **Maximum amount**. The maximum must be at least the minimum.

A transaction is matched to a schedule when it has the same payee and account, an amount that fits the rule, and a date within two days of the schedule's next date. Actual links it to the schedule, and the schedule moves on to its next date after a sync.

## Repeat options

**Repeats** can be:

- **One time**: a single **Date**.
- **Daily**, **Weekly**, **Monthly** or **Yearly**, with **Every (days)**, **Every (weeks)**, **Every (months)** or **Every (years)** from 1 to 999, and a **Starts** date.

For **Monthly**, tap **Repeat on specific days** to choose the days instead of the start date's day. Each day gets its own card with two rows, like the rest of the form: **Which** (**Last**, or **1st** to **31st**) and **Day** (**Day** for a day of the month, or a weekday). Tap a row to choose from the full list. For example, **Last** and **Day** is the last day of the month, and **2nd** and **Friday** is the second Friday. Use **Add another day** for more, and the **Remove day** button on a card to drop it.

A **Monthly** schedule on the 29th, 30th or 31st, and a **Yearly** one on February 29, meets months too short for its day. Tandem follows your server's Actual release. On Actual 27.1 and newer the schedule falls on that month's last day, so a bill on the 31st is due on February 28 or 29 and April 30. On Actual 26.12 and older the month is skipped, as Actual does. **After a number of repeats** counts each date once, whatever the days you chose. Each budget follows its own server. Until Tandem has heard from your server, it doesn't move a date it has already set, and it asks you to try again before it saves a schedule on those days.

For repeating schedules:

- **Skip weekends** moves a date that falls on a weekend. **On a weekend, move to** is **The Friday before** or **The Monday after**.
- **Ends** is **Never**, **After a number of repeats** (**Number of repeats**), or **On a date** (**End date**).

When the settings never produce another date, you see **No upcoming dates**.

## Adding automatically

With **Add automatically** on, the transaction is added on its date, the next time Tandem syncs. Tandem runs this once a day, after a successful sync, the same way Actual does. If some dates were missed, it adds each missed one. Nothing is added for closed accounts, or while [read-only](../security/app-lock.md#lock-editing-read-only-mode) is on.

There is one exception. Tandem doesn't add a schedule whose rule is missing or uses something it doesn't know, such as a condition from a newer Actual, because the rule's changes, such as its category, would be left out. The schedule and its row on the account's page say so, and it shows as overdue after its date. Open Actual to post it, or use **Post now** once it's due, which adds it without the rule's changes. After **Post now**, the next date doesn't move until you open Actual.

With it off, the schedule waits for a matching transaction from your bank or one you add, or for **Post now**.

## Bills due in the next month

The Upcoming schedules widget, the Wear OS and Apple Watch bills, and the bills answer from Ask Tandem in Shortcuts all look one calendar month ahead, whatever the upcoming length: from today through the day before the same date next month. When next month is shorter, the window ends on its last day, so on January 31 it runs through February 28 (29 in a leap year). Income schedules are left out. Ask Tandem names the nearest three and counts the rest.

## Find recurring payments

Tap **Find recurring payments**. Tandem looks through your open accounts for payments that have no schedule yet. A payment counts as recurring when the same payee paid a similar amount (within 7.5%) within two days of each of the last three dates of a pattern. The patterns are weekly, every two weeks, monthly, the last day of the month, and the 1st and 3rd or 2nd and 4th of a weekday. Transfers are left out. For each payee Tandem keeps the best fit, then moves the start back while older payments still match.

Each result shows the payee, how often, the account, the next date and the amount (**About** when the amounts varied).

1. Tap the payments to add.
2. Tap **Add … schedules**.

Each new schedule has no name, so Actual shows the payee. It uses an exact or about amount and date, as found, and Tandem links every past transaction it matches. If adding fails part way, the ones already added leave the list, so trying again never adds one twice.

When nothing is found you see **No recurring payments found**.
