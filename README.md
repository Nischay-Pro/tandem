<p align="center">
  <img src="mobile/branding/tandem-mark.svg" alt="Tandem" width="96">
</p>

<h1 align="center">Tandem for Actual Budget</h1>

<p align="center">
  <a href="https://hosted.weblate.org/engage/tandem/"><img src="https://img.shields.io/badge/dynamic/json?url=https%3A%2F%2Fhosted.weblate.org%2Fapi%2Fprojects%2Ftandem%2Fstatistics%2F&amp;query=%24.translated_percent&amp;suffix=%25&amp;label=Translate&amp;style=for-the-badge&amp;logo=weblate&amp;logoColor=white&amp;color=805AD5&amp;labelColor=241B38" alt="Translate Tandem on Weblate"></a>
  <a href="https://discord.gg/cFBCySFqvn"><img src="https://img.shields.io/badge/Discord-Join-5865F2?style=for-the-badge&amp;labelColor=241B38&amp;logo=discord&amp;logoColor=white" alt="Join Tandem on Discord"></a>
  <a href="LICENSE"><img src="https://img.shields.io/badge/License-AGPL%20v3%2B-9D367B?style=for-the-badge&amp;labelColor=241B38&amp;logo=gnu&amp;logoColor=white" alt="License: AGPL v3 or later"></a>
  <a href="docs/README.md"><img src="https://img.shields.io/badge/Docs-Read-087E8B?style=for-the-badge&amp;labelColor=241B38&amp;logo=readthedocs&amp;logoColor=white" alt="Read the Tandem documentation"></a>
</p>

<p align="center">
  Your budget, everywhere. Access your Actual Budget finances across Android, iOS, iPad, foldables, Wear OS, and Apple Watch — even when you are offline.
</p>

<p align="center">
  <picture>
    <source media="(prefers-color-scheme: dark)" srcset="docs/images/screenshots/hero-dark.webp">
    <img src="docs/images/screenshots/hero-light.webp" alt="Tandem on iPhone and Android showing a budget, recent activity, a spending report, and category insights">
  </picture>
</p>

Tandem is a local-first mobile app for your own Actual Budget server. It syncs
with Actual directly, keeps a local copy on this device, runs budget
calculations locally, and sends saved changes when the connection returns.
Actual remains the source of truth.

## Highlights

- **Direct sync with Actual Budget**: Works out of the box with your Actual
  server over HTTPS using password or OpenID sign-in, optional custom HTTP
  headers for access proxies, local LAN fallback, and self-signed certificate
  trust.
- **Full budgeting and planning**: Envelope and Tracking budget modes, goal
  templates, splits, one-tap transaction templates, schedules, rules, custom
  reports and dashboards, Budget Checkup, and a financial planning suite.
- **Year in review**: Every December, a tandem ride through your year with your
  spending peaks, top places, fun facts, and a picture to share. Worked out on
  your device; amounts stay off the picture unless you add them.
- **Bank sync and on-device imports**: Supports SimpleFIN, GoCardless, Enable
  Banking, Pluggy.ai, and Akahu, plus 100% on-device CSV/TSV/Excel/OFX/QFX/QIF/CAMT
  statement imports and bundled local receipt OCR scanning.
- **Automations**: Native Apple Shortcuts and Siri App Intents, native Android
  Tasker plugin (actions, events, states), Android 16+ AppFunctions for Gemini,
  Google Assistant App Actions, custom bank alert regex formats, and a sealed
  inbox for locked encrypted budgets.
- **Widgets and watches**: Android, Samsung Cover, and iOS Home and Lock Screen
  widgets, iOS 18 Control Center controls, Android Quick Settings tile, plus
  Wear OS and Apple Watch apps, tiles, and complications.
- **Privacy and encryption**: End-to-end encrypted Actual budgets with biometric
  unlock on both Android and iOS, two-finger double tap to hide amounts,
  optional name masking, and encrypted/WebDAV automatic backups.
- **Optional Tandem Extension Sync**: Run the lightweight
  [extension sync service](docs/using/tandem-extension.md) alongside Actual to
  sync end-to-end encrypted Tandem planning records (goals, debt payoff,
  retirement, shared bills) across your devices.

## A closer look

<p align="center">
  <picture>
    <source media="(prefers-color-scheme: dark)" srcset="docs/images/screenshots/foldable-two-pane-dark.webp">
    <img src="docs/images/screenshots/foldable-two-pane-light.webp" alt="Activity and a transaction side by side on an unfolded foldable" width="640">
  </picture>
</p>
<p align="center"><em>On tablets and unfolded foldables, the list and the details sit side by side.</em></p>

<p align="center">
  <picture>
    <source media="(prefers-color-scheme: dark)" srcset="docs/images/screenshots/ipad-accounts-dark.webp">
    <img src="docs/images/screenshots/ipad-accounts-light.webp" alt="Accounts on iPad with an account's balance and recent activity beside the list" width="640">
  </picture>
</p>
<p align="center"><em>On iPad, each account shows its balance, quick actions, and recent activity beside the list.</em></p>

<p align="center">
  <picture>
    <source media="(prefers-color-scheme: dark)" srcset="docs/images/screenshots/category-insights-dark.webp">
    <img src="docs/images/screenshots/category-insights-light.webp" alt="A category showing it is over budget and what was spent last month" width="300">
  </picture>
</p>
<p align="center"><em>Each category shows how spending is pacing and how it compares with last month.</em></p>

<p align="center">
  <img src="docs/images/screenshots/apple-watch-showcase.webp" alt="Apple Watch showing Tandem glance, upcoming schedules, and quick add screens" width="560">
</p>
<p align="center"><em>Apple Watch brings glanceable balances, upcoming schedules, quick add, and complications to your wrist.</em></p>

<p align="center">
  <img src="docs/images/screenshots/wear-os-showcase.webp" alt="Wear OS showing Tandem glance, tile, upcoming schedules, and quick add screens" width="680">
</p>
<p align="center"><em>Wear OS includes a native watch app, Left to Spend and Next Bill tiles, complications, and quick add.</em></p>

## Get started

1. Run an Actual Budget server.
2. Install the app:
   - **Android and Wear OS:**
     [Google Play](https://play.google.com/store/apps/details?id=app.tandemforactual.android)
     (beta: join [tandem-testers](https://groups.google.com/g/tandem-testers)
     first), the
     [F-Droid repository](docs/using/install/f-droid.md),
     [Obtainium](docs/using/install/obtainium.md), or the
     [nightly APK](https://github.com/Nischay-Pro/tandem/releases/tag/nightly).
   - **iPhone, iPad, and Apple Watch:** the
     [TestFlight beta](https://testflight.apple.com/join/1WNxNEbT), or the
     unsigned `.ipa` in the
     [nightly release](https://github.com/Nischay-Pro/tandem/releases/tag/nightly),
     installed with AltStore or Sideloadly.

   See [Install](docs/using/install/index.md) for each step.

3. Enter your Actual server's HTTPS address and sign in with your Actual
   password, OpenID, or an API key (with optional custom proxy headers or
   self-signed certificate trust).

Encrypted budgets open with their budget password (and optional biometric
unlock on both Android and iOS), as in Actual.

To sync Tandem planning details such as savings goals, debt payoff, retirement,
and shared bills between devices, see
[Tandem Extension Sync](docs/using/tandem-extension.md) and the
[deployment guide](docs/deploy/install.md).

## How it works

The app downloads each budget from Actual and keeps it on this device. Changes
travel as Actual sync messages, so Actual, its web app, and every device stay in
step. Budget calculations run on the device. See
[architecture and trust](docs/concepts/architecture-and-trust.md) and the
[compatibility notes](docs/concepts/actual-compatibility.md).

## Documentation

Browse the [documentation index](docs/README.md) or run the Docusaurus
documentation site locally from `website/`:

- [Features](docs/using/features/index.md)
- [Tandem Extension Sync](docs/using/tandem-extension.md)
- [Automations](docs/using/automations/index.md)
- [Bank sync and backups](docs/using/bank-sync/index.md)
- [Widgets and watches](docs/using/widgets/index.md)
- [Security and connections](docs/using/security/index.md)

## Community

Join [Tandem on Discord](https://discord.gg/cFBCySFqvn) for questions, help, and discussion.
See the [FAQ](docs/faq.md#where-can-i-get-help) for where to report bugs, propose
features, or report a security vulnerability privately.

Tandem uses Weblate for translations. [Help translate Tandem](https://hosted.weblate.org/engage/tandem/)
by translating or reviewing app text in your language.

## Build from source

See [build instructions](docs/develop/build-from-source.md),
[testing instructions](docs/develop/testing.md), the
[pull request guidelines](docs/develop/pull-requests.md), the
[toolchain reference](docs/develop/toolchain.md), and the
[extension sync API](docs/develop/api-reference.md). Its machine-readable
contract is [`docs/api/openapi-v1.json`](docs/api/openapi-v1.json).

## License

Tandem is licensed under AGPL-3.0-or-later. See [`LICENSE`](LICENSE).
