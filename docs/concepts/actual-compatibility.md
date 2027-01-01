# Actual compatibility

Tandem syncs with Actual using Actual's own sync protocol, the one its web and
desktop apps use. It is checked against **Actual server 26.12.0**, and `@actual-app/api` 26.12.0 records
the test fixtures.

Tandem supports the three latest Actual releases, currently **26.11** and **26.12**.
When Actual changes how it calculates something Tandem also calculates, such as budget
templates, Tandem follows the release your server reports, so both apps budget the
same amounts.

On a server newer than any release Tandem knows, it follows the newest one it does and
[tells you once](../using/sync-center.md#server-update-notices) that some things may
differ. A pre-release counts as the release it leads to, and a version Tandem can't read
gets no notice.

Data from a newer Actual can hold things Tandem doesn't know yet. A dashboard card with an
unknown filter shows no figure and says so. A rule with an unknown condition never runs in
Tandem, and a schedule whose rule has one isn't added automatically.

## Schedules on the 29th, 30th and 31st

Actual 27.1 changed what a monthly schedule does in a month too short for its day. Up to
26.12 the month is skipped. From 27.1 the schedule uses that month's last day, and a
yearly schedule on February 29 uses February 28 in other years. Tandem follows the
release your server reports, so both apps show and write the same dates.

Each budget has its own rule, so two budgets on servers with different releases each show
and write their own dates. Tandem remembers the release of each budget once it has heard
from the server.

When Tandem can't tell which release your server runs, for example on the first start
without a connection, it shows dates the older way and leaves a date it has stored as it
is. It also doesn't create or change a schedule whose date would differ between the two
releases, and says to try again once it is connected.

## Split percentages and early payments

Actual 27.1 also changed two amounts Tandem saves, and Tandem follows your server's release for both:

- When a rule's split percentages make 100% and nothing takes the remainder, the cents lost
  to rounding go to one of the lines, so the lines add up. Up to 26.12 each line is rounded on
  its own and the split can be a cent off.
- In [goal templates](../using/features/goal-templates.md), a payment linked to a schedule more
  than half an interval before its first date no longer pays that date.

## Reports, filters and rules

Actual 27.1 also changed these, and Tandem follows your server's release:

- A note or tag filter also reads the note of the split a part belongs to.
- `%` and `?` in **contains** and **does not contain** stand for themselves.
- [Rules](../using/features/rules.md) offer **Account group** and **has none of tags**. A rule that
  already uses one shows, and runs, on any release.
- The **Last month** [report](../using/features/reports.md) period is always last month alone.
- [Sankey cards](../using/features/reports.md) group small nodes by their share of a column, and
  **Spent** cards leave out off-budget accounts.
- Sankey and Monte Carlo cards no longer need an experimental feature.
- Monte Carlo cards treat rounding leftovers as no money.

## Budgets in yen, won or rial

:::warning[Update Actual to 26.12 first]

If your budget is in Japanese yen, South Korean won or Iranian rial, update Actual to
26.12 before you use Tandem with it.

:::

These currencies have no decimals. Actual 26.12
[changed how it stores their amounts](https://github.com/actualbudget/actual/pull/9313).
Tandem stores amounts you enter the 26.12 way on every server. Only goal templates
follow your server's release. With Actual 26.11:

- ¥1,500 budgeted in Tandem shows as ¥150,000 in Actual, and ¥1,500 typed into Actual's
  budget table shows as ¥15 in Tandem. Holds, rules and schedules differ the same way.
- ¥1,500 budgeted by a goal template shows as ¥15 in Tandem, whichever app runs it.
- Transactions match in both apps, but Actual's own balances and totals read 100 times
  too high, even without Tandem.

The update doesn't convert older amounts. Once you're on 26.12:

1. Check your budget amounts, holds, rules, schedules and saved filters, and re-enter
   any that read 100 times too small.
2. Check your transactions too. Schedules and rules made in Actual 26.11 can add
   transactions that are 100 times too small. So could the amount keypad, **Hold for
   next month** and links in Tandem 2026.12.15 and earlier.
3. Apply your goal templates again with **Overwrite**, which replaces the amounts
   already budgeted. **Fill empty** skips them. The templates themselves don't need
   changing. See [Goal templates](../using/features/goal-templates.md#apply-templates-to-the-whole-month).

## What the app implements

- **Sync.** Hybrid logical clock timestamps, the Merkle trie Actual uses to find
  differences, and the protobuf messages sent to `/sync/sync`. Edits made in
  Tandem, in Actual and on other devices converge on the same values.
- **Budgets.** Envelope and tracking budgets, carryover, holds, transfers and
  splits are calculated on the device with a port of Actual's spreadsheet rules.
- **Rules and schedules.** Actual's rule engine runs on new transactions, and
  schedules advance and post the way Actual's apps do.
- **Bank sync.** Linked accounts download through the Actual server's
  SimpleFIN, GoCardless, Enable Banking, Pluggy.ai and Akahu integrations and are
  reconciled the way Actual's bank sync does. A budget with its own SimpleFIN or
  Pluggy.ai credentials uses them instead of the server's, and a SimpleFIN setup
  token can be saved for one budget or, by an admin, for the whole server.
- **Transactions you add.** Tandem saves them the way Actual saves its own, so when you
  later import a bank file in Actual, each bank row matches the transaction you added
  instead of adding it again. See [Transactions from earlier versions](#transactions-from-earlier-versions).
- **Statement import.** CSV, TSV, Excel, QIF, OFX, QFX and CAMT files are previewed on the
  device and matched against existing transactions, as Actual's import does. OFX and QFX
  rows keep the bank's id, and CSV and QIF rows have none, as in Actual.
- **Sign-in.** Password and OpenID sign-in, using the Actual server's own
  login flow, or an API key from Actual 26.12 or newer, which opens only the
  budgets it was made for.
- **Encryption.** End-to-end encrypted budgets use the same key derivation
  (PBKDF2-HMAC-SHA512) and AES-256-GCM as Actual. Tandem checks the budget
  password against Actual's test message and never sends it anywhere. It derives
  the key with the settings saved in that message, so keys made with Actual 27.1's
  220,000 rounds open like older ones, which use 10,000. As in Actual, any other
  method, or a number of rounds outside 10,000 to 10,000,000, is refused.

## Transactions from earlier versions

Tandem 2026.12.15 and earlier saved an id of its own with each transaction you added, in
the field Actual keeps for a bank's id. Importing an OFX or QFX file in Actual then added
those transactions a second time. Rows imported from a file in Tandem had the same problem.

The first time a newer Tandem syncs a budget, it empties that field on those transactions.
Nothing else about them changes, reconciled ones included, and Change history leaves it
out. [Read-only mode](../using/security/app-lock.md#lock-editing-read-only-mode) puts it off until you turn
that mode off.

A row imported from a file then has no bank id until another OFX or QFX import matches it by
amount within 7 days, as with Actual's own CSV imports. If that file doesn't include the
old row, a different purchase of the same amount in those 7 days can match it instead of
being added. Actual's import preview shows each match before you import.

Update Tandem on every device before you import a bank file in Actual. A device still on
an earlier version keeps adding the old id, which an updated device clears on its next
sync. An unsent edit on the older device can come up for review as deleted in Actual.
A delete made there may not go through, so the transaction comes back. Update that device,
then make the edit or delete again.

## How it's checked

- Unit tests compare the on-device results with outputs recorded from Actual's
  own client for the same budgets: snapshots, budget months, rule results and
  schedule dates.
- The [Actual compatibility tests](../develop/actual-compatibility-tests.md)
  run every supported edit through a real Actual server, then read the budget
  back with Actual's client, including an encrypted budget.
