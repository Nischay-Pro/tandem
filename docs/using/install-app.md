# Install the Tandem app

Tandem is available for Android on Google Play (beta), from its own F-Droid
repository, and as APKs on GitHub. iPhone, iPad, and Apple Watch get the weekly
beta through TestFlight, and unsigned nightly builds on GitHub.

## Install on Android

Choose one source. Google Play, F-Droid, and Obtainium get the weekly releases
and update the app for you. The nightly installs as its own app, separate from
the others, so you can keep both.

### Google Play (beta)

1. **Join the testers group.** Sign in to
   [tandem-testers](https://groups.google.com/g/tandem-testers) with the Google
   account you use on the phone, and join the group.
2. **Install from Google Play.** Open
   [Tandem on Google Play](https://play.google.com/store/apps/details?id=app.tandemforactual.android)
   on the phone and install it.

   :::tip[Check]

   The Play page shows an install button. If it says the app isn't available,
   wait a few minutes after joining the group and open the link again.

   :::

### F-Droid

Tandem has its own F-Droid repository with the weekly releases. The APKs are the
same signed files as the
[GitHub releases](https://github.com/Nischay-Pro/tandem/releases), and F-Droid
keeps the app up to date.

1. **Add the repository.** On the phone, open this link and choose your F-Droid
   client (F-Droid or Droid-ify):

   [https://tandem.nischay.pro/fdroid/repo?fingerprint=F5D43D808442C5EF07456A750766E005C39A065FAC19BE135BB772CB6A132AA0](https://tandem.nischay.pro/fdroid/repo?fingerprint=F5D43D808442C5EF07456A750766E005C39A065FAC19BE135BB772CB6A132AA0)

   To add it by hand, use the address `https://tandem.nischay.pro/fdroid/repo`
   and check that the client shows this fingerprint:

   ```text title="Repository fingerprint"
   F5D43D808442C5EF07456A750766E005C39A065FAC19BE135BB772CB6A132AA0
   ```

2. **Install Tandem for Actual Budget** from the repository.

F-Droid offers stable releases by default. To get the weekly betas, turn on
unstable updates in the client's settings.

The F-Droid build is the same app as the Google Play build. If F-Droid reports
a signature mismatch for an install from Google Play, uninstall that copy first.

### Obtainium

[Obtainium](https://github.com/ImranR98/Obtainium) installs the weekly releases
straight from GitHub.

1. **Add the app.** Tap **Add app** and enter
   `https://github.com/Nischay-Pro/tandem` as the source URL.
2. **Skip the nightly and watch builds.** Set **Filter release titles by regular
   expression** to `^Tandem [0-9]{4}\.[0-9]+\.[0-9]+$` and **Filter APKs by
   regular expression** to `^Tandem-[0-9.]+\.apk$`.
3. **Choose stable or beta.** Leave **Include prereleases** off for stable
   releases, or turn it on for the weekly betas. Then tap **Add** and install.

### Nightly APK from GitHub

1. **Download the APK and its checksum** from the
   [latest nightly release](https://github.com/Nischay-Pro/tandem/releases/tag/nightly).
   Download the phone/tablet `.apk` (the one without `-wear`) and its matching
   `.apk.sha256` file from the same release.

   :::tip[Check]

   Both file names contain the same nightly version and source commit. If
   either file is missing, wait for the next complete nightly release.

   :::

2. **Verify the downloaded APK** in the directory where you saved both files.
   On Linux or WSL, run `sha256sum`; on macOS, run `shasum`.

   <Tabs groupId="os">
   <TabItem value="linux" label="Linux or WSL">

   ```sh title="Verify the checksum"
   sha256sum -c Tandem-VERSION-COMMIT.apk.sha256
   ```

   </TabItem>
   <TabItem value="macos" label="macOS">

   ```sh title="Verify the checksum"
   shasum -a 256 -c Tandem-VERSION-COMMIT.apk.sha256
   ```

   </TabItem>
   </Tabs>

   Replace `VERSION-COMMIT` with the version and commit shown in the release.

   :::tip[Check]

   The command prints `OK`. If it reports a mismatch, delete both downloads and
   get them again from the same release.

   :::

   With the [GitHub CLI](https://cli.github.com/), you can also check that
   GitHub built the file from this repository:

   ```sh title="Verify the build attestation"
   gh attestation verify Tandem-VERSION-COMMIT.apk --repo Nischay-Pro/tandem
   ```

   The release also has a `-sbom.cdx.json` file: a CycloneDX list of the
   libraries in the Android app, for security scanners.

3. **Install the APK.** Open the verified APK file. Android may ask you to
   allow installation from that source.

   :::tip[Check]

   Tandem appears in the app list and opens. If Android blocks the
   installation, use its settings prompt for that file source, then reopen the
   APK.

   :::

## Connect to your budget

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

## Try Tandem with sample data

No Actual server yet? On the welcome screen, tap **Try with sample data** and pick an **Envelope budget** or a **Tracking budget**. Tandem builds a made-up household with a year of history on your device, dated up to today, and opens it.

- The sample never syncs and never reaches a server, widget, watch or automation app.
- It's read-only: changes are refused with a short explanation.
- To connect your own server, tap **Connect to Actual** on the **Sample data** card in Settings or on the **Switch budget** screen. Signing in removes the sample first. You can also remove it under **Settings → Local data and storage**.

## Use a local server address

If your operator provides a separate address for your home network or VPN,
open **Settings → Server and device → Local address**. Enter the address and
tap **Save and check**. Tandem uses it after verifying the server's identity.
It falls back to your main address when the local address is unavailable.

## Install on a Wear OS watch

The watch app signs in through the phone app, so install Tandem on the phone
first. If the phone app came from Google Play, open the Play Store on the watch
and install Tandem there.

For the nightly, the watch app is the `-wear.apk` in the same nightly release:

1. **Turn on Wi-Fi debugging on the watch.** In the watch's **Settings →
   Developer options**, turn on **ADB debugging** and **Debug over Wi-Fi**,
   then note the address it shows.
2. **Install the watch app** from a computer with Android's platform tools:

   ```sh title="Connect to the watch"
   adb connect WATCH-ADDRESS
   ```

   ```sh title="Install the watch app"
   adb -s WATCH-ADDRESS install Tandem-VERSION-COMMIT-wear.apk
   ```

   :::tip[Check]

   Tandem appears in the watch's app list and shows the phone's budget. If it
   asks to open the phone app, open Tandem on the phone once.

   :::

## Install on iPhone and iPad

### TestFlight (beta)

1. **Install TestFlight.** Get [TestFlight](https://apps.apple.com/app/testflight/id899247664)
   from the App Store on your iPhone or iPad.
2. **Join the Tandem beta.** Open the
   [Tandem public beta link](https://testflight.apple.com/join/TANDEM-LINK) on the
   device, then tap **Accept** and **Install**.
3. **Add the watch app.** The Apple Watch app comes with the iPhone app: open the
   Watch app on your iPhone and install Tandem from **Available apps**.

:::tip[Check]

Tandem appears on the home screen with a TestFlight dot next to its name.
TestFlight installs each weekly beta for you.

:::

### Nightly IPA from GitHub

Download the unsigned `.ipa`
and its `.ipa.sha256` checksum file from the
[latest nightly release](https://github.com/Nischay-Pro/tandem/releases/tag/nightly).
If a nightly has no `.ipa`, its iOS build didn't finish; use the previous one
from the [releases list](https://github.com/Nischay-Pro/tandem/releases).
Verify the checksum before installing (using `shasum -a 256 -c` on macOS or
`sha256sum -c` on Linux/WSL), or with
`gh attestation verify Tandem-VERSION-COMMIT.ipa --repo Nischay-Pro/tandem`,
then install the `.ipa` with AltStore or Sideloadly, which sign it with your
Apple ID.

The same `.ipa` installs on both iPhone and iPad and includes the embedded Apple
Watch app: after installing on an iPhone, add Tandem from the Watch app's
**Available apps**. Developers can also build the iOS app from the
[source instructions](../develop/build-from-source.md).
