# Wear OS

The watch app works through the phone app, so install Tandem on the phone
first. If the phone app came from Google Play, open the Play Store on the watch
and install Tandem there. Once both are installed,
[link the watch to the phone](../widgets/wear-os.md#link-your-phone).

The watch and the phone talk over Bluetooth alone, so the link needs no Google
services on either device. Every build works the same way, including the
F-Droid build and phones without Google services.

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

   Tandem appears in the watch's app list and offers **Link phone**. Link it
   from **Settings → Watch** on the phone, and the watch shows the phone's
   budget.

   :::
