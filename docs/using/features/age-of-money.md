# Age of Money

![Reports screen with the month picker, custom reports, dashboards and spending by category](../../images/screenshots/pages/page-reports-light.webp)

**Age of Money** says how long your money sits before you spend it. A higher number means you are spending income you received longer ago, so you have more of a buffer between getting paid and paying bills.

It's a card on the Reports screen, after the built-in reports. Tap its title, **Age of Money**, to read a short explanation. Tap it again to hide it.

## What the card shows

- The current value in days, for example **36 days**, with **Today** under it.
- A chart of the value at the end of each of the last 12 months. Only months that have a value are drawn, and the chart shows once there are at least two.
- Touch or drag along the chart to see the value at the end of that month. With a screen reader, adjust the chart like a slider.

Age of Money doesn't use the report period. It always looks at your whole history up to today. It's a number of days, not an amount, so Privacy Mode doesn't hide it.

## How Tandem works it out

Tandem works Age of Money out on this device from your Actual budget's transactions:

1. Every amount that comes into an on-budget account is a pile of money with the date it arrived, oldest first.
2. Each amount that goes out spends the oldest money left first, taking from the next pile when one runs out.
3. The age of each part of an outflow is the number of days between the day that money came in and the day it went out.
4. Age of Money is the average age of the money behind your **last 10 outflows**, weighted by amount and rounded down to whole days. A large payment counts for more than a small one.

On the same day, money in comes before money out, so income spent on the day it arrives has an age of 0 days. Transactions are always taken in date order, so the result doesn't depend on the order they were added or synced.

The value at the end of a month uses the last 10 outflows up to that month end. The current month uses everything up to today.

### What counts

- **Counted**: transactions in on-budget accounts, up to today.
- **Refunds** count as money in: a positive amount in a spending category starts a new pile, dated the day of the refund, like income.
- **Transfers between an on-budget and an off-budget account** count: money moved to an off-budget account is money out, and money moved in from one is money in.
- **Split transactions** count by their split lines.
- **Left out**: off-budget accounts, transfers between on-budget accounts (both sides), starting balances, and transactions dated in the future.

Using the last 10 outflows follows the usual envelope-budgeting definition, so the number reacts to recent spending without jumping on every purchase.

## Not enough history yet

The card says **Not enough history yet** instead of a number when:

- you haven't spent anything yet, or
- one of your last 10 outflows spent more than the income you've recorded before it. This is common when you first start, because starting balances are left out.

Once your recorded income covers 10 outflows in a row, the number appears.
