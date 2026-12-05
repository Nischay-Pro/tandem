# Privacy, security, and server connectivity

For anyone protecting sensitive budget figures on this device, using encrypted Actual budgets, or connecting Tandem through reverse proxies, local networks, or self-signed TLS certificates.

---

## Privacy mode and screen sharing

Open **Settings → Security and privacy** to control what appears on screen when other people are nearby or when you are sharing your screen.

### Hide budget amounts

- **Hide budget amounts**: Masks dollar and currency figures across the app, widgets, watches, and notifications. Tap any masked amount to reveal it briefly without turning privacy mode off.
- **Two-finger double tap**: Toggle this gesture on to turn **Hide budget amounts** on or off instantly from any screen with a quick two-finger double tap.
- **Shake to hide amounts**: Shake the phone to turn **Hide budget amounts** on or off. Tandem only listens to the motion sensor while the app is open and this setting is on.
- **Hide names too**: When turned on alongside **Hide budget amounts**, Tandem also masks account names, category names, and payee names — ideal for screen sharing, screenshots, or showing someone how you organize your budget without exposing personal details.

### App-switcher and screenshot protection

On Android, when privacy protections or app lock are active, Tandem blocks the system app switcher (Recents) from capturing a thumbnail of your budget (using Android’s `setRecentsScreenshotEnabled(false)` on modern versions and `FLAG_SECURE` where required), so your balances never linger in the recent-apps carousel.

### Private lock-screen notifications

- When **Hide budget amounts** is on, Tandem omits amounts from every notification automatically.
- For **encrypted budgets**, open **Settings → Notifications** and keep **Show details** turned off to hide both names and amounts from notifications. When **Show details** is turned on, your device’s own lock-screen notification settings control whether details appear before unlock.

---

## App lock, biometrics, and encrypted budgets

### Biometric unlock (Android and iOS)

Open **Settings → Security and privacy → Biometric unlock** to protect Tandem with your device’s fingerprint, Face ID, or screen lock on **both Android and iOS**:

- **Standard budgets**: Requires biometric or device authentication to open Tandem, with a short monotonic grace period so brief app switches (such as checking a bank app or authenticator) do not force repeated prompts.
- **Encrypted budgets**: Tandem can store your budget’s encryption password in the device’s hardware-backed keystore / Keychain, protected by your biometrics. Once enabled, unlocking Tandem with biometrics also unlocks your encrypted budget automatically. Turning **Biometric unlock** off requires confirming with biometrics first and immediately deletes all saved budget passwords from this device.

### Lock editing (read-only mode)

Turn on **Settings → Security and privacy → Lock editing** to put Tandem into read-only mode on this device. Tandem asks you to confirm first and lists what it will hold back. While it’s on, you can browse budgets, accounts, and reports freely, and syncing still downloads changes made elsewhere, but nothing on this device changes the budget:

- Changes waiting in **Pending Changes** stay on this device, unsent, until you turn read-only off.
- Scheduled transactions aren’t posted from this device.
- Bank sync, automatic receipt photo clean-ups, and automatic exchange-rate updates pause.
- Transactions sealed for a locked encrypted budget stay sealed until read-only is off.
- Automations, Siri, Shortcuts, the watch, and notification actions such as **Undo** are refused.

A change you try in the app shows **Read-only is on — this change wasn’t saved**, with **Turn off** to open the setting. Changes refused outside the app, and changes a background sync left waiting, are summed up in one notification that updates in place; tap it to open the setting.

> **Note:** Banks only keep a limited history for bank sync (GoCardless access lasts 90 days). If read-only stays on for a long time, the oldest missed bank transactions may not be fetchable afterwards.

The sample budget is always read-only, and so is a budget on an Actual server release Tandem no longer supports.

### How encrypted budgets behave offline and in background sync

Actual’s end-to-end encrypted budgets use a separate **budget encryption password** (distinct from your Actual server sign-in password):

- **At rest**: Your local budget copy stays encrypted on this device.
- **Offline use**: Once unlocked in Tandem, you can view balances and save new edits offline just like any other budget. Edits are encrypted before leaving this device.
- **Background sync**: By default, Tandem forgets the budget password when the app closes, so encrypted budgets sync only while unlocked. On Android, if you explicitly turn on background sync for an encrypted budget, Tandem keeps a device-protected background sync key so scheduled syncs and authorized automations can run safely. See [Use Tandem offline and review conflicts](offline-sync-and-conflicts.md) and [Automations](automations.md) for details.

---

## Authentication and reverse proxies

### Password vs. OpenID sign-in

When you enter your Actual server address during setup, Tandem automatically checks which sign-in methods your server advertises:

- **Actual password**: Sign in directly with your Actual server password. Your password is used only to obtain a session token and is not saved on this device.
- **OpenID sign-in**: If your Actual server is configured for OpenID Connect (OIDC), Tandem displays **Continue with OpenID**, opens your device’s browser to complete sign-in with your identity provider, and returns you to Tandem automatically.

### Custom HTTP headers (Cloudflare Access, Authelia, Authentik, and more)

If your Actual server sits behind an access proxy that requires custom HTTP headers — such as **Cloudflare Access** service tokens (`CF-Access-Client-Id` and `CF-Access-Client-Secret`), **Authelia**, **Authentik**, or a custom reverse-proxy secret — you can configure them directly in Tandem:

1. **During sign-in**: Expand **Custom headers** on the server setup screen and enter headers one per line in `Header-Name: value` format.
2. **After signing in**: Open **Settings → Server and device → Custom headers**, edit your headers (one per line), and tap **Save headers**.

Example for Cloudflare Access:

```text
CF-Access-Client-Id: your-client-id.access
CF-Access-Client-Secret: your-client-secret
```

Tandem sends these headers with every request to your Actual server.

### Local / LAN server address fallback

If you host Actual at home and want faster, direct syncing while on your home Wi-Fi or VPN — without giving up remote access when you are away — configure a **Local address**:

1. Open **Settings → Server and device → Local address**.
2. Enter your LAN or VPN address (for example, `http://192.168.1.10:5006` or `https://actual.home.arpa`).
3. Tap **Save and check**.

Tandem verifies that the server at the local address proves it is the same Actual server before using it. Whenever you leave your home network or VPN, Tandem automatically falls back to your main public HTTPS address and re-checks the local address when your network changes.

### Self-signed certificate trust

If your Actual server uses a self-signed TLS certificate or a private Certificate Authority that your device does not trust by default:

1. When Tandem connects and detects an untrusted certificate, it displays the certificate’s **SHA-256 fingerprint** instead of silently failing or disabling TLS checks.
2. Compare the shown SHA-256 fingerprint against the certificate on your Actual server (for example, with `openssl x509 -noout -fingerprint -sha256 -in cert.pem`).
3. If it matches, tap **Trust this certificate for this server**.

Tandem pins that exact certificate fingerprint for your server only — TLS verification remains strictly enforced for every other connection, and if the server’s certificate changes unexpectedly later, Tandem alerts you again.

### How Tandem routes requests to your Actual server

```mermaid
flowchart TD
    A["Tandem on this device"] --> B{"Local address configured\n& on home LAN / VPN?"}
    B -- "Yes" --> C["Verify server identity\nat Local address"]
    C -- "Confirmed" --> D["Direct LAN / VPN\nrequest"]
    C -- "Unavailable" --> E["Fallback to public\nHTTPS address"]
    B -- "No" --> E
    D --> F["Attach Custom HTTP Headers\n(if configured)"]
    E --> F
    F --> G{"TLS certificate check"}
    G -- "System CA trusted\nor pinned SHA-256 match" --> H["Your Actual Budget server"]
    G -- "Untrusted / changed" --> I["Pause & show SHA-256\nfingerprint for approval"]
```

---

## Related guides

- [Privacy policy](privacy.md)
- [Install the app](install-app.md)
- [Sync status names](sync-status.md)
- [Use Tandem offline and review conflicts](offline-sync-and-conflicts.md)
- [Architecture and trust](../concepts/architecture-and-trust.md)
- [Reverse proxy setup](../deploy/reverse-proxy.md)
