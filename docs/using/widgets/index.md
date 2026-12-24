# Widgets and watches

![Watch settings for quick add, the summary after unlock and what the glance shows](../../images/screenshots/pages/page-watch-light.webp)

For anyone checking budget balances from their Home Screen, Lock Screen, cover display, or wrist, and logging quick expenses without opening the full app.

- [Android widgets](android.md)
- [iOS widgets](ios.md)
- [Wear OS app](wear-os.md)
- [Apple Watch app](apple-watch.md)

The **Net worth** and **Monthly spending** widgets count the way Home does, so they follow [What counts in totals](../features/settings.md#what-counts-in-totals). Left to spend, ready to assign and the watch show the budget's own figures, as in Actual, with changes still waiting to sync already counted, transactions, new categories and moves between groups included, as the app counts them, except amounts that need review or have an [unknown status](../sync-status.md#change-statuses). Before the budget's first sync, they count in your phone's currency, as the app does. When an account's currency has no exchange rate, **Net worth** leaves it out and says so, for example "Leaves out CAD until you add a rate", as Home does. **Monthly spending** compares this month so far with last month through the same day, as [Spending trends](../features/insights.md) does, for example "$40.00 less than this time last month", so early in the month it isn't set against a whole month.

## Watch settings

**Settings → Watch** shows on any Android device with Bluetooth, linked or not, and on iPhone once an Apple Watch is paired. The same page serves Wear OS and Apple Watch. On Android, its row in Settings reads **Link a watch** until a watch is linked, then how many are linked. Your watch shows what's left to spend and your next bills, and adds transactions through Tandem on this device. Nothing on the watch signs in or keeps a copy of your budget.

- **Quick add from the watch** (on by default): the watch can add an amount, a category and optionally a recent payee, to the account you used last. Each one goes to the open budget like any other new transaction, and Change history names the watch. An encrypted budget takes them only after you unlock it in Tandem. Until then the watch says **Saved · added when you unlock**. While this is off, the watch says **Quick add is off. Turn it on in Tandem under Settings › Watch.** While **Lock editing** is on, it says **Lock editing is on in Tandem. Turn it off to add from your watch.**
- **Send summary only after unlock** (on by default): with **Biometric unlock** on, the watch gets new numbers only after you unlock Tandem on your phone and shows **Locked** until then. Turn this off to let background syncs update the watch too. An encrypted budget always waits for you to unlock it.
- **Lead with an amount a day** (on by default): the watch leads with what's left split over the rest of the month, such as `$93 a day`. The days counted include today. When nothing is left, the amount isn't split across days. Turn this off to lead with the month's total.
- **Next bill on the glance** (off by default): shows the next bill under left to spend, as well as on the bills page.
- **Categories on the glance** (on by default): lists your pinned categories under left to spend. Turn this off to show only the headline. Complications can still show a category.

### Linked watches

On Android, **Linked watches** lists each Wear OS watch linked to this device, with when it was linked and when it last connected, or **Not connected yet**. Watches are named **Watch 1**, **Watch 2** and so on, each taking the lowest number not in use. To stop a watch getting your budget, tap **Unlink**, then **Unlink** again to confirm. Tandem tells the watch the next time it connects, and the watch then forgets your budget and any transactions still waiting to send. Until then the watch stays listed as **Unlinking**, Tandem never adds what it sends, and Tandem keeps listening for it for up to 7 days. If no other watch is linked, the notification says **Waiting to tell your watch it was unlinked** meanwhile. To stop waiting, tap the × beside that watch, then **Forget** to confirm. The watch then asks to be linked again the next time it connects. The watch needs linking again before it shows anything.

To link a watch, choose **Link a watch**:

1. Allow **Nearby devices** when asked. Tandem says why first, and uses it only to talk to your watch over Bluetooth. Once Android won't ask again, the first tap on **Allow Nearby devices** goes straight to App info, and **Open settings** does the same after that. If Bluetooth is off, **Turn on Bluetooth** opens Bluetooth settings, and linking carries on once it's on.
2. On the watch, open Tandem and tap **Link phone**. It shows a QR code.
3. Point this device's camera at the QR code. If the watch shows a code instead, or the camera can't be used, tap **Enter code instead** and type the 8 characters, which come in two groups of 4. A code typed before the watch asks for it is kept, and Tandem sends it as soon as the watch asks.
4. Tandem shows **Checking with your watch…**, then **Watch linked.** Tap **Done**.

Tandem takes a QR code only while the watch is asking for one, and never takes the same QR code twice, as the watch shows a new one for every try. If something goes wrong, Tandem says what to do next, such as checking the code or keeping the watch close. While Tandem is open on this page, the list updates by itself for two minutes after you open it or link a watch, as long as a watch is still to connect or to hear it was unlinked. After 3 wrong codes or scans, tap **Try again** on the watch, then **Start again** here. If this device shows **Watch linked.** but the watch says linking failed, unlink the watch here, then link it again.

:::note

Tandem never scans for devices and doesn't use your location. A watch links only after you show its QR code or type its code here.

:::

### Pinned categories

Under **Pinned categories**, tick up to 6 categories, in the order you pick them. Once 6 are ticked, the rest are unavailable until you untick one. The list shows the open budget's categories for this month, without income or hidden categories. If it says **Open the budget once to pick its categories.**, open the budget so this device has the month.

With none picked, the watch shows your [Essentials](../features/categories.md#essentials), or else up to 6 categories with money budgeted this month.

## Privacy and encrypted budgets

Tandem protects your financial figures consistently across every widget and watch surface:

- **Hide budget amounts**: When **Hide budget amounts** is turned on in **Settings → Privacy and security**, Home Screen widgets, Lock Screen widgets, and watch surfaces automatically hide amounts and display a prompt to open Tandem instead. Chosen categories and accounts stay remembered so you do not have to reconfigure widgets when you turn amounts back on.
- **Encrypted budgets**:
  - **Android**: Widgets and background updates can refresh an encrypted budget only while **Schedule background sync** holds the background sync key on this device (or after you unlock the budget in Tandem). Watch quick-adds wait until you unlock the encrypted budget in Tandem.
  - **iOS**: Widgets and watch summaries respect your **Read while locked** / unlock state. While an encrypted budget is locked, widgets show **Locked. Open Tandem to unlock it.** and watch quick-adds apply once you unlock the budget in Tandem.
