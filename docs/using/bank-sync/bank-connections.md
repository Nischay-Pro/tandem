# Bank sync

![Bank connections with linked accounts, automatic syncing and the SimpleFIN provider](../../images/screenshots/pages/page-bank-connections-light.webp)

Tandem uses your Actual Budget server's built-in bank sync. Your bank credentials and tokens stay with your own Actual server and the provider you choose, never with Tandem's developer. Tandem links accounts, starts syncs and shows how each link is doing.

## Open Bank connections

Open **Bank connections** in any of these ways:

- The App Menu: **Bank connections** (_Link and sync_).
- The Accounts header menu: **Manage bank connections**.
- The **Manage bank connections** button at the bottom of the Accounts list.
- **Manage** under **Bank links** in [Sync Center](../sync-center.md).

The screen has three parts, top to bottom: **Linked accounts**, **Automatic syncing**, and one card per bank sync provider.

## Supported bank sync providers

Tandem supports all five bank sync providers Actual Budget offers:

- **SimpleFIN** (United States and Canada): set up with a SimpleFIN Bridge setup token. See [Set up SimpleFIN](#set-up-simplefin).
- **GoCardless** (European Union and United Kingdom): you sign in at your bank in the browser.
- **Enable Banking** (European Union and United Kingdom): you sign in at your bank in the browser.
- **Pluggy.ai** (Brazil): lists the accounts your Actual server can already see.
- **Akahu** (New Zealand): lists the accounts your Actual server can already see.

GoCardless and Enable Banking cover the United Kingdom, Austria, Belgium, Bulgaria, Croatia, Cyprus, Czechia, Denmark, Estonia, Finland, France, Germany, Greece, Hungary, Iceland, Ireland, Italy, Latvia, Liechtenstein, Lithuania, Luxembourg, Malta, the Netherlands, Norway, Poland, Portugal, Romania, Slovakia, Slovenia, Spain and Sweden.

### Providers for your country first

Tandem guesses where your banks are from the budget's currency and shows those providers first, under a heading for the regions they serve:

- US dollar or Canadian dollar: **SimpleFIN**.
- Euro, British pound, or the currency of another EU country (Czech koruna, Danish krone, Hungarian forint, Polish złoty, Romanian leu or Swedish krona): **GoCardless** and **Enable Banking**.
- Brazilian real: **Pluggy.ai**.
- New Zealand dollar: **Akahu**.

The rest wait under **Other countries**. Tap **Show** to see them and **Hide** to fold them away. A provider you already have a linked account with always shows at the top. If the currency doesn't point to a country, every provider is shown. For an Indian rupee budget no provider serves India, so all of them are under **Other countries**.

## Per-budget vs. server-level credentials

Providers need credentials before Tandem can list accounts:

- **Server-level credentials** are set up once in Actual's settings and shared by every budget on the server. GoCardless, Enable Banking, Pluggy.ai and Akahu are set up this way. Until they are, the card says _Not set up on your Actual server yet. Add it in Actual's settings._
- **Per-budget credentials** belong to one budget. A SimpleFIN token can be saved for **This budget only**, so each budget can reach its own banks.

Each provider card says whose credentials its accounts come from: _Accounts your Actual server can see_ or _Accounts from this budget's own credentials_. If the budget's own credentials stop working, the card says so and asks you to set them up again.

### Set up SimpleFIN

The **SimpleFIN** card has a **Setup token** row that shows whose token the budget uses: _This budget's own_, or _Your Actual server's, shared by every budget_.

1. Get a setup token from SimpleFIN Bridge.
2. On the **SimpleFIN** card, tap **Set up** (or **Change** on the **Setup token** row).
3. Paste it into **Setup token**.
4. Choose where it goes:
   - **This budget only**: other budgets keep their own bank access.
   - **All budgets on this server**: replaces the server's token for budgets without their own. Only an Actual server admin sees this choice. Everyone else sees _Saved for this budget only._
5. Tap **Save token**.

Your Actual server claims the token and keeps the access. Tandem doesn't store it. Once saved, Tandem loads the SimpleFIN accounts.

If SimpleFIN stops working, paste a new token the same way. To drop a per-budget token, tap **Remove this budget's token**. The budget then goes back to the server's token, if there is one.

Only the budget's owner or a server admin can change its bank credentials. If SimpleFIN rejects the token, the card says _SimpleFIN didn't accept the token. Get a new setup token and set it up again._

## Linking an account in Tandem

How you reach the bank account depends on the provider. Then you choose the budget account it syncs into.

### SimpleFIN, Pluggy.ai and Akahu

1. Tap **Show accounts** on the provider's card.
2. Tandem lists the accounts the provider shares, with the institution and balance when it has them. Tap the refresh button on the card to load them again.
3. Tap an account marked **Link**. An account that is already linked shows **Linked to** and the budget account's name instead.
4. [Choose the budget account](#choose-the-budget-account).

If the provider can't be reached, the card shows the reason and a **Check again** button. If it has no accounts, it says **No accounts found**.

### GoCardless and Enable Banking

These link in your browser, as Actual's web app does. Tap **Link a bank** on the provider's card. A full-screen sheet walks you through it:

1. **Country**: pick the country your bank is in.
2. **Find your bank**: search by name. Tandem shows up to 60 banks at a time — type more of the name to narrow a long list. If the provider lists no banks, tap **Choose another country**.
3. **Sign in at the bank**: Tandem opens the bank's page in your browser. Finish signing in there and choose which accounts to share, then come back to Tandem. Tandem picks up the accounts on its own. If you closed the page, tap **Open the bank page again**.
4. **Choose an account**: tap **Link** next to the account you want.
5. [Choose the budget account](#choose-the-budget-account).

Tandem waits up to 10 minutes for the bank sign-in. After that it says _The bank sign-in took too long. Try again._ If the bank didn't share any accounts, try again and choose at least one account at the bank.

### Choose the budget account

The **Link** dialog, titled with the bank account's name, lists your open budget accounts that aren't linked yet. Each row says whether the account is **On budget** or **Off budget**. Tap one, or create a new one with the bank account's name:

- **New on-budget account**.
- **New off-budget account**: for accounts you track but don't budget, such as investments.

### How Best match works

Tandem sorts the list so the budget account whose name best fits the bank account comes first. If the fit is close enough, it's marked **Best match**. Tandem never links on its own — you always pick.

The match compares the bank account's name and institution with each budget account's name:

- It ignores small words such as "account", "acct", "bank", "my" and "the".
- It treats "chequing" and "chk" as "checking", "sav" and "saving" as "savings", and "credit", "visa", "mastercard", "amex", "cc" and "mc" as "card".
- It allows small typos, such as "Sapphrie" for "Sapphire".
- When the bank account's name has four digits in a row (such as a card's last four) and the budget account's name contains them, that counts strongly toward the match.

## Linked accounts

**Linked accounts** lists every budget account linked to a bank. Each row shows the provider, the bank's name, and when it last synced: **Synced** and a date, **Not synced yet**, or **Last sync failed**. A colored mark shows its state, here, on the Accounts list and in Sync Center:

- **Linked to a bank** (green): synced within the last three days.
- **Bank sync is behind** (amber): hasn't synced in more than three days, or never.
- **Bank sync failed** (red): the last sync failed.

On the Accounts list, an amber mark with up and down arrows takes the place of the green or amber one while the account's imports look reversed. See [Amounts with the wrong sign](#amounts-with-the-wrong-sign).

Tap **Sync linked accounts** to download new transactions for all of them now.

### Relink or unlink an account

Tap a linked account. If its last sync failed, the reason is shown at the top. Then choose:

- **Sign in at the bank again** (GoCardless, Enable Banking) or **Link to a different bank account** (other providers): keeps this budget account and its history and points it at a bank account. Sign in again in the browser, or pick the bank account marked **Use this** on the provider's card.
- **Unlink**: stops syncing. Transactions already imported stay, and you can link it again later. Tandem asks you to confirm.

## Automatic syncing

**Automatic syncing** sets how often linked accounts download new transactions. It is Actual's own setting, so it is shared with Actual's web app and your other devices.

1. Tap **Sync accounts**.
2. Choose **Never**, **Every 12 hours**, **Every day** or **Every week**.
3. Or choose **Custom interval**, enter a number under **Every**, pick **minutes**, **hours**, **days** or **weeks**, and tap **Save**.

Actual syncs at most every 15 minutes, so a shorter custom interval is raised to 15 minutes.

While Tandem is open, it checks about once a minute and syncs once any linked account hasn't synced in this long. If [Schedule background sync](#configurable-sync-intervals) is on, background sync also runs bank sync when it's due, even while Tandem is closed. Each interval gets one try, even when a bank keeps failing. Automatic bank sync follows the **Sync over** choice and pauses while [read-only](../security/app-lock.md#lock-editing-read-only-mode) is on.

## Review new bank transactions

Turn on **Review new bank transactions**, under **Sync accounts**, to look at each new bank-synced transaction before you count it as done. Bank sync then adds `#unreviewed` to the end of its notes, and it waits under [To approve](../features/accounts.md#to-approve) on its account.

- Only transactions bank sync adds get the tag. Ones matched to a transaction already in the account don't, and neither does the history a sync brings in right after you link an existing account.
- This is Actual's own setting, shared with Actual's web app and your other devices. The tag is part of the notes, so it syncs everywhere and shows in Actual too.

## Amounts with the wrong sign

Some banks send amounts the other way round, so purchases arrive as money coming in. After bank sync or a statement import, the account screen checks the account's imports from the last 60 days and warns when they look reversed:

- "Most recent imports into Card are money coming in, so your bank may be sending purchases with the wrong sign." This is for a credit card with no transactions entered by hand to compare with.
- "Most recent imports into Checking have the opposite sign to the same payees entered by hand." Tandem compares each import with transactions you entered for the same payee in this account over the last year.

To avoid false alarms, Tandem needs at least 5 imports, and 80% of them must look reversed. When at least 3 imports can be compared with what you entered by hand, that comparison decides, so a card that mostly gets refunds you also record by hand isn't flagged. Payees you've entered with both signs don't count. Transfers, splits, starting balances and reconciled transactions are left out.

Nothing changes until you confirm:

1. Tap **Review** on the notice.
2. Tandem asks **Reverse imported amounts?** and says how many imported transactions it will change.
3. Leave **Reverse future imports too** on to save the choice for this account ("Saved for this account").
4. Tap **Reverse signs**.

Tandem then says how many amounts it reversed, with **Undo**. Undo reverses them back and turns the saved setting off again.

Close the notice to stop asking about these imports. Tandem remembers this on this device, and warns again only when newer imports look reversed. In read-only mode the notice shows without **Review**.

So the warning isn't missed, it also shows outside the account screen:

- On the **Accounts** list, the account's icon gets an amber mark with up and down arrows, read out as "Amounts may be reversed". A red mark for a failed bank sync takes its place.
- When a sync or import brings in amounts that look reversed, the **Accounts** list and **Bank connections** show a line such as "1 account may have reversed amounts." **Review** opens the account. With more than one account, it opens the first, and the count goes down as you fix each. Close the line to hide it.

Both go away once the account's notice is resolved or closed.

### Where the setting is saved

- **Statement imports**: Actual's own per-account **Flip amount** setting for CSV and QIF files, shared with Actual's web app. See [Statement imports](statement-imports.md#spending-shown-as-positive).
- **Bank sync**: Actual has no setting for this, so Tandem keeps it with its own encrypted planning details for the account. With the [extension service](../sync-center.md#extension-sync) running, it syncs to your other Tandem devices. Without it, it stays on this device. Tandem's bank sync, in the app and in background sync, reverses each amount as it arrives, including the account's first sync.

> **Note:** Only Tandem reads the bank sync setting. A bank sync started in Actual's web app, by hand or on its own schedule, does **not** reverse amounts: they arrive with the bank's signs, wrong again. Sync that account from Tandem, or reverse those imports when Tandem warns about them.

## Other ways to sync

- Pull down on the Accounts list.
- Tap **Sync linked accounts** on Bank connections.
- Tap **Try again** in [Sync Center](../sync-center.md). It retries bank sync when a linked account's last sync failed.

None of these run while read-only is on.

Bank sync runs on your Actual server, so your Actual budget rules apply to new transactions as usual. To check them one by one, turn on [Review new bank transactions](#review-new-bank-transactions).

## Configurable sync intervals

Under **Settings → Sync preferences**:

- **Sync while a budget is open**: check for server changes when you open a budget or come back to Tandem, then every minute while it's open.
- **Schedule background sync**: sync about every six hours, even when Tandem is closed. For an encrypted budget, see [Encrypted budgets](#encrypted-budgets) below. If the device no longer has the budget's password (for example, after it changed in Actual), background sync stops and Tandem asks you to turn it on again. Devices that can't sync in the background say so instead.
- **Sync over**: the network automatic syncs use: **Wi-Fi**, **Mobile data**, or **Both**. Hotspots and metered Wi-Fi count as mobile data.

Manual **Sync now** and on-demand bank syncs are always available on any connection. **Sync Center** at the bottom opens [Sync Center](../sync-center.md).

On Android, a sync that runs while Tandem is closed shows a silent progress notification in the **Background sync** channel. Turn that channel off in Android's notification settings to hide it.

### Planning details sync

**Planning details sync** chooses where this device shares savings goals, debt details and other [Tandem extension](../tandem-extension.md) records. Each device chooses for itself, and the choice isn't shared:

- **Off**: planning details stay on this device.
- **Tandem Extension Sync** (the default): through your server, when it runs Tandem Extension Sync.
- **WebDAV folder**: through the same folder and password as [WebDAV folder](backups.md#webdav-automatic-backup-upload), without the extension service. If it isn't set up yet, choosing it opens the setup.
- **iCloud Drive or Files folder** (iPhone and iPad) or **Folder on this device** (Android): through a folder you pick, which your cloud storage keeps in step.

See [Sync through a shared folder](../tandem-extension.md#5-sync-through-a-shared-folder). Changing the choice syncs straight away.

Planning sync runs with each budget sync, so it follows **Sync over** too. With **Schedule background sync** on, background sync shares planning details through the same choice while Tandem is closed, so widgets and reminders see changes from your other devices. It skips planning details while [read-only](../security/app-lock.md#lock-editing-read-only-mode) is on, before the device is first unlocked after a restart, or when its time runs short, and leaves them for the next sync in the app.

### Encrypted budgets

For an end-to-end encrypted budget, the switch is **Schedule background sync** on Android and **Read while locked** on iPhone and iPad. When it's off, the budget syncs only while it's unlocked. Unlock the budget before turning it on.

1. Turn the switch on.
2. Tandem asks **Sync while locked?** (Android) or **Read while locked?** (iOS). It explains that it keeps the budget's password in this device's protected storage (the Keychain on iOS) so background sync can open it. On iOS, Siri and Shortcuts can read it too. The budget stays encrypted on the server, but anyone who gets into this device and its apps could open it.
3. Tap **Allow on this device**, or **Keep it off**.

Turning the switch off removes the saved password from the device. See also [App lock](../security/app-lock.md#how-encrypted-budgets-behave-offline-and-in-background-sync).

While it's on, a **Show amounts in widgets** switch appears. It lets widgets open the budget with the saved password. App lock and **Hide budget amounts** still hide amounts. It starts off each time you allow access.

## Troubleshooting bank connection failures

Turn on **Settings → Notifications → Bank sync failures** to be alerted when a linked account can't sync. Tap a failed account on Bank connections to see why, in plain words:

- **The bank needs you to sign in again** (`ITEM_LOGIN_REQUIRED`, `INVALID_ACCESS_TOKEN`): your bank session expired, which is common every 90 days with EU and UK open banking. For GoCardless and Enable Banking, tap **Sign in at the bank again**. For other providers, reconnect it in Actual's web app, or link a different account.
- **The bank asked to wait before syncing again** (`RATE_LIMIT_EXCEEDED`): wait, then sync again.
- **The bank needs attention** (`ACCOUNT_NEEDS_ATTENTION`): sign in to your bank's website or app, clear the notice or accept new terms, then sync again.
- **The bank no longer shares this account** (`NO_ACCOUNTS`, `ACCOUNT_MISSING`): sign in again and make sure the account is still shared, or unlink it if the account was closed.
- **A transaction from the bank couldn't be read** (`UNREADABLE_TRANSACTION`): Tandem skips that account's sync so nothing wrong is saved. Try again later. If it keeps happening, sync it from Actual's web app.

Other messages you may see:

- _Couldn't reach (provider) through your Actual server._ The provider or your server didn't answer. Tap **Check again**.
- _(Provider) isn't set up on your Actual server yet._ Add the provider in Actual's settings.
- _Sign in to your Actual server again, then try the bank connection._ Your Actual sign-in expired.
- _Couldn't load linked accounts_ or _Couldn't load the sync schedule_: tap **Try again**. If a list was loaded before, Tandem keeps showing it.
