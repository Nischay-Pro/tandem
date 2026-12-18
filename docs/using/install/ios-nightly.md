# iOS nightly

Download the unsigned `.ipa`
and its `.ipa.sha256` checksum file from the
[latest nightly release](https://github.com/Nischay-Pro/tandem/releases/tag/nightly).
If a nightly has no `.ipa`, its iOS build didn't finish — use the previous one
from the [releases list](https://github.com/Nischay-Pro/tandem/releases).
Verify the checksum before installing (using `shasum -a 256 -c` on macOS or
`sha256sum -c` on Linux/WSL), or with
`gh attestation verify Tandem-VERSION-COMMIT.ipa --repo Nischay-Pro/tandem`,
then install the `.ipa` with AltStore or Sideloadly, which sign it with your
Apple ID.

The same `.ipa` installs on both iPhone and iPad and includes the embedded Apple
Watch app: after installing on an iPhone, add Tandem from the Watch app's
**Available apps**. Developers can also build the iOS app from the
[source instructions](../../develop/build-from-source.md).

Next, [connect to your budget](connect.md).
