# Settings reference

![Settings with search and the General group: appearance, language, notifications and more](../../images/screenshots/pages/page-settings-light.webp)

Every section of **Settings**, in the order the app shows them, and where each one is explained. In Minimal mode, Settings is a tab. In Advanced mode, tap the menu button, then **Settings** at the top of the App Menu.

On a tablet, an iPad or an unfolded foldable, the page you open shows beside the list, and its row stays marked.

## Search settings

Type in **Search settings** at the top to find a setting by name, by the words under it, by its section, or by a related word, such as `month`, `backup`, `biometric`, `payday`, `read-only` or `wi-fi`. Search covers every row on the Settings page and the sections, switches and rows on the pages it opens, such as **High contrast** in **Appearance** or **Open-source licenses** in **About**. A row only some devices show, such as **Count on the app icon**, is found only on those devices, and **Show amounts in widgets** and the other rows for encrypted budgets only while one is open. Every word you type must match, whatever its accents. Titles that start with your first word come first, then titles that hold it. Tap a result to go to that setting. A page, such as **Appearance**, opens. A row that opens its own picker, such as **Language** or **Getting started**, opens it. Any other setting, such as **Month starts on** or **High contrast**, clears the search or opens its page, then scrolls to the row, lights it up for a moment and moves focus to it, so TalkBack and VoiceOver read it out. Focus lands on the row’s own switch or button, so pressing Enter on a keyboard uses it. While **Reduce motion** is on, the page jumps to the row instead of scrolling. A row that only shows while a switch is on, such as **Save to** under **Automatic backups**, takes you to that switch or picker while it’s off. A row that needs something to act on, such as **Sign in again**, takes you to its section until it shows. When nothing matches, Tandem says **No settings match**.

## Sample data

While the sample budget is open, a **Sample data** card comes first. The sample is a made-up household that stays on this device, never syncs and can't be changed. The Budget tab and **Switch budget** say so too. Connecting to a server removes the sample, and the sign-in page tells you before it does.

- **Remove sample** deletes it and goes back to the start.
- **Connect to Actual** opens the server address screen so you can sign in to your own server.

The **Budget and sync** section and **Receipt photos** don't show for the sample.

## General

- **Appearance**: theme, accent color, background, motion and budget layout. The row shows your theme and accent. See [Appearance and alerts](appearance.md#themes-and-accent-palettes).
- **Language**: see [Appearance and alerts](appearance.md#in-app-language-picker).
- **Notifications**: see [Appearance and alerts](appearance.md#granular-notifications-and-quiet-hours).
- **Permissions**: see [Appearance and alerts](appearance.md#permissions).
- **Personalize Home**: sections, order and goals. See [Home](home.md#personalize-home).
- **Advanced**: switch between Minimal and Advanced mode. See [Navigation and layouts](navigation.md#minimal-mode-vs-advanced-mode).
- **Balance after saving**: on by default. See [Navigation and layouts](navigation.md#balance-after-save-toast).
- **Keep my category over rules**: on by default. When it's off, Actual's rules can change the category you picked when you add a transaction.
- **Reset personalization**: shows once you've personalized this budget. See [Home](home.md#reset-personalization).

## Start and new transactions

- **Open on**: the tab Tandem opens on: **Home**, **Budget**, **Accounts**, **Activity** or **Reports**. Accounts and Reports are tabs only in Advanced mode. If the tab you chose isn't shown, Tandem opens on Home.
- **New transactions go to**: the account a new transaction starts in. **The last account used** is the default, or pick an open account. If that account is closed or removed, Tandem goes back to the last account used. Adding a transaction from an account's page always starts in that account.

## Reports and insights

Spending trends and custom reports use this month.

- **Month starts on**: the day each month starts, from **The 1st (calendar month)** to the 28th. Use it for a budget that runs from payday to payday.
- **Start on a weekday**: a month that would start on a Saturday or Sunday starts on the Friday before.

A month is named after the month it starts in. With **The 25th**, "November" runs from 25 November to 24 December. Actual's budget months are always calendar months, so this setting only changes how Tandem counts spending. Budgeted amounts, what's left and **Ready to assign** stay Actual's.

Figures a day, days left and pacing for the current budget month count the spending month you're in today. With **The 25th**, on 21 December that's 25 November to 24 December, so 4 days are left. The same days show on the Budget tab, category insights, Home, the forecast and your watch. Other months show no figure a day.

"This month" is always the month you're in today. On 10 December with **The 25th**, this month's spending runs from 25 November, and from 25 December it starts again. Insights, reports, the assistant, widgets and the watch all count it the same way. Insights name the month they count, so on 10 December the December budget's spending trends read "November".

## Budget and sync

These rows show only for your own budgets, not the sample.

- **Budget preferences**: the row reads "Currency, start of week, planning and what counts in totals". See [below](#budget-preferences).
- **Manage payees**: see [Payees](payees.md).
- **Budget rules**: see [Rules](rules.md).
- **Tags**: see [Tags](tags.md).
- **Sync preferences**: see [Bank sync](../bank-sync/bank-connections.md#configurable-sync-intervals).
- **Server and device**: the row shows your server's address. See [Server and device](../security/server-and-device.md).

## Budget preferences

- **Currency and calendar**: reads **Uses Actual budget settings** when a budget is open, or **Device locale fallback** without one. The **Currency** comes from the **Selected Actual budget**, or follows the device locale without one. It reads **None** when the budget has no currency set.
- **How amounts look**: with a budget open, every amount follows the budget's **Currency** and **Formatting** settings in Actual, exactly as Actual shows them: the number format, **Hide decimal places**, the currency symbol, its placement and the space beside it. This covers budget screens, reports, widgets, the watch and notifications. A budget with no currency shows no symbol, and one with no number format set uses 1,000.33, as Actual does, whatever your device's language. Tandem follows the device locale only before a budget's settings have synced.
- **Start of week** always follows the device locale.
- **Budget type**: shows while a budget is open. Switch between **Envelope** and **Tracking**. Tandem asks first and says what changes. Your amounts for the other type are kept and come back if you switch again.
- **Planning**: **Available category amounts** for an envelope budget, or **Remaining category amounts** for a tracking one, read **From Actual**: what each category has left is worked out the same way Actual does.
- **Roll overspending into next month** (envelope) or **Roll the balance into next month** (tracking): set **Per category**. Turn it on for a category from its page in Budget.
- **What counts in totals**: a heading above the **Net worth** and **Spending** cards, shown while a budget is open. See [What counts in totals](#what-counts-in-totals).

Under Planning, a note explains rollover. For an envelope budget: "Unused money stays in its category. Rollover only changes where overspending comes from." For a tracking budget: "With rollover, a category's leftover or overspending carries forward. Without it, each month starts fresh."

### What counts in totals

At the bottom of Budget preferences, under the **What counts in totals** heading, choose which accounts make up net worth and what counts as spending. The choices belong to the budget, so your other devices with Tandem Extension Sync use them too. Every switch starts on, which is how Actual counts, so Tandem's totals match Actual's.

**Net worth** leaves out the accounts of a type you turn off. Tandem works out each account's type from its name, from the pension plan it's linked to, and from the coins it holds. Change it with **Type** in [Account options](accounts.md#account-options).

- **Retirement accounts** (on): accounts set to **Retirement** or linked to a pension plan such as a 401(k), IRA or RRSP. An account linked to a health, home or savings plan, such as an HSA, FSA, TFSA or ISA, keeps its own type.
- **Crypto** (on): accounts set to **Crypto** or holding only coins. An investment or retirement account that also holds coins stays in its own type.
- **Investments** (on): accounts set to **Investment**.
- **Loans and mortgages** (on): what you owe on accounts set to **Loan** or **Mortgage**. Credit cards always count.

**Spending**:

- **Contributions and loan payments** (on): categorized transfers to off-budget accounts, such as retirement contributions and loan payments, count as spending in their category.
- **Hidden categories** (on): spending in categories hidden in the budget counts.

These choices change Home, the account list's net worth, the Spending, Income, Budgeted vs spent, Net worth and Money flow reports, the Currencies net worth, Spending trends, Spending forecast, the monthly review, What if, Extra money, Household, the **Net worth** and **Monthly spending** widgets, and what Shortcuts, Gemini and other automation apps hear was spent. Custom reports, dashboards and the budget itself always follow Actual's own rules, as in Actual. An info box below the switches repeats that every switch on is Actual's default.

## Privacy and security

- **Privacy and security**: app lock, encryption and hidden amounts. See [App lock](../security/app-lock.md) and [Privacy mode](../security/privacy-mode.md).
- **Planning recovery key**: shows when extension sync is on and the budget isn't encrypted in Actual. It reads **Add another device to your synced planning** once you've saved the key. Until then it reads **Not saved yet. Keep it somewhere safe in case you lose this device**, marked **Needs attention**. While this device waits for another device's key, it reads **Needs your recovery key**, also marked. Tap it to open the **Planning recovery key** page, where you see or enter the key, save it, and start over without it. See [Planning recovery key](../security/app-lock.md#planning-recovery-key).

## Your data

- **Export and backup**: backups, restore and exports. See [Backups and export](../bank-sync/backups.md).
- **Import from another app**: migrate history from YNAB4, YNAB, Mint, Monarch, Simplifi, or Firefly III on this device. See [Import from another app and Start fresh](../bank-sync/migrations.md#import-from-another-app).
- **Start fresh**: clone your current budget with today's balances and no old transactions. See [Import from another app and Start fresh](../bank-sync/migrations.md#start-fresh).
- **Local data and storage**: see [below](#local-data-and-storage).
- **Receipt photos**: shows for your own budgets. The row sums up what Tandem keeps, such as **Greyscale · Kept until you delete them**, then how many photos the budget has and the space they take. With photos off it reads **Photos aren’t kept**. Tap it to open the **Receipt photos** page. See [Receipt scanning](../bank-sync/receipt-scanning.md#receipt-photos).

### Local data and storage

This page shows the copy of the open budget saved on this device:

- **Cached records**: how many records are saved here and **Available offline**.
- **On this device**: the number of **Transactions**, **Accounts**, **Payees**, **Categories and groups** and **Budget months**, which add up to the cached records. Transactions are counted as in Actual and as Activity counts them: each part of a split counts, the split itself doesn't, and deleted ones are left out. Then the **Pending changes** waiting to sync, and what **Needs review**. When other changes need attention, such as an edit Actual rejected, they're counted too. The card's subtitle says whether the copy is **Ready**, **Syncing**, **Not synced** yet or **Needs attention**.
- When edits haven't been sent yet, Tandem notes that **Pending edits stay on this device.**

Under **Storage**, **Remove from this device** deletes this device's copy, including any saved password for it. Your budget in Actual isn't changed, and you can download it again from your server.

1. Tap **Remove from this device**.
2. If this budget has changes that haven't synced, Tandem asks you to sync or resolve them first and doesn't let you remove it yet. If it can't tell whether every change was sent, it says so and lets you decide.
3. If it holds Tandem extras, such as goals or debt details, that aren't saved anywhere else, including any you keep private, Tandem says what would be lost and offers **Back up first**.
4. Tap **Remove**. Tandem goes back to the budget list.

### Delete from server

Under **Server**, **Delete from server** removes the shared copy from Actual. It shows while you're signed in and the budget isn't read-only.

1. Tap **Delete from server**.
2. Tap **Back up first** if you might need the budget again. Actual can't restore it. If the budget has plans saved only on this device, such as goals or debts, Tandem says you'd lose them, because they're deleted from this device too. The backup includes them. Tandem also says so when changes here may not have reached Actual, because your other devices would never get them.
3. Type the budget's name to confirm. Case and spaces around it don't matter.
4. Tap **Delete**.

Other devices can no longer sync the budget, though copies already saved on them may remain. Tandem keeps this device's copy as a dated backup and goes back to the budget list.

## Automation and connections

- **Automation**: see [Automations](../automations/index.md).
- **Connected services**: see [below](#connected-services).
- **Watch**: on Android, shows on any device with Bluetooth, to link and unlink Wear OS watches. On iPhone, it shows once an Apple Watch is paired. See [Widgets and watches](../widgets/index.md#watch-settings).

### Connected services

Tandem only contacts services other than your Actual server when you turn them on. Each is off by default, and the row in Settings lists which are on.

- **Show bank logos**: downloads each linked bank's logo from that bank's website. The bank can see that your device asked, but nothing about your budget.
- **Fetch exchange rates**: downloads daily reference rates for your budget's currencies from Frankfurter, a free, open-source service. Only currency codes and dates are sent. While it's on, **Custom Frankfurter server (optional)** lets you use your own server: enter an `https://` address, or `http://` on your local network, ending in `/v2`, and tap **Use this server**. Leave it empty to use the public one.
- **Look up investment prices**: looks up the latest delayed price of each holding's ticker from Yahoo Finance. Only tickers are sent, never amounts or account details.
- **Look up crypto prices**: looks up the price of each coin you track from CoinLore, a free crypto data service. Only coin IDs and search text are sent, never amounts or account details. See [Crypto](crypto.md#prices).

**What's shared** sums up what each one sends. **Every service Tandem contacts** lists each service Tandem can reach and when, the same list as in **About, help, and licenses**. See [Accounts](accounts.md) for where exchange rates and investment prices are used.

## Support

- **Getting started**: three quick tips: **Tap a category** to see its activity and change what's assigned, **Add a transaction**, which is saved on this device first and then synced, and **Sync with Actual** by pulling down on Budget or tapping the cloud.
- **About, help, and licenses**: see [below](#about-help-and-licenses).

### About, help, and licenses

This row opens **About and help**:

- The app's **Version**, and a note that your budget stays on this device and works offline. Tandem isn't affiliated with, endorsed by or supported by Actual Budget.
- **Project**: **Supported Actual servers**, the oldest and newest Actual release this version of Tandem works with, and the **Open-source license**, GNU AGPL-3.0-or-later.
- **Services Tandem connects to**: every service Tandem can contact, and when. **Your Actual server** always, which is also how bank sync runs. **Tandem Extension Sync** only if your server runs it and planning details sync through it. **Frankfurter**, **Yahoo Finance**, **CoinLore** and **Bank websites** only if you turn them on in Connected services. **Your WebDAV server** only if you set up a WebDAV folder. **Pages in your browser** only when you tap something that opens one, such as OpenID sign-in, linking a bank or **Share feedback**. Nothing else is contacted, and there's no tracking or analytics.
- **Crash reports**: see [below](#crash-reports).
- **Open-source licenses**: opens **Licenses**, the libraries, models and merchant icons Tandem uses, with their licenses. Search by library, icon, license or source. Each icon lists where it came from.

### Crash reports

If Tandem crashes, it saves a report on this device under **About, help, and licenses → Crash reports**. Nothing is sent. Tap **Share latest crash report** to send it yourself, or **Delete crash reports** to remove them. With no reports, it reads **No crash reports**.
