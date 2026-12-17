# Apple Watch app

![Apple Watch showing Tandem glance, upcoming schedules, and quick add screens](../../images/screenshots/apple-watch-showcase.webp)

The Apple Watch app is bundled with the iOS app. After installing Tandem on iPhone, add it from the iPhone **Watch** app under **Available apps**. Just like Wear OS, the Apple Watch never stores your server credentials or full budget — it receives compact summaries from Tandem on iPhone.

## Glance view and Quick Add

- **Glance view**: Displays your headline **Left to spend** amount (per-day or monthly total), optional next bill, and pinned categories, plus a dedicated bills page with the next three bills due in the next month.
- **Category details**: Tap a pinned category to see what's **Budgeted**, **Spent**, and **Left** (or **Over**) this month, and its **Recent** transactions.
- **Quick Add**: Enter an amount, choose a category, and optionally pick a recent payee. Tandem on iPhone records the transaction to your last-used account and marks it from the watch in Change history.

## Apple Watch Complications and Smart Stack

| Complication      | Supported families                                           | Behavior                                                                                                                                                                                             |
| ----------------- | ------------------------------------------------------------ | ---------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------- |
| **Left to spend** | Circular, Rectangular, Inline, Corner                        | Shows your budget headline (per-day or monthly total) and automatically respects Apple Watch always-on display privacy redaction.                                                                    |
| **Category**      | Circular (capacity gauge), Rectangular (linear capacity bar) | Tracks one pinned category you choose, filling as the category is spent and turning red if overspent.                                                                                                |
| **To budget**     | Rectangular                                                  | Shows money waiting to be assigned along with when the summary was last synced.                                                                                                                      |
| **Next bill**     | Rectangular                                                  | Shows your next bill, due date, and amount. On the day a bill is due, it automatically raises its **Smart Stack** relevance so it surfaces near the top of your Smart Stack for the rest of the day. |
