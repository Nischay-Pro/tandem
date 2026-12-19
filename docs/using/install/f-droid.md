# F-Droid

Tandem has its own F-Droid repository with the weekly releases. The APKs are the
same signed files as the
[GitHub releases](https://github.com/Nischay-Pro/tandem/releases), and F-Droid
keeps the app up to date.

1. **Add the repository.** On your phone, tap
   **[Add Tandem to F-Droid](https://tandem.nischay.pro/fdroid/repo?fingerprint=F5D43D808442C5EF07456A750766E005C39A065FAC19BE135BB772CB6A132AA0)**
   and choose your client (F-Droid or Droid-ify).

   To add it manually, paste this repository address:

   ```text title="Repository address"
   https://tandem.nischay.pro/fdroid/repo
   ```

   Then verify that your client shows this fingerprint:

   ```text title="Repository fingerprint"
   F5D4 3D80 8442 C5EF 0745 6A75 0766 E005
   C39A 065F AC19 BE13 5BB7 72CB 6A13 2AA0
   ```

   <details>
   <summary>Copy fingerprint without spaces</summary>

   ```text title="Repository fingerprint (unspaced)"
   F5D43D808442C5EF07456A750766E005C39A065FAC19BE135BB772CB6A132AA0
   ```

   </details>

2. **Install Tandem for Actual Budget** from the repository.

F-Droid offers stable releases by default. To get the weekly betas, turn on
unstable updates in the client's settings.

The F-Droid build is the same app as the Google Play build. Neither uses Google
services, and the Wear OS watch link works with either. If F-Droid reports a
signature mismatch for an install from Google Play, uninstall that copy first.

Next, [connect to your budget](connect.md).
