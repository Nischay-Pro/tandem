# Widgets and watches

![Watch settings for quick add, the summary after unlock and what the glance shows](../../images/screenshots/pages/page-watch-light.webp)

For anyone checking budget balances from their Home Screen, Lock Screen, cover display, or wrist, and logging quick expenses without opening the full app.

- [Android widgets](android.md)
- [iOS widgets](ios.md)
- [Wear OS app](wear-os.md)
- [Apple Watch app](apple-watch.md)

## Watch settings

**Settings → Watch** shows only when a watch is paired, and the same page serves Wear OS and Apple Watch. Your watch shows what's left to spend and your next bills, and adds transactions through Tandem on this device. Nothing on the watch signs in or keeps a copy of your budget.

- **Quick add from the watch** (on by default): the watch can add an amount, a category and optionally a recent payee, to the account you used last. Each one goes to the open budget like any other new transaction, and Change History names the watch. An encrypted budget takes them only after you unlock it in Tandem; until then the watch says **Saved · added when you unlock**. While this is off, the watch says **Quick add is off. Turn it on in Tandem under Settings › Watch.** While **Lock editing** is on, it says **Lock editing is on in Tandem. Turn it off to add from your watch.**
- **Send summary only after unlock** (on by default): with **Biometric unlock** on, the watch gets new numbers only after you unlock Tandem on your phone and shows **Locked** until then. Turn this off to let background syncs update the watch too. An encrypted budget always waits for you to unlock it.
- **Lead with an amount a day** (on by default): the watch leads with what's left split over the rest of the month, such as `$93 a day`. The days counted include today. When nothing is left, the amount isn't split across days. Turn this off to lead with the month's total.
- **Next bill on the glance** (off by default): shows the next bill under left to spend, as well as on the bills page.
- **Categories on the glance** (on by default): lists your pinned categories under left to spend. Turn this off to show only the headline. Complications can still show a category.

### Pinned categories

Under **Pinned categories**, tick up to 6 categories, in the order you pick them; once 6 are ticked, the rest are unavailable until you untick one. The list shows the open budget's categories for this month, without income or hidden categories. If it says **Open the budget once to pick its categories.**, open the budget so this device has the month.

With none picked, the watch shows your [Essentials](../features/categories.md#essentials), or else up to 6 categories with money budgeted this month.

## Privacy and encrypted budgets

Tandem protects your financial figures consistently across every widget and watch surface:

- **Hide budget amounts**: When **Hide budget amounts** is turned on in **Settings → Privacy and security**, Home Screen widgets, Lock Screen widgets, and watch surfaces automatically hide amounts and display a prompt to open Tandem instead. Chosen categories and accounts stay remembered so you do not have to reconfigure widgets when you turn amounts back on.
- **Encrypted budgets**:
  - **Android**: Widgets and background updates can refresh an encrypted budget only while **Schedule background sync** holds the background sync key on this device (or after you unlock the budget in Tandem). Watch quick-adds wait until you unlock the encrypted budget in Tandem.
  - **iOS**: Widgets and watch summaries respect your **Read while locked** / unlock state — while an encrypted budget is locked, widgets show **Locked. Open Tandem to unlock it.** and watch quick-adds apply once you unlock the budget in Tandem.
