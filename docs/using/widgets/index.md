# Widgets & watches

For anyone checking budget balances from their Home Screen, Lock Screen, cover display, or wrist, and logging quick expenses without opening the full app.

- [Android widgets](android.md)
- [iOS widgets](ios.md)
- [Wear OS app](wear-os.md)
- [Apple Watch app](apple-watch.md)

## Watch settings

Configure how your watch behaves in Tandem under **Settings → Watch**:

- **Quick add from the watch**: Turn quick-adding transactions from the watch on or off.
- **Send summary only after unlock**: When **Biometric unlock** is enabled, the watch receives fresh numbers only after you unlock Tandem on your main device and shows **Locked** until then. Turn this off if you want background syncs to update the watch automatically. _(Encrypted budgets always wait until you unlock them.)_
- **Lead with an amount a day**: Shows what is left split across the remaining days of the month first (for example, `$93 a day`). Turn this off to lead with the month’s total instead.
- **Next bill on the glance**: Shows the next upcoming bill directly under your left-to-spend headline in addition to the bills page.
- **Categories on the glance**: Lists your pinned categories under the headline. Turning this off keeps the glance minimal while complications can still follow individual categories.
- **Pinned categories**: Pick up to **6 categories** in the exact order you want them on the watch. If you do not pick any, the watch shows the categories you pinned on Budget, or else the first 6 categories with money budgeted this month.

## Privacy and encrypted budgets

Tandem protects your financial figures consistently across every widget and watch surface:

- **Hide budget amounts**: When **Hide budget amounts** is turned on in **Settings → Security and privacy**, Home Screen widgets, Lock Screen widgets, and watch surfaces automatically hide amounts and display a prompt to open Tandem instead. Chosen categories and accounts stay remembered so you do not have to reconfigure widgets when you turn amounts back on.
- **Encrypted budgets**:
  - **Android**: Widgets and background updates can refresh an encrypted budget only while **Schedule background sync** holds the background sync key on this device (or after you unlock the budget in Tandem). Watch quick-adds wait until you unlock the encrypted budget in Tandem.
  - **iOS**: Widgets and watch summaries respect your **Read while locked** / unlock state — while an encrypted budget is locked, widgets show **Locked. Open Tandem to unlock it.** and watch quick-adds apply once you unlock the budget in Tandem.
