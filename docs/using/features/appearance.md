# Appearance and alerts

![Tandem Household, Currencies, and Appearance screens](../../images/screenshots/features/household-currencies-light.webp)

## Themes and accent palettes

Open **Settings → Appearance** to change how Tandem looks and moves. Changes apply straight away.

- **Theme**: **System** (the default, following your device), **Light**, **Dark** or **Pure black**, a black background for OLED screens.
- **Color theme**: **Modern** (Tandem violet with soft lavender surfaces, the default), **Clarity** (calm green for everyday budgeting) or **Warm** (terracotta tones with a softer feel). Each shows a small preview in your current theme.
- **More accent colors**: **Lagoon**, **Cobalt**, **Orchid**, **Saffron** or **Rose**, used with the Modern surfaces.
- **High contrast** makes text, card edges, dividers and icon backgrounds easier to distinguish. Turn it on in **Settings → Appearance**. Your choice stays on when you change themes or restart the app.
- **Color vision**: adjusts status and chart colors for color blindness while leaving your chosen theme and accent in place. Choose **Default** (standard Tandem colors), **Red-green** (blue and orange tones for deuteranopia and protanopia), **Blue-yellow** (cyan and rose tones for tritanopia) or **Complete (monochrome)** (separates statuses by brightness for achromatopsia). Each option shows a preview of its positive, warning and negative colors in your current theme.
- **Background and motion**: the background is **Solid surface** (the default), **Soft gradient** or **Low-motion glow**, a soft glow in your accent color. **Pure black** always uses a solid black background.
- **Reduce motion**: follows your device's reduced motion setting until you switch it. Once you have, **Use device setting** appears and says whether reduced motion is on for your device. Tap it to follow the device again.
- **Budget layout**: **Comfortable** (the default) or **Compact**. **Compact** uses tighter spacing on the Budget screen so more category rows fit.

The **Appearance** row in Settings shows your theme and accent, such as `System · Tandem violet`.

Amounts shown on their own, such as balances, totals, amount fields, chart values and amount choices, use figures of equal width in every theme, so columns of amounts line up and a balance that changes doesn't shift sideways. A line that mixes an amount with other words may use equal-width figures throughout.

## In-app language picker

Open **Settings → Language** to pick a language for Tandem that's different from your device's. **Device language** follows the language set on the device. Each language is listed in its own name. Languages not fully translated show **Partial** with how much is done, and the rest shows in English.

Tandem is available in English, English (UK), Czech, Danish, German, Spanish, French, French (Canada), Italian, Norwegian Bokmål, Dutch, Polish, Portuguese (Brazil), Swedish, Telugu and Chinese (Simplified).

## Granular notifications and quiet hours

Open **Settings → Notifications** to choose which alerts you want. Alerts start off, except **Year in review**, which starts on so Tandem can remind you each December. Turn that switch off if you don't want the annual reminder. Turning an alert on asks for permission to send notifications if Tandem doesn't have it yet. Alerts on Home and in the app still show for anything that needs attention.

**Allow notifications** at the top shows whether your device lets Tandem send notifications. Switch it to change that in the system's notification settings. Where Tandem can't read that, it shows **Turn on** or a button to open the system **Settings** instead. While notifications are off, the alert switches below are dimmed and a note says they can't arrive until you turn on **Allow notifications**.

**Schedule background sync** comes next, because most alerts are checked after a background sync. For an encrypted budget it asks first, as under **Settings → Sync preferences**, and on iPhone and iPad it reads **Read while locked**. While it's off, a note says so and only these can be turned on, since Tandem also checks them while it's open:

- **Upcoming schedules**
- **New transactions to categorize**
- **Bank sync failures**
- **Count on the app icon** (iPhone and iPad)

Tandem checks schedules and new transactions once your budget has synced.

The other switches are dimmed until you turn background sync on. An alert that was already on can still be turned off. If your device stops Tandem from running in the background, a note says so, with a button to open the system settings: battery use set to **Restricted** on Android, or **Background App Refresh** turned off on iPhone and iPad.

### Where an alert opens

Tapping an alert opens the matching screen, also when Tandem was closed or locked: it waits behind the app lock. Sync, review and rejected-edit alerts open Sync Center. Bank sync failures open Bank connections. Upcoming schedules open Schedules. Card payments open Accounts. Overspending opens the Budget. Large transactions open Activity. Changes from other devices open Change history. New transactions to categorize open Review transactions. **Year in review** opens that budget's annual recap. The screen shown is the open budget's.

When you switch to another budget, the alerts about the first one leave your notification tray, so a tap never opens the wrong budget.

### Sync and safety

- **Sync reminders**: when background sync fails. If a newer Actual made the budget's encryption key in a way this version of Tandem can't read, the reminder says **Update Tandem**.
- **Needs review alerts**: when a change needs review.
- **Rejected edit alerts**: when Actual rejects an edit.
- **Changes from other devices**: after a background sync, when another device edited this budget. Devices are named as on [Household](household.md). Actual records devices, not people.
- **Bank sync failures**: when a linked account can't sync with its bank. Each failing account is announced once until it syncs again.

### Money

- **Upcoming schedules**: before a scheduled bill is due. Choose **1 day ahead**, **3 days ahead** (the default) or **7 days ahead**. Each payment is announced once. A skipped or moved payment is announced again for its new date. With several due, one alert names the first and counts the rest. A bill due today says so.
- **Break through Focus** (iPhone and iPad): shows while **Upcoming schedules** is on. Bills due today arrive as time-sensitive notifications.
- **Card payments due**: credit cards with a due day and a balance owed, as many days ahead as Upcoming schedules.
- **Year in review**: on the first app open during December, Tandem posts a dismissible reminder to see this budget's current-year recap. It posts once per budget per year and follows Quiet hours. A budget with [Year in review turned off](insights.md#turn-it-off) has no reminder and no switch for it.
- **Receipt photo clean-up**: when old receipt photos are deleted to keep within your [receipt photo settings](../bank-sync/receipt-scanning.md#receipt-photos). The alert opens the **Receipt photos** page.
- **Overspending alerts**: when a category goes over budget this month.
- **Subscription price went up**: when a subscription charges more than before. Each rise is announced once, and the alert opens Subscriptions.
- **New transactions to categorize**: when new transactions from the last two weeks come in without a category, in on-budget accounts. Transfers don't count. Turning it on doesn't announce what's already waiting. On iPhone and iPad, the alert has a **Categorize** action that opens Review transactions.
- **Count on the app icon** (iPhone and iPad): a badge with how many transactions need a category or approval.
- **Large transactions**: spending of at least the amount you pick from four steps, such as 100, 250, 500 (the default) or 1,000 in your budget's currency. Tandem checks the last three days, counts a split by its total, and never counts transfers. Turning it on doesn't announce what's already there.
- **Show details on all encrypted budgets**: shows only while an encrypted budget is open. When it's off, alerts from every encrypted budget leave out names and amounts and only say what kind of news it is, such as "A bill is due soon." When it's on, they can show names and amounts, and your device decides what shows on the lock screen.

When **Hide budget amounts** is on in [Privacy mode](../security/privacy-mode.md), Tandem notes that notifications leave amounts out.

### Quiet hours

Turn on **Quiet hours** to keep Tandem silent overnight. Choose **22:00 – 07:00**, **23:00 – 06:00** or **21:00 – 08:00**, shown in your device's time format. Tandem posts no alerts during quiet hours. Bills, card payments, large transactions, new transactions to categorize and bank sync failures that come up during quiet hours are announced once they end. Sync failures and changes from other devices during quiet hours aren't announced.

### Android notification channels

On Android, you can also turn each kind of notification on or off in the system's notification settings for Tandem:

- **Budget activity**: background budget sync and review alerts.
- **Added by automation apps**: each transaction an app such as Tasker adds, with **Undo**.
- **Backups**: progress while an automatic backup runs in the background.
- **Background sync**: shows while Tandem syncs your budget in the background.
- **Watch connection**: shows while Tandem keeps your watch connected over Bluetooth. It's silent and sits at the bottom of the shade.
- **Signing in**: shows while Tandem waits for you to [sign in with OpenID](../security/server-connections.md#openid-sign-in) in your browser. It's silent.

The **Backups** and **Background sync** notifications are silent and show only while Tandem isn't open.

## Permissions

**Settings → Permissions** lists, under **On this device**, the same permissions Tandem asks for when you first set it up, so you can allow one you turned down. Each shows **Allowed** or **Not allowed**, with **Allow** for any that aren't:

- **Notifications**: only for alerts you choose. Allowing doesn't turn any on.
- **Local network**: shows when your server, or its address on your home network, is on your local network. It lets Tandem reach it there.
- **Background sync**: on Android, set battery use to Unrestricted in App info so sync, backups and alerts run on time. On iPhone and iPad, turn on Background App Refresh so sync and backups run while Tandem is closed.

When nothing applies, it reads **Nothing to allow on this device.** Tandem asks for the camera and biometric unlock only when you first use them, and for Nearby devices only when you [link a watch](../widgets/index.md#linked-watches) on Android.
