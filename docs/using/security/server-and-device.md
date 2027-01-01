# Server and device

![Server and device screen with the server URL, local address, connection security and custom headers](../../images/screenshots/pages/page-server-device-light.webp)

Open **Settings → Server and device** to see which server Tandem uses, change the headers it sends, see how this device is signed in, and sign out.

## Server

- **Server URL**: your Actual server's address, with **Connected** or **Disconnected**. Tap it to enter a different address, then sign in to that server. Tandem asks first if that would delete [plans saved only on this device](../install/connect.md#plans-saved-only-on-this-device).
- **Local address**: an optional second address for your home network or VPN. Its row shows **Optional · faster on your home network** until you add one, then **In use** or **Not in use**. See [Server connections](server-connections.md#local--lan-server-address-fallback).
- **Connection security**: Android only. **Post-quantum TLS** when requests to the server in use go through the system's network stack on Android 14 and later and that stack is new enough to offer post-quantum key exchange, otherwise **Standard**. See [Server connections](server-connections.md#post-quantum-tls-on-android).
- **Check connection**: shows while you're signed in. Tap it to ask your server again, and the **Server URL** row then shows whether it answered. The row reads **Checking…**, then **Checked just now** for a minute, then **Checked at** and the time.

## Custom headers

Headers Tandem sends with every request to this server, for servers behind an access proxy such as Cloudflare Access or Authelia.

1. Under **Custom headers**, type one header per line as `Name: value` in **Headers, one per line**.
2. Tap **Save headers**. It's only enabled when the text changed and every line can be read.

Tandem confirms with **Headers saved. Tandem sends them with every request to this server.** To remove all headers, clear the field and save. See [Server connections](server-connections.md#custom-http-headers-cloudflare-access-authelia-authentik-and-more) for the rules and an example.

## This device

- **Device name**: the name this device signed in with. It comes from the device's own name. To name the device in change history, use **Household → Devices** instead.
- **Budgets this device can open**: how many budgets the sign-in can open. An API key opens only the budgets it was made for.
- **Saved sign-in**: **Protected on this device** when the sign-in is kept in the device's protected storage, or **Available until the app closes** when it isn't. The status reads **Saved**, **Active** or **None**.

When no device is signed in, the section says **No device is signed in** and each row reads **Not signed in**.

Your Actual password is only used to sign in and isn't saved on this device.

## Sign out

Signing out never changes your budgets in Actual.

- **Sign out**: unlinks this device from the server you're using. Your saved budgets and unsynced edits stay here for when you sign in again. If your server uses OpenID, they're [hidden until then](server-connections.md#several-people-on-one-device). Other servers you've [added](../install/connect.md#add-another-server) stay signed in. Tandem asks **Sign out?** first and reminds you that changes waiting to sync stay on this device until you sign in to the same server and account.
- **Sign out on this device only**: shows when the server can't be reached. It clears the sign-in saved here, but the server keeps the device linked until you unlink it from another signed-in device. Confirm with **Sign out here**.
- **Sign in to this server**: shows after you've signed out, to link this device again.
- **Sign out and erase data**: signs out of every server this device is signed in to and deletes every saved budget from this device, along with saved budget passwords, the background sync key and backup passwords. That includes budgets saved by other people who sign in on this device, and Tandem says so before you confirm. This includes copies Tandem set aside, such as after **Download again** or **Delete from server**, bank logos, crash reports and a backup still waiting to upload. It also unlinks Wear OS watches, turns [automation](../automations/index.md) off along with the keys its apps use, turns off automatic backups, stops syncing plans to a folder you chose, and turns off the online features (bank logos, exchange rates and prices), so setup asks about them again. An Apple Watch stays paired with your iPhone, but its numbers are cleared. A watch that's out of range shows its last numbers until it connects again. Tandem keeps telling a Wear OS watch for 7 days, and after that it never hears. These stay: your budgets in Actual, backups and plans you saved to a folder or WebDAV, your settings (such as how Tandem looks, app lock, notifications and language), and your server addresses. Confirm with **Erase**. If Tandem closes before it finishes, or can't delete something, it deletes the rest the next time it opens. That may also reset its settings.

If a sign-out can't reach the server, a **Couldn't sign out** banner explains why, with **Try again**.

### Before erasing

Tandem checks what erasing would lose before **Erase** is enabled:

- **Wait for the current sync before signing out.**
- **Some changes haven't reached Actual yet**, with the budget they're in. Open it, then sync or resolve its changes before signing out. This counts edits waiting to be sent and changes already saved in a budget's copy that couldn't be uploaded. The second kind isn't listed under **Pending changes**, and a sync sends it once [read-only](app-lock.md#lock-editing-read-only-mode) is off.
- **A locked budget has unsynced changes. Unlock and sync first.**
- **Budgets under another sign-in have unsynced changes. Their owner must sync or remove them.**
- **Couldn't verify pending changes. Try again before signing out.**

Tandem warns you, but lets you erase, when [saved transactions](../automations/encrypted-budgets.md#when-a-saved-transaction-cant-be-added) are waiting in a locked budget. It says how many are deleted.

Tandem warns you, but lets you erase, when a saved budget has changes Actual never got and no current sign-in owns it, because nobody can send them any more.

It also warns, but lets you erase, when some changes may be saved only on this device: a budget's copy can't be read, hasn't synced since an update, or belongs to a budget that's gone from the server.

If some Tandem extras, such as goals, deposits, retirement plans or payment formats, haven't synced anywhere else, including any you keep private, Tandem lists them and warns that erasing deletes them for good. Tap **Back up first** to open **Export and backup**. Extras from other budgets need each budget opened and backed up. If an encrypted budget is locked, Tandem says it can't tell whether that one has any, or changes that weren't sent.
