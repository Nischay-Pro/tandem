# Connect to your budget

After installing Tandem on any device, connect it to your Actual server.

1. **Connect to your budget.** Enter your Actual server's HTTPS address and
   sign in. Three different passwords can come up, and each setup screen has a
   short question you can tap to see which one it wants:
   - **Password sign-in:** enter your Actual server password, the one you type
     when Actual asks you to sign in on the web.
   - **OpenID sign-in:** if your Actual server uses OpenID, Tandem opens your
     browser to complete sign-in and returns to the app.
   - **API key:** with Actual 26.12 or newer, choose **API key** and paste a key
     made in Actual under **Settings → Security**. Tandem opens only the budgets
     the key was made for, and revoking the key in Actual signs Tandem out.
     Creating, uploading or deleting budgets and changing server settings still
     need your password or OpenID.
   - **Custom HTTP headers:** if a login page sits in front of your server
     (such as Cloudflare Access or Authelia), turn on **Custom headers** on the
     server screen and enter the headers it gives apps, such as a service
     token's `CF-Access-Client-Id` and `CF-Access-Client-Secret`. Tandem can't
     fill in that login page, so when it stops sign-in Tandem says so and points
     you back to this option.
   - **Self-signed certificates:** if your server uses a self-signed TLS
     certificate, Tandem shows its SHA-256 fingerprint so you can verify and
     trust it on this device.

   Then choose a budget. Encrypted budgets ask for their budget encryption
   password, which you chose when you turned on encryption in Actual. It's not
   your Actual password, and neither Tandem nor your server can reset it. If
   it's lost, create a new key in Actual's encryption settings on a device where
   the budget is still open.

   :::tip[Check]

   Tandem reports that the first sync is complete. If sign-in fails, open the
   same address in a browser and confirm Actual loads.

   :::

   While the first sync runs, you can turn on a few optional extras. All of
   them start off: connections to other services (bank logos, exchange rates)
   and automation from Shortcuts, Siri, Tasker or assistants. Automation isn't
   offered here for encrypted budgets; set it up later in Settings.

   Next, Tandem lists the permissions you might otherwise miss, each with why
   it helps and whether it's allowed. Tap **Allow** for the system prompt, or
   for its settings page if the prompt can't be shown again, or **Not now**.
   Nothing here is required. What's listed depends on your device:
   - **Notifications** (iOS and Android 13 or later). Allowing them turns no
     alert on; Tandem then shows alerts for upcoming bills, overspending and
     new transactions to categorize, all off until you choose.
   - **Local network**, only when your server address is on your home
     network (Android 17 or later).
   - **Background sync**: on Android, set battery use to **Unrestricted** in
     App info; on iOS, turn on **Background App Refresh**.

   The camera and biometric unlock are asked for only when you first use
   them. Change any of these later under **Settings → Permissions**.

2. **Choose how Tandem syncs.** After the first sync, choose whether Tandem
   should sync in the background. Under **Sync over**, choose **Wi-Fi**,
   **Mobile**, or **Both** for automatic sync. Tandem
   treats hotspots and metered Wi-Fi as mobile data. **Sync now** is available
   on any connection. You can change these choices in Settings.

## Try sample data

No Actual server yet? On the welcome screen, tap **Try with sample data** and pick an **Envelope budget** or a **Tracking budget**. Tandem builds a made-up household with a year of history on your device, dated up to today, and opens it.

- The sample never syncs and never reaches a server, widget, watch or automation app.
- It's read-only: changes are refused with a short explanation.
- To connect your own server, tap **Connect to Actual** on the **Sample data** card in Settings or on the **Switch budget** screen. Signing in removes the sample first. You can also remove it under **Settings → Local data and storage**.

## Switch budgets

Tandem saves a copy of each budget you open on this device, so you can move between several.

1. Tap **Switch budget** in the App Menu, or in the menu on the Budget or Accounts header.
2. Pick a budget. The list shows the budgets on your server and the ones **Saved on this device**. Tap **Refresh budgets** in the header to update it.
3. An encrypted budget asks for its budget encryption password before it opens, unless [biometric unlock](../security/app-lock.md#biometric-unlock-android-and-ios) has saved it.

To remove a budget's copy from this device, open it and use **Settings → Local data and storage → Remove from this device**.

## Local server address

If your operator provides a separate address for your home network or VPN,
open **Settings → Server and device → Local address**. Enter the address and
tap **Save and check**. Tandem uses it after verifying the server's identity.
It falls back to your main address when the local address is unavailable.
