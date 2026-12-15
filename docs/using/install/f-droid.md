# F-Droid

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

The F-Droid build is the same app as the Google Play build. Neither uses Google
services, and the Wear OS watch link works with either. If F-Droid reports a
signature mismatch for an install from Google Play, uninstall that copy first.

Next, [connect to your budget](connect.md).
