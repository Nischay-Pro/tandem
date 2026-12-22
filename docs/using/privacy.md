# Privacy policy

For anyone using the Tandem for Actual app on Android, Wear OS, iOS or Apple
Watch. Effective 1 December 2026.

Tandem is a client for your own [Actual Budget](https://actualbudget.org)
server. The developer runs no server for the app, keeps no account for you,
and receives none of your data.

## What Tandem collects

Nothing. Tandem has no analytics, advertising, tracking or crash reporting
service, and doesn't send your data to the developer or to anyone you didn't
choose.

## Where your data goes

Your budget lives on the Actual server you sign in to, and on your devices.
Tandem only contacts:

| Service                      | What it receives                                                                                                                                        | When                                          |
| ---------------------------- | ------------------------------------------------------------------------------------------------------------------------------------------------------- | --------------------------------------------- |
| Your Actual server           | Your budget, through Actual's own sync. Bank syncing also goes through it, to the providers you link.                                                   | Always                                        |
| Tandem Extension Sync        | Encrypted planning details such as goals and debt terms, if you set it up.                                                                              | Only if you set it up                         |
| Frankfurter (exchange rates) | Currency codes and dates, never amounts, to the public server or one you choose.                                                                        | Only if you turn on Fetch exchange rates      |
| Yahoo Finance (prices)       | The tickers of your holdings, never amounts or account details.                                                                                         | Only if you turn on Look up investment prices |
| CoinLore (crypto prices)     | CoinLore's IDs of the coins you track and text you search for, never quantities or account details.                                                     | Only if you turn on Look up crypto prices     |
| Bank websites                | A request for the bank's logo. The bank learns that a device asked, nothing about your budget.                                                          | Only if you turn on Show bank logos           |
| Your WebDAV server           | Copies of automatic backups, encrypted if you set up Encrypt backups. Encrypted planning details if you choose WebDAV folder for planning details sync. | Only if you set it up                         |
| Your cloud folder            | Encrypted planning details, in the iCloud Drive or device folder you pick for planning details sync. Your cloud storage provider keeps it in step.      | Only if you choose it                         |
| Pages in your browser        | Signing in with OpenID, linking a bank and links you tap open in your browser.                                                                          | Only when you tap                             |

**About → Services Tandem connects to** lists the seven external and server
categories above (Actual server, Frankfurter, Yahoo Finance, CoinLore, bank logos, WebDAV
backups, and browser links). The optional extension sync server is configured separately
under **Settings → Server and device**.

## On your device

- Your budget copy, pending edits, settings and planning details are stored on
  your device. Encrypted budgets stay encrypted at rest and can require your
  password or biometrics to open.
- Receipt photos are read on your device and dropped afterwards, unless you
  turn on **Keep receipt photos** under **Settings → Receipt photos**. Kept
  photos are stored encrypted with your planning details, shared only through
  the optional extension sync server or the folder you choose for planning details sync and, if you choose, your Tandem backups.
  They're never sent to Actual.
- Watch apps get only the summaries and quick-add choices your phone sends
  them. A Wear OS watch gets them over an encrypted Bluetooth link straight
  from the phone, with no Google services in between.
- Automation apps such as Tasker, Shortcuts or assistants can add
  transactions or read figures only after you turn that on in Settings.
- If the app crashes, a report may be kept on the device. It's only sent
  anywhere if you choose to share it.

## Permissions

- **Network and local network access:** Tandem uses the network to reach your
  servers, and requests local network access (Android `ACCESS_LOCAL_NETWORK`,
  iOS `NSLocalNetworkUsageDescription`) when you connect to a server on your
  home network or LAN.
- **Notifications:** Requested only if you turn on alerts.
- **Camera:** Used only when you take a receipt photo or scan another device's
  [recovery key QR code](security/app-lock.md#planning-recovery-key). Tandem
  asks for camera permission (Android `CAMERA`, iOS `NSCameraUsageDescription`)
  the first time you do either. Receipt photos open in the system camera, and QR
  codes are read on the device, and no camera frames are recorded or kept.
- **Nearby devices:** Android only, requested when you link a Wear OS watch
  in **Settings → Watch** (Android `BLUETOOTH_CONNECT`). Tandem uses it only to
  talk to your linked watches over Bluetooth. It never scans for devices and
  doesn't use your location.
- **Biometrics / Face ID:** Used on Android and iOS (`NSFaceIDUsageDescription`)
  only if you turn on biometric unlock for an encrypted budget password or app
  lock.

Tandem doesn't ask for location, contacts, SMS, call logs or files outside those
you pick.

## This website

This documentation site, tandem.nischay.pro, uses Cloudflare Web Analytics to
count visits. It sets no cookies, doesn't track you across sites and records
only totals such as page views, referrers, countries and browsers. The app
never uses it.

## Sharing a device

If your Actual server signs people in with OpenID, Tandem keeps each person's
saved budgets apart on a shared device, using the ID your server gives them.
That ID stays on the device. Signing out hides your budgets until you sign in
again. On a server with only a password they stay visible.

## Deleting your data

Remove the app, or use **Settings → Your data → Local data and storage** to
erase what's on the device. Your budget stays on your Actual server, which you
control.

## Children

Tandem isn't directed at children under 13.

## Changes and contact

Changes to this policy are made on this page, with a new effective date.
Questions: [open an issue](https://github.com/Nischay-Pro/tandem/issues/new/choose).
