# Server connections

How Tandem signs in to your Actual server and reaches it through proxies, local networks, and self-signed certificates.

## Password vs. OpenID sign-in

When you enter your Actual server address during setup, Tandem automatically checks which sign-in methods your server advertises:

- **Actual password**: Sign in directly with your Actual server password. Your password is used only to obtain a session token and is not saved on this device.
- **OpenID sign-in**: If your Actual server is configured for OpenID Connect (OIDC), Tandem displays **Continue with OpenID**, opens your device’s browser to complete sign-in with your identity provider, and returns you to Tandem automatically.

## Custom HTTP headers (Cloudflare Access, Authelia, Authentik, and more)

If your Actual server sits behind an access proxy that requires custom HTTP headers — such as **Cloudflare Access** service tokens (`CF-Access-Client-Id` and `CF-Access-Client-Secret`), **Authelia**, **Authentik**, or a custom reverse-proxy secret — you can configure them directly in Tandem:

1. **During sign-in**: Expand **Custom headers** on the server setup screen and enter headers one per line in `Header-Name: value` format.
2. **After signing in**: Open **Settings → Server and device → Custom headers**, edit your headers (one per line), and tap **Save headers**.

Example for Cloudflare Access:

```text
CF-Access-Client-Id: your-client-id.access
CF-Access-Client-Secret: your-client-secret
```

Tandem sends these headers with every request to your Actual server.

## Local / LAN server address fallback

If you host Actual at home and want faster, direct syncing while on your home Wi-Fi or VPN — without giving up remote access when you are away — configure a **Local address**:

1. Open **Settings → Server and device → Local address**.
2. Enter your LAN or VPN address (for example, `http://192.168.1.10:5006` or `https://actual.home.arpa`).
3. Tap **Save and check**.

Tandem verifies that the server at the local address proves it is the same Actual server before using it. Whenever you leave your home network or VPN, Tandem automatically falls back to your main public HTTPS address and re-checks the local address when your network changes.

## Self-signed certificate trust

If your Actual server uses a self-signed TLS certificate or a private Certificate Authority that your device does not trust by default:

1. When Tandem connects and detects an untrusted certificate, it displays the certificate’s **SHA-256 fingerprint** instead of silently failing or disabling TLS checks.
2. Compare the shown SHA-256 fingerprint against the certificate on your Actual server (for example, with `openssl x509 -noout -fingerprint -sha256 -in cert.pem`).
3. If it matches, tap **Trust this certificate for this server**.

Tandem pins that exact certificate fingerprint for your server only — TLS verification remains strictly enforced for every other connection, and if the server’s certificate changes unexpectedly later, Tandem alerts you again.

## How Tandem routes requests to your Actual server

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
