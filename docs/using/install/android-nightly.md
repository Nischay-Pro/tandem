# Android nightly

The nightly APK is built from the latest source every night. It installs as its own app, separate from the Google Play, F-Droid, and Obtainium builds, so you can keep both.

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

Next, [connect to your budget](connect.md).
