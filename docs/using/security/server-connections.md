# Server connections

![Server and device screen with the connection check, local address and custom headers](../../images/screenshots/pages/page-server-device-light.webp)

How Tandem signs in to your Actual server and reaches it through access proxies, local networks and self-signed certificates.

## Password vs. OpenID sign-in

When you enter your Actual server address, Tandem shows **Checking sign-in options…** and asks the server which sign-in methods it offers:

- **Actual password**: the password you type when Actual asks you to sign in on the web. It's used only to sign in and isn't saved on this device. It isn't the login for a page in front of your server, such as Cloudflare Access or Authelia, and it isn't a budget's encryption password.
- **OpenID**: if your Actual server signs people in with OpenID Connect, Tandem shows **Continue with OpenID**, opens your browser at the same sign-in page you use for Actual on the web, and returns to Tandem when you're done.
- **API key**: when your server supports API keys, a switch above the field lets you choose **API key** instead of the password or OpenID. Make a key in Actual under **Settings → Security** and paste it. Tandem opens only the budgets the key was made for, and you can revoke it in Actual at any time. A key can't unlock an encrypted budget; Tandem asks for that budget's encryption password later. Some actions, such as using the server's shared bank connections, need a key made with that permission or a password or OpenID sign-in.

If the server uses another sign-in method, Tandem says **Tandem can't use this sign-in method. Change Actual to password or OpenID.** If the server has no password yet, open it in a browser to set one first.

### Several people on one device

When your Actual server uses OpenID, each person who signs in to Tandem on a shared device has their own saved budgets. Tandem goes by the ID your server gives each person, so a changed name makes no difference.

- You see, open and sync only the budgets saved under your own sign-in. That covers **Switch budget**, search, widgets, watches, notifications, shortcuts and background sync.
- When you [sign out](server-and-device.md#sign-out), your budgets are hidden, as in Actual, and disappear from widgets, watches and notifications at once. They and your waiting changes stay on the device and come back when you sign in again, including a [copy your server no longer has](../offline-sync-and-conflicts.md). If your sign-in only expired, or there's no connection, they stay visible until you sign out.
- When someone else signs in, your budgets stay hidden and your changes are never sent under their sign-in.
- If you can both open a budget, it opens only for the person who saved it here. The other person sees a note with its name on **Switch budget**. To hand it over, the first person signs in, lets it sync, and removes it with **Settings → Local data and storage → Remove from this device**.
- An API key counts as a sign-in of its own, because the server doesn't say whose it is. If you replace the key, Tandem asks whether the budgets saved with the old one are yours.
- A server that uses only a password has one sign-in, so everyone who knows the password shares the same saved budgets. They stay visible after signing out.

#### When Tandem asks whose a budget is

Sometimes Tandem can't tell who saved a budget: it was saved by an earlier version, or by someone your server no longer has, such as after OpenID was turned off and on again. Your own budgets carry on as before when you update and are still signed in. Any other stays closed, nothing is deleted, and **Switch budget** asks about it if your server lists it for you.

Tap **It was me** only if you saved it, then confirm with **Yes, it was me**. Changes still waiting there then sync under your sign-in, and goals, debts, retirement and other plans saved only on that device become yours.

After you update from a version that didn't record this, scheduled background sync on an OpenID server waits until you've opened Tandem once with the server reachable. On a password-only server it carries on.

## Custom HTTP headers (Cloudflare Access, Authelia, Authentik, and more)

If your Actual server sits behind an access proxy that requires its own headers, such as **Cloudflare Access** service tokens (`CF-Access-Client-Id` and `CF-Access-Client-Secret`), **Authelia**, **Authentik** or a custom reverse-proxy secret, give Tandem those headers. Tandem can't fill in the proxy's login page itself, so ask whoever set it up for a service token. These headers aren't your Actual password.

1. **During sign-in**: on the server screen, open **Custom headers** and enter one header per line as `Name: value`.
2. **After signing in**: open **Settings → Server and device**, edit **Headers, one per line** under **Custom headers**, and tap **Save headers**.

Example for Cloudflare Access:

```text title="Custom proxy headers"
CF-Access-Client-Id: your-client-id.access
CF-Access-Client-Secret: your-client-secret
```

Tandem sends these headers with every request to your Actual server, background sync included. Blank lines are skipped. Tandem refuses the text, and says which line is wrong, when:

- a line isn't written as `Name: value`, or the name has characters a header name can't have
- a header has no value
- the same header appears twice (names are compared without regard to case)
- a value has control characters or characters outside plain ASCII
- the header is one Tandem manages itself: `Host`, `Content-Length`, `Transfer-Encoding` or `X-Actual-Token`.

## OpenID sign-in

You sign in on your provider's page in your own browser, so Tandem never sees that password. Nothing needs changing on the server.

While you sign in, Tandem waits for the answer at a web address that exists only on your device (`http://localhost` with a random port). It can't be reached from the network. The address holds a long random code, works for one answer and closes after it, after a few minutes, or when you cancel. Tandem then sends the browser on to a link without the sign-in in it, which brings you back.

- **iPhone and iPad**: the page opens in a system sign-in sheet. You can switch to another app, for a code say, and come back.
- **Android**: the page opens in your default browser. Meanwhile Tandem shows a quiet **Waiting for you to sign in** notification, so that nothing stops it behind the browser. It works with notifications turned off too. Since Android 14, the system allows this for three minutes. If you take longer and the browser keeps loading at the end, go back to Tandem and the sign-in finishes.

Finish within five minutes, or Actual ends the sign-in. If you close the browser, take too long or see an error there, go back to Tandem and tap **Continue with OpenID** again. If your server uses a self-signed certificate, the browser asks about it separately from Tandem.

## Local / LAN server address fallback

**Settings → Server and device → Local address** takes a second address for your Actual server on your home network or VPN, such as `http://192.168.1.10:5006` or `https://actual.home.arpa`.

1. Open **Settings → Server and device → Local address**.
2. Enter the full address, including `http://` or `https://` and the port.
3. Tap **Save and check**.

The address follows the same rules as your **Server URL**: `http://` only works for home network addresses, such as a private IP address, and a self-signed certificate needs to be trusted for that host.

For an `http://` address, Tandem first asks **Use an unencrypted address?** The connection to that address isn't encrypted, so on networks other than yours, people nearby could read your sign-in. Tap **Use anyway** to save it, or **Cancel** to change it. An `https://` address with a certificate avoids this, and Tandem saves it without asking.

Tandem saves the address and checks it in two steps, within a few seconds:

1. **Without signing in**, Tandem asks the device at that address the questions Actual answers for anyone (its version, whether it's set up and how it signs people in) and compares the answers with your main **Server URL**'s. Tandem remembers your main **Server URL**'s latest answers with your sign-in, so this also works when your main **Server URL** can't be reached from your home network. If the answers differ, or Tandem has no answers from your main **Server URL** yet, it doesn't send your sign-in there. This step sends neither your sign-in nor your custom headers, so a local server that only answers with those headers isn't used.
2. Only when the answers match, Tandem sends your current sign-in and custom headers, and the server there has to accept the sign-in. **Your server confirmed this address. Tandem uses it on this network.** means requests from the open app now go to the local address. Background sync keeps using your main **Server URL**. Otherwise Tandem says it couldn't confirm your server at this address and keeps using your main **Server URL**. The **Local address** row on **Server and device** shows **In use** or **Not in use**. To stop using it, tap **Remove local address**.

Tandem checks the address again when you open the app signed in and whenever the network changes. If the local address stops answering, Tandem goes back to your main **Server URL** straight away and checks the local address again on the next network change.

> **Note:** The first step keeps your sign-in from going to an unrelated device that happens to use the same address on another network, such as a router. A device made to imitate your server could still pass it and receive your sign-in. Only enter an address that belongs to your own server, and prefer `https://`.

## Self-signed certificate trust

If your Actual server uses a self-signed TLS certificate or a private certificate authority that your device doesn't trust by default:

1. When you enter the server address, Tandem refuses the connection and shows the certificate's **SHA-256 fingerprint** instead of turning off TLS checks.
2. Compare the fingerprint with the one your server shows (for example, with `openssl x509 -noout -fingerprint -sha256 -in cert.pem`).
3. If it matches, tap **Trust this certificate for this server**.

Tandem trusts that exact certificate for that host only, including in background sync. Every other connection still needs a certificate your device trusts. If the server's certificate changes later, Tandem refuses the new one until you check and trust it the same way.

## Post-quantum TLS on Android

On Android 14 and later, Tandem sends requests through the system's own network stack. Once that stack is new enough (Chromium 133 or later, which ships with Android 16 and reaches Android 14 and 15 through system updates), it offers hybrid post-quantum key exchange (X25519MLKEM768). That protects recorded traffic against future quantum computers on servers that support it. Other servers, and older versions of the stack, get standard TLS.

Android 13 and earlier use standard TLS.

Tandem also uses standard TLS when:

- the system's network stack isn't ready yet, just after the app starts
- the address starts with `http://`, or points at your home network, such as a private IP address, a `.local` or `.home.arpa` name, or a name without a dot
- you trusted a self-signed or private certificate for that server
- the system's network stack couldn't complete the TLS handshake with the server. If none of the request could have reached the server, Tandem sends it again with standard TLS and uses standard TLS for that server until the app restarts. Otherwise the request fails, so nothing is sent twice.

**Settings → Server and device → Connection security** shows **Post-quantum TLS** when the system's network stack offers post-quantum key exchange for the server in use, otherwise **Standard**. The key exchange itself still needs a server that supports it.

## How Tandem routes requests to your Actual server

![How Tandem routes requests to your Actual server](../../images/diagrams/server-connections-light.svg)
