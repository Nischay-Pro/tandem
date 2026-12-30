# Connect to your budget

![Welcome screen with Connect to Actual and Try with sample data](../../images/screenshots/pages/page-welcome-light.webp)

After installing Tandem on any device, connect it to your Actual server. Setup has four numbered steps, **Server**, **Sign in**, **Budget** and **First sync**, shown at the top of each screen. Two optional screens follow: permissions and personalizing Tandem.

The language button at the top of the welcome and setup screens changes the app's language.

## Start

The welcome screen offers:

- **Connect to Actual**: starts setup with your server address.
- **Try with sample data**: explore a made-up budget without a server. See [Try sample data](#try-sample-data).
- **How Tandem works**: opens a short guide.

If you were signed out, for example because the server ended your session, the welcome screen says why.

Once setup is done, Tandem opens to your budget every time, even after the app was closed mid-task or the device restarted. It reads its settings first. If they can't be read yet, it keeps trying, shows **Couldn’t load app settings. Try again.** with **Try again**, and waits instead of starting setup again. The logo on the welcome screen breathes a few times as it opens and then rests, and stays still with reduced motion.

## Enter your server address

1. On **Connect to your server.**, type the address you use for Actual into **Server URL**, such as `budget.example.com` or `192.168.1.20:5006`.
2. Tap **Continue**.

Tandem fills in the start of the address for you. Home network addresses (such as `192.168.x.x`, `10.x.x.x`, `localhost` or a private IPv6 address) get `http://`. Everything else gets `https://`. Type `http://` or `https://` yourself to choose.

While you type:

- Up to three suggestions appear: addresses you used before (**Used before**) and the completed address (**Secure connection** or **Home network address**). Tap one to use it. Tandem remembers your last five addresses.
- A lock icon shows whether the address uses HTTPS.
- If what you typed can't be an address, Tandem says so and **Continue** stays off.
- A public address over plain HTTP shows **Use HTTPS to protect budget data on public networks.**

On Android 17 and later, Tandem asks for local network access when you continue with an address on your home network.

If you change the address and then leave without signing in, Tandem puts back the address of the server you're signed in to.

### Custom headers

If a login page sits in front of your server, such as Cloudflare Access or Authelia, Tandem can't fill it in. Ask whoever set it up for a service token instead.

1. Turn on **Custom headers** on the server screen. **Do I need these?** explains when they're needed.
2. Under **Headers, one per line**, enter each header as `Name: value`, for example `CF-Access-Client-Id` and `CF-Access-Client-Secret` on separate lines.

Tandem checks the headers as you type and says what's wrong:

- Each line needs a name, a colon and a value.
- A header can appear only once.
- Values can't contain control or non-ASCII characters.
- `Host`, `Content-Length`, `Transfer-Encoding` and `X-ACTUAL-TOKEN` are managed by Tandem and can't be set.

Headers belong to one server. If you change the address to a different host, Tandem clears them so they're never sent to another server. Turning **Custom headers** off also clears them. To change them after setup, see [Server connections](../security/server-connections.md#custom-http-headers-cloudflare-access-authelia-authentik-and-more).

## Sign in

The sign-in screen shows the **SERVER** you're connecting to, with **Change** to go back and edit it. Tandem asks the server which sign-in methods it uses. While it checks, it shows **Checking sign-in options…**, then **Server is reachable** once the server answers.

What you see next depends on your server:

- **Password sign-in**: enter your **Actual password** and tap **Sign in**. It's the password you type when Actual asks you to sign in on the web. Tandem uses it only to sign in and doesn't save it. **Which password is this?** explains how it differs from a login page's password and a budget's encryption password.
- **OpenID sign-in**: tap **Continue with OpenID**. Tandem opens your browser at the same sign-in page you use for Actual on the web, then returns to the app. When the server offers both, **Continue with OpenID** appears under **Sign in**. Finish within five minutes, or Actual ends the sign-in and you start again. See [OpenID sign-in](../security/server-connections.md#openid-sign-in).
- **API key**: with Actual 26.12 or newer, a switch above the field offers **Password** (or **OpenID**) and **API key**. Choose **API key** and paste a key made in Actual under **Settings → Security**. Tandem opens only the budgets the key was made for, and revoking the key in Actual signs Tandem out. A key can't unlock an encrypted budget. Creating, uploading or deleting budgets and changing server settings still need your password or OpenID.

Other messages you might see:

- **This Actual server has no Actual password yet.** Open the server in a browser, set a password there, then come back.
- **No one has signed in to this server with OpenID yet.** Actual asks the first person for the server password too, which only its web page can do. Sign in there once, then try again in Tandem.
- **Your server couldn’t reach its OpenID provider.** Try again in a moment, or ask whoever runs the server.
- **Sign-in didn’t finish.** The browser was closed or left with Back before you were signed in, nobody answered in time, or your device closed Tandem meanwhile. Tap **Continue with OpenID** again.
- **This sign-in is no longer active.** You finished signing in in the browser, but too late. Start sign-in again.
- **This server doesn’t allow OpenID sign-in from Tandem.** A newer Actual may have changed its rules. Update Tandem, or sign in with an API key.
- **Tandem can't use this sign-in method.** The server uses a method other than password or OpenID. Change it in Actual.
- A login page stopped Tandem, or Tandem reached a page that isn't Actual. Tap **Edit address**, add the headers under [Custom headers](#custom-headers), then **Try again**.
- If the server didn't answer, tap **Edit address** to fix the address or **Try again** to ask it again.
- **Couldn’t check sign-in options. Check the address.** The check stopped before the server answered. Tap **Try again**.
- An address on a public network over plain HTTP shows **Data may not be secure over this public HTTP connection. Use HTTPS.**

### Self-signed certificates

If your server uses a certificate this device doesn't trust, such as a self-signed one, sign-in stops and Tandem shows the server's **SHA-256 fingerprint**.

1. Check that it matches the fingerprint your server shows.
2. Tap **Trust this certificate for this server**. Tandem trusts it for that server only and checks the server again.

See [Server connections](../security/server-connections.md#self-signed-certificate-trust) for how to read the fingerprint on your server.

## Choose a budget

**Choose a budget.** lists the budgets under **AVAILABLE BUDGETS**. Each one says where it is:

- **Not downloaded**, with a download icon: on your server but not on this device yet. It needs a connection the first time.
- **Synced** and when: a copy is on this device and opens offline. See [what each budget says](#switch-budgets).

If Tandem can't reach the server but has saved copies, the screen becomes **Choose a saved budget.** and lists only those.

Pick a budget and tap **Continue**. The arrow at the top, and your device's Back, return to sign-in. You stay signed in, and nothing is signed out or erased.

If the list is empty:

- **No budgets available**: your account can't see any budget yet. On a new server, tap **New budget** to start one (see [Create a budget](#create-a-budget)). Setup then goes on to its first sync. Otherwise ask the budget owner to grant access, then tap **Try again**.
- **Sign in first**: this device isn't signed in yet. Tap **Sign in**.

To start a new budget instead, see [Create a budget](#create-a-budget).

### Unlock an encrypted budget

An encrypted budget asks for its **Budget encryption password** on **Unlock your budget.**, then **Unlock budget**. It's the separate password chosen when encryption was turned on in Actual. It's not your Actual sign-in password, and neither Tandem nor your server can reset it. If it's lost, create a new key in Actual's encryption settings on a device where the budget is still open, then enter the new password.

If the device supports it, turn on **Use biometrics to unlock this budget** to keep the password on this device, protected by your fingerprint or face. Otherwise Tandem keeps it only while the app is unlocked. See [App lock](../security/app-lock.md#biometric-unlock-android-and-ios).

## First sync

**Making it yours.** downloads a full copy of the budget so it works offline.

- It shows **Downloading your budget…**, then **Saving N transactions on this device…**. Keep Tandem open for the first download.
- When it's done, it shows **Complete offline copy saved** and how many transactions were saved. Tap **Continue**.
- If it fails, Tandem shows **Couldn't save a complete offline copy.** with the reason. Tap **Try again**, or **Cancel** to go back. If an earlier copy of this budget is still on the device and the budget isn't encrypted, **Open saved copy** opens it.

:::tip[Check]

Tandem reports that the first sync is complete. If sign-in fails, open the same address in a browser and confirm Actual loads.

:::

While the first sync runs, you can turn on optional extras. All start off. They apply to the whole app, so they're offered only during setup. Opening another budget later downloads it the same way, without the extras, the step count or setup's later steps, and goes straight to the budget.

- **Connections to other services**: **Show bank logos** (from each linked bank's website), **Fetch exchange rates** (daily rates from Frankfurter: only currency codes and dates are sent) and **Look up investment prices** (delayed prices from Yahoo Finance: only tickers are sent).
- **Automation**: **Add transactions** logs new transactions from other apps, and **Read balances** shares left to spend and balances with them. This isn't offered here for encrypted budgets. Set it up later in Settings. See [Automations](../automations/index.md).

If Tandem closes before setup is finished, it opens the first sync again the next time, so these questions are still asked. The same goes for a first budget that comes from **Restore as a new budget**. On the **Sign in** step, the back arrow and Android's Back go to the address step.

## Permissions

Next, **Don't miss a thing** lists the permissions you might otherwise miss, each with why it helps and **Allowed** or **Not allowed**. Tap **Allow** for the system prompt, or for its settings page if the prompt can't be shown again, or **Not now**. Nothing here is required. What's listed depends on your device:

- **Notifications** (iOS and Android 13 or later). Allowing them turns no alert on. Once allowed, three alerts appear, all off until you choose: **Upcoming schedules**, **Overspending** and **New transactions to categorize**. **Schedule background sync** shows with them, because **Overspending** needs it.
- **Local network**, only when your server address is on your home network (Android 17 or later).
- **Background sync**: on Android, set battery use to **Unrestricted** in App info. On iOS, turn on **Background App Refresh**.

The camera and biometric unlock are asked for only when you first use them. Change any of these later under **Settings → Permissions**.

## Finish setup

1. On a new device, **Personalize Tandem** asks what you'd like to do with your money. See [Navigation and layouts](../features/navigation.md#customizable-home-dashboard).
2. **You're all set.** confirms the budget is ready. Tap **Open budget**.

If your server also runs the optional [Tandem Extension Sync](../tandem-extension.md) service, **You're all set.** also shows **Tandem Extension Sync found on your server**. Tap **Turn on** to sync planning details through it, or **Skip** to keep them on this device. If another device already shares the budget's planning details, Tandem then asks for its recovery key: **Scan QR code** or **Enter recovery key** finishes setup and opens the [Planning recovery key](../security/app-lock.md#planning-recovery-key) page in **Settings** with the scanner or the key field. Either answer settles it for that server, and you can change it later under **Settings → Sync preferences → Planning details sync**. Tandem finds the service with the same version check it makes after every sign-in, on your own server only, and shows nothing when the server doesn't run it or doesn't answer in time.

Setup doesn't otherwise ask how Tandem syncs. Background sync and **Sync over** (**Wi-Fi**, **Mobile data** or **Both**) are under **Settings → Sync preferences**. See [Bank sync](../bank-sync/bank-connections.md#configurable-sync-intervals).

## Try sample data

No Actual server yet? On the welcome screen, tap **Try with sample data** and pick an **Envelope budget** or a **Tracking budget**. Tandem builds a made-up household with a year of history on your device, dated up to today, and opens it.

- The sample never syncs and never reaches a server, widget, watch or automation app. Sync Center shows **Saved on this device**.
- It's read-only: changes are refused with a short explanation.
- To connect your own server, tap **Connect to Actual** on the **Sample data** card in Settings or on the **Switch budget** screen. Signing in removes the sample first. To remove it without signing in, tap **Remove sample** on the **Sample data** card.

## Switch budgets

Tandem saves a copy of each budget you open on this device, so you can move between several.

1. Tap **Switch budget** in the App Menu, or in the menu on the Budget or Accounts header.
2. Pick a budget. The open one is marked **Current**, and tapping it takes you back to it. Tap **Refresh budgets** in the header to update the list.
3. An encrypted budget asks for its budget encryption password before it opens, unless [biometric unlock](../security/app-lock.md#biometric-unlock-android-and-ios) has saved it.

Under its name, each budget says the most useful thing about its copy on this device:

- **Synced** and when: the copy is complete and opens offline.
- **Locked**: an encrypted copy is here, but Tandem can't read when it synced until you unlock the budget.
- **Not downloaded**, with a download icon: tapping it downloads the budget first. Offline it's dimmed, and tapping it says why it can't open.
- **2 changes waiting** or **Changes waiting**, with an orange dot: changes made here that Actual doesn't have yet. They go with the next sync.
- **Needs review**, with an orange dot: a change needs you. Open the budget, then [Sync Center](../sync-center.md).

A lock marks an encrypted budget. Budgets are grouped by server. Copies of yours that no server lists any more are under **Only on this device**, whichever server you're using. An encrypted one is there once Tandem knows its name, and a copy that belongs to someone else never shows. One from another server you're signed in to opens after switching to it. **Sign out** under your server's budgets, also when it lists none, opens **Server and device**.

A sync reset in Actual, such as turning on encryption, gives a budget a fresh history. When the new budget syncs in Tandem, what Tandem keeps for it that Actual can’t hold moves from the old unencrypted copy on this device: goals and target snoozes; loan, debt and deposit terms; retirement plans and the household details they use; the pay schedule; investment and crypto holdings; account types, icons and currencies; exchange rates, foreign transaction fees and payment formats; shared bills and reimbursements; transaction templates, saved searches and custom reports; and planning settings such as counting options and dismissed checks. A receipt photo moves if its transaction is in the new budget. A plan this device already has differently for the new budget stays in the old copy.

If the new budget is encrypted, Tandem asks, when the old copy can be removed, whether to remove it or keep it. **Switch budget** shows the copy until it's removed. If you close the question without choosing, Tandem asks again after a restart.

Tandem doesn't remove an old copy that holds unsent changes, a plan that didn't move or a receipt photo, or that is your open budget. **Switch budget** says why. If the new budget isn't encrypted and nothing keeps the old copy, Tandem sets it aside without asking. An old copy that was already encrypted stays on this device.

For an encrypted budget, **Download again** on the replaced copy keeps it and its plans. Open the new budget, and if the password hasn't changed, the plans move to it. If the password changed, or the budget is no longer encrypted, they stay with the old copy and **Switch budget** says they're locked with its old password. To bring them over, give the budget that password again in Actual; plans added under another password in between stay with that one, so **Switch budget** only suggests this while there are none. If the old copy opens but a plan or receipt photo can't move, such as one the new budget already has differently, **Switch budget** says some didn't move. This needs the old budget to have synced on this device before the reset; otherwise its copy stays listed without the plans moving or a note.

If Tandem is closed before the new encrypted budget has downloaded, the next start asks for its password again rather than opening the old copy.

When this device isn't signed in, **Connect to Actual** appears under the list. If the server list can't load, the error shows above the budgets with **Try again**.

To remove a budget's copy from this device, open it and use **Settings → Local data and storage → Remove from this device**. Your budget in Actual isn't changed.

### Add another server

You can stay signed in to more than one Actual server and switch between their budgets.

1. On **Switch budget**, tap **Add another server**. It shows while this device is signed in.
2. Enter the server's address and sign in, the same way as the first time. To cancel, go back. The server you're signed in to isn't changed. If the app closes while you sign in through the browser, the server is still added when you return.
3. Back on **Switch budget**, budgets are grouped by server. Tap a budget on the other server to switch to that server and open it.

Each server's budgets stay saved on this device, so switching back doesn't download them again. A budget only ever syncs with the server it came from. Budgets from the other servers stay read-only until you switch to their server, and widgets, notification capture and automation apps can't add to them either.

Tandem switches only once the current server has every change made on this device. If changes are still waiting, a message says so and opens the budget they're in, so you can sync or resolve them first. If the app closes during a switch, it opens signed in to one of the two servers, with both still saved and nothing erased. Each server keeps its own [local address](#local-server-address), and Tandem only ever uses the one set for the server you're on. If you sign out and sign back in to the same server without closing the app, the address is kept.

Tandem refuses to add a server that lists a budget this device already has from another server. That's usually the same server at a second address, such as a home network address and a public one. Use the server you already have, and set the second address as its [local address](#local-server-address) instead.

To remove a saved server, tap **Remove server** under its budgets, then **Remove**. Tandem signs out of it and erases its budgets from this device, encrypted copies included. They stay on the server. Tandem says so first if they have plans saved only on this device, or are encrypted and locked so it can't tell. If one of them has changes the server doesn't have yet, switch to that server to send them first. If Tandem can't tell whether a copy has any, it says so and lets you decide.

**Sign out** in **Settings → Server and device** unlinks only the server you're using. The others stay saved on **Switch budget**. If you then sign in to a server that isn't saved, or open a budget on a saved one, Tandem erases the budgets from the server you signed out of. Someone else signing in to the same server erases nothing: [each person's budgets stay hidden](../security/server-connections.md#several-people-on-one-device) until they sign in again. It erases them only once the new sign-in has worked, and asks first if [plans saved only on this device](#plans-saved-only-on-this-device) would go with them. **Sign out and erase data** signs this device out of every server and removes all their budgets.

### Plans saved only on this device

Goals, debts, reimbursements, retirement plans and other [Tandem extras](../bank-sync/backups.md#full-budget--tandem-extras-backup) stay on this device unless you set up [Tandem Extension Sync](../tandem-extension.md). Anything you keep private always does. Tandem treats a new address as another server, even when it's the same server moved from `http://` to `https://` or to a new name, so signing in there erases the budgets saved from the old address.

If that would delete plans saved nowhere else, Tandem first asks **Delete what's saved only on this device?**:

- It lists each budget with its plans. A locked encrypted budget is listed too, because Tandem can't tell whether it has any. So is a budget whose copy may hold changes Actual doesn't have, when Tandem can't tell for certain: the copy can't be read, it hasn't synced since an update, or the budget is gone from the old server. A budget with an [old copy Tandem can't open](../security/app-lock.md#when-this-devices-copy-was-opened-with-a-different-password), which no backup can keep, and one with a copy set aside earlier by **Download again** are listed as well. If the budgets were saved under another sign-in, Tandem says only that there are some, without naming them. That includes your own after you signed out or used an API key.
- **Cancel** changes nothing. You stay signed in as before, with your budgets and plans.
- **Delete and sign in** checks that the server still accepts your sign-in, then deletes the plans for good and signs in.

To keep the plans, tap **Cancel**, open each budget and back it up under **Settings → Export and backup**:

- **Back up now** downloads the budget, so Tandem has to reach the server at the old address.
- If the old address no longer answers, turn on [automatic backups](../bank-sync/backups.md#automatic-backups) to a folder. They're made from the copy on this device without the server, as long as you're still signed in there. They back up only the budget that's open, and an encrypted budget needs a backup passphrase and background sync.

Then sign in at the new address, open the budget and [restore only the Tandem extras](../bank-sync/backups.md#preview-before-restore).

Tandem asks the same when you open a budget on a saved server after signing out of one that isn't saved. If nothing would be lost, it doesn't ask. Changes Actual certainly doesn't have yet stop the sign-in instead, until they're sent or resolved. That includes changes already saved in this device's copy that couldn't be uploaded.

If the old server can't be reached, or no longer has the budget, those changes can't be sent. Tandem then asks instead of stopping you. It names the budgets and the old address, and says the changes made on this device never reached Actual and are deleted for good. To keep them, tap **Cancel**, go back to the old address once it works again, and sync.

### Create a budget

On **Switch budget**, or on **Choose a budget.** when the server has no budgets, tap **New budget**. It isn't offered in [read-only mode](../security/app-lock.md#lock-editing-read-only-mode).

1. Enter a **Budget name**.
2. Tap **Create**.

Tandem creates an empty budget on your Actual server with Actual's usual starter categories, then opens it. Add accounts and rename categories once it's open. If the server can't take it, Tandem says so. Check your connection and try again.

## Local server address

You can save a second address for your home network or VPN under
**Settings → Server and device → Local address**. See
[Local / LAN server address fallback](../security/server-connections.md#local--lan-server-address-fallback)
for how Tandem checks and uses it.
