# App and server versioning

The app syncs budgets with Actual directly. The compatibility suite runs
core round trips against the primary pinned release and also runs OpenID
and offline convergence scenarios against the previous pinned release.
Tandem's support policy covers the three latest Actual releases. See
[Actual compatibility tests](actual-compatibility-tests.md) for the test
matrix and the steps for updating the pins and fixtures.

## Extension sync

The optional extension sync service and the app also ship separately.
`GET /extension/v1/capabilities` needs no sign-in and returns:

| Field         | Meaning                                                                                                 |
| ------------- | ------------------------------------------------------------------------------------------------------- |
| `apiVersion`  | The contract version. It changes only when a request changes meaning.                                   |
| `features`    | Named behaviours the service supports, such as `planning-messages`.                                     |
| `budgetQuota` | The `messages` and `bytes` each budget may store. The app warns when its receipt photo limit won't fit. |

Rules for changes:

- **Add, don't change.** Add a field, value or route, and never change what an
  existing one means.
- **Name new behaviour** in the `features` list and have the app check for it.
- **Wait, don't fail.** Planning records that need a missing feature wait on the
  device and sync once the service reports it. Budget sync never waits on it.

Release versions and `apiVersion` are independent. Keep
`apiVersion` at `1` until the first public release.

## Version strings

Tandem follows Home Assistant's calendar versioning. `scripts/version.sh` is
the one place that computes a version. Every workflow, build script and the
Gradle and Xcode fallbacks call it.

| Build   | Version                  | Used for                                                        |
| ------- | ------------------------ | --------------------------------------------------------------- |
| Release | `YYYY.M.N`               | Git tag, GitHub release, every app, the extension sync image    |
| Nightly | `YYYY.M.N-nightly.<run>` | Nightly apps and the extension sync image built in the same run |
| Local   | `YYYY.M.N-local`         | Gradle, Xcode and API builds outside the release workflows      |

`N` counts the releases in a month from `0`. Nightly and local builds carry
the version of the next release, so they sort after the previous release and
before their own. The app compares the extension sync service's version in that order.

- **iOS:** `CFBundleShortVersionString` holds only `YYYY.M.N`, which is all
  Apple allows. The full version is in the `TandemVersion` Info.plist key,
  which the app shows. Every target takes its version from
  `mobile/iosApp/Configuration/Base.xcconfig`, which includes the generated,
  git-ignored `Version.xcconfig`.
- **Android version codes:** `400000000 + commits × 10`, plus `9` for a
  release, so a nightly always sits between the releases around it.
- **Extension sync:** the image takes its version as the `TANDEM_VERSION`,
  `TANDEM_COMMIT` and `TANDEM_BUILD_DATE` build arguments, which become
  environment variables and the `org.opencontainers.image.version`,
  `.revision` and `.created` labels. Without `TANDEM_VERSION` the service
  reports `YYYY.M.0-local` for the current month.

The image is reproducible: `TANDEM_BUILD_DATE` is the commit time, and the
same time is used as `SOURCE_DATE_EPOCH` for file timestamps. To check a
published image, rebuild it with
`scripts/check-api-image-reproducible.sh https://github.com/Nischay-Pro/tandem.git#<commit> <version> <commit> <build date>`,
using a `docker-container` Buildx builder. The printed config digest must
match the published `linux/amd64` image's.

## Nightlies

When the rolling nightly GitHub prerelease is updated, the workflow posts in
Discord's `#nightly-builds` and pings the nightly role. If the iOS upload
doesn't complete, the message lists Android and Wear OS. A failed Discord post
doesn't block or fail the nightly.

## Releases

Every Sunday `release.yml` takes the newest `main` commit that was tested on
a phone (see [Tested commits](#tested-commits)) and builds every platform
before it publishes anything. With no such commit it ends green and builds
nothing:

1. **Build:** the signed phone and Wear OS APKs and App Bundles with a
   CycloneDX SBOM of the phone app, the unsigned iOS app, the App Store
   iOS app (`ios-testflight.yml`), and the extension sync image, tested and
   pushed only as `tandem-api:release-<commit>`.
2. **Publish**, once every build succeeded: the GitHub prerelease with
   `SHA256SUMS`, build provenance and an SBOM attestation, the Google Play
   beta tracks and store listing, TestFlight, the F-Droid repository, and the
   `tandem-api:YYYY.M.N` and `beta` tags.

Each Sunday release is a beta on both stores: the Google Play testing track
and the TestFlight public beta. Promotion moves it to production a week later
(see [Promotion to stable](#promotion-to-stable)).

When the scheduled release sends an iOS build to the TestFlight public beta,
it posts in Discord's `#beta-testing` without a role ping. A failed Discord
post doesn't block or fail the release.

Run the workflow by hand for a hotfix release, or with `republish` to upload
an existing release to Google Play again.

#### Tested commits

A commit is released only when all of these hold:

- it is on `main` and newer than the newest release, and isn't released yet;
- its CI push run on `main` succeeded;
- a nightly built it completely, Android and iOS;
- its newest `Phone test` commit status is `success`.

After testing a nightly on a phone, record the result, using your own `gh`
login (write access is needed to set a status):

```sh
node scripts/phone-test.mjs 2026.12.16-nightly.44          # passed
node scripts/phone-test.mjs 2026.12.16-nightly.44 --failed # failed
```

The script takes the nightly version or the full commit sha, refuses a nightly
that is missing, incomplete or not on `main`, and sets the status. The newest
status per context counts, so `--failed` overrides an earlier pass. Add
`--dry-run` to only check. The status isn't a required check, so it can't
block a pull request, and anyone with write access to the repository can set it. Each run's summary lists why
newer commits were skipped. Only the 30 newest nightly runs are considered.

A commit whose CI run was cancelled (a newer push supersedes it) is skipped
with "no successful CI run on main". Re-run that push run of `ci.yml` with
`gh run rerun <run id>`: a success replaces the run's conclusion. A manual
start of `ci.yml` doesn't help, as it runs on the newest commit.

A hotfix follows the same path: merge the fix, let the nightly build it, test
that nightly, record the pass, then start `release.yml` by hand on `main`.
Nothing waits for Sunday.

- **Signing:** the key lives only in the `android-release` environment (see
  [Release secrets](#release-secrets)). Nightly builds use their own key and
  the `app.tandemforactual.android.nightly` id, kept in the `nightly`
  environment. The nightly APKs, SBOM and `.ipa` carry the same
  attestations as a release.
- **Google Play:** set the `PLAY_UPLOAD` repository variable to `true` and
  the `PLAY_SERVICE_ACCOUNT_JSON` secret in the `google-play` environment to
  also upload both bundles to the beta tracks.
- **TestFlight:** when the `app-store` environment has `APPLE_TEAM_ID`, the
  release archives the iOS app, signs it with Xcode's cloud-managed App Store
  certificate and uploads it after the GitHub release. It needs
  `ASC_KEY_P8_BASE64` (the base64 of an Admin App Store Connect API key),
  `ASC_KEY_ID` and `ASC_ISSUER_ID` in the same environment. Without
  `APPLE_TEAM_ID` the iOS store jobs are skipped. The build number is the run
  id followed by the attempt. Run `ios-testflight.yml` by hand with a version,
  or none for the newest release tag, to build and upload it again.
- **TestFlight public beta:** the external group is named `Public beta` and has
  its public link on: [testflight.apple.com/join/1WNxNEbT](https://testflight.apple.com/join/1WNxNEbT). The release
  adds its build to the group right after the upload: it waits for Apple to
  process the build, answers export compliance (no non-exempt encryption),
  sets the "What to Test" text from the release's `feat` and `fix` commits and
  submits the build for beta review. External testing also needs a feedback
  email and a privacy policy URL
  (`https://tandem.nischay.pro/docs/using/privacy`).
- **Store listing:** the text and images live in
  `fastlane/metadata/android/en-US/`. A release uploads them to Google Play
  when they changed since the previous release. A failed listing upload
  doesn't stop the release. On the 2nd of each month the screenshot workflow
  frames fresh captures with `scripts/screenshots/store-assets.mjs`, rebuilds
  the website screenshots with `scripts/screenshots/site-assets.mjs` (mapped in
  `site-images.json`), and opens a pull request when the images changed. Play's
  API has no foldable screenshots, so upload those in Play Console.
- **App Store listing:** the text lives in `fastlane/metadata/ios/`. See
  [App Store listing](#app-store-listing).
- **F-Droid:** the documentation site serves an F-Droid repository at
  `/fdroid/repo`, built by `scripts/build-fdroid-repo.sh` from the phone APKs
  of the last four releases, which the site hosts. F-Droid clients don't follow
  redirects, so the APKs can't stay on GitHub releases. The newest full release
  is the suggested version, so betas reach only clients with unstable updates
  on. Each release and promotion rebuilds the site. The index key lives in the
  `fdroid` environment. A new key makes every user add the repository again.

### Release secrets

Each job uses the one environment that holds exactly the secrets it needs, so
no job can read a key it doesn't use. Every environment can be used only from
`main`.

| Environment        | Secrets                                                                                                                                                      | Jobs                                                                        |
| ------------------ | ------------------------------------------------------------------------------------------------------------------------------------------------------------ | --------------------------------------------------------------------------- |
| `android-release`  | `ANDROID_RELEASE_KEYSTORE_BASE64`, `ANDROID_RELEASE_KEYSTORE_PASSWORD`, `ANDROID_RELEASE_KEY_ALIAS`, `ANDROID_RELEASE_KEY_PASSWORD`, `GRADLE_ENCRYPTION_KEY` | Android build in `release.yml`                                              |
| `google-play`      | `PLAY_SERVICE_ACCOUNT_JSON`, variable `PLAY_WEAR_TRACK`                                                                                                      | Play uploads and listing in `release.yml`, Play production in `promote.yml` |
| `app-store`        | `ASC_KEY_P8_BASE64`, `ASC_KEY_ID`, `ASC_ISSUER_ID`, `APPLE_TEAM_ID`, `GRADLE_ENCRYPTION_KEY`                                                                 | iOS build (`ios-testflight.yml`), TestFlight jobs, App Store submission     |
| `ios-device-build` | The four App Store secrets, `IOS_DEVICE_BUILD_RECIPIENT`, `IOS_DEVICE_UDID`, `GRADLE_ENCRYPTION_KEY`                                                         | `ios-device-build.yml`                                                      |
| `fdroid`           | `FDROID_REPO_KEYSTORE_BASE64`, `FDROID_REPO_KEYSTORE_PASSWORD`                                                                                               | F-Droid repository in `docs-site.yml`                                       |
| `release`          | The App Store secrets, `APP_REVIEW_*`, variables `APP_REVIEW_FIRST_NAME`, `APP_REVIEW_LAST_NAME`                                                             | `app-store-listing.yml`                                                     |
| `nightly`          | Nightly signing and upload keys                                                                                                                              | `nightly.yml`                                                               |
| `gradle-cache`     | `GRADLE_ENCRYPTION_KEY`                                                                                                                                      | Other Gradle jobs, on `main` only                                           |

Discord webhooks use repository Actions secrets:

| Repository secret          | Discord channel   |
| -------------------------- | ----------------- |
| `DISCORD_WEBHOOK_RELEASES` | `#releases`       |
| `DISCORD_WEBHOOK_NIGHTLY`  | `#nightly-builds` |
| `DISCORD_WEBHOOK_BETA`     | `#beta-testing`   |

To rotate a webhook, delete it in Discord, create a new webhook in the same
channel, and update the matching GitHub Actions secret.

The switches `PLAY_UPLOAD`, `PLAY_PRODUCTION`, `APP_STORE_SUBMIT` and
`RELEASE_HOLD` are repository variables, read by gate jobs that have no
environment. Jobs without secrets get no environment. Jobs that also run on
pull requests take `gradle-cache` only when they run on `main`, and read the
key only there. The key has no repository-level copy, so pull requests, the
merge queue, Dependabot branches and runs a workflow starts on them never get
it: they only read the Gradle cache and build the configuration cache afresh.
A job that would need
two environments is split, with artifacts passed between the parts.

The phone app's Play track comes from the optional `PLAY_TRACK` variable and
defaults to `alpha` when it is unset.

## Promotion to stable

A daily workflow promotes the newest prerelease that is at least seven days old
and newer than the current stable release. A newer prerelease from a manual
run (a hotfix) blocks older ones until it has had its own week. Newer Sunday
prereleases don't. Promotion marks the GitHub release as a full release and
latest, points the extension sync image's `stable` and `latest` tags at the
release's image without rebuilding it. Two repository variables also move
it to the stores (both are off until set to `true`):

- **`PLAY_PRODUCTION`:** moves the phone and Wear OS releases from their
  testing tracks to `production` and `wear:production`, keeping the bundles and
  release notes. Turn it on once Google grants the app production access.
- **`APP_STORE_SUBMIT`:** creates the App Store version, attaches the newest
  processed TestFlight build of the release, fills an empty What's New from the
  release's `feat`, `fix` and `perf` commits and submits it for review. Versions are
  released by hand after approval. Turn it on once the
  [App Store listing](#app-store-listing) is complete. It needs `APPLE_TEAM_ID`
  and the App Store Connect key used for TestFlight.

A successful promotion posts in Discord's `#releases` and pings the releases
role when the promoted version is newer than every published stable version.
Rollbacks and repeat promotions are silent. A failed Discord post doesn't block
or fail the promotion.

A switch that is off leaves a notice on the run and the store keeps the beta.

- **Hold one release:** add `[hold]` to its GitHub release title.
- **Hold all promotion:** set the `RELEASE_HOLD` repository variable to `true`.
- **Promote or roll back by hand:** run the workflow with a `version`. It skips
  the age and hotfix checks. Tick `force` to promote a held release. Promoting
  an older version moves `stable`, `latest` and the GitHub latest marker back.
  automatic promotion resumes with the first release newer than the one rolled
  back from.

## App Store listing

The App Store page for iPhone, iPad and Apple Watch is kept in
`fastlane/metadata/ios/` in fastlane `deliver`'s layout:

- `en-US/`: name, subtitle, description, keywords, promotional text and the
  support, marketing and privacy URLs.
- `primary_category.txt` and `secondary_category.txt`: App Store category ids.
- `copyright.txt`: the holder (the upload puts the current year in front).
- `review_information/notes.txt`: notes for App Review. The demo server's
  address and password come from the `APP_REVIEW_USERNAME` and
  `APP_REVIEW_PASSWORD` secrets, never the repo.

`scripts/check-app-store-metadata.py` runs in CI and enforces App Store
Connect's character limits, no "apple" in the listing text, no other
platforms or prices, and no keywords that repeat the name.

To update the listing:

1. Edit the files and merge the change.
2. For new screenshots, run `screenshots.yml` with `ios` or `store`. It
   captures an iPhone Pro Max (6.9"), a 13" iPad Pro and an Apple Watch Ultra
   and uploads them as the `app-store-screenshots` artifact, sorted into
   `en-US/` and kept for 90 days.
3. Run `app-store-listing.yml` with the release `version`, and tick
   `include_screenshots` to replace the screenshots too. It finds the App Store
   version for that release, renames an unsubmitted version with another
   number (such as `1.0`) or creates one, and sets the text, What's New from
   the release's `feat` and `fix` commits, the categories, the copyright, a
   manual release and the review details. Running it again changes only what
   differs. Screenshot sets whose files match are left alone.

The run needs the App Store Connect key used for TestFlight and, in the
`release` environment, the secrets `APP_REVIEW_USERNAME` (the demo server URL)
and `APP_REVIEW_PASSWORD` (its password), `APP_REVIEW_EMAIL` and
`APP_REVIEW_PHONE`, and the variables `APP_REVIEW_FIRST_NAME` and
`APP_REVIEW_LAST_NAME`.

### Set by hand in App Store Connect

The API can't set these, so set them once in App Store Connect:

- **App Privacy:** answer **No, we do not collect data from this app**. Tandem
  sends budget data only to servers the user runs or picks (their Actual
  server, extension sync server and WebDAV), and the opt-in lookups send no
  personal data and keep nothing for the developer (see the
  [privacy policy](../using/privacy.md)). The page then shows **Data Not
  Collected**.
- **Age rating:** answer **None** or **No** to every question, including
  unrestricted web access (links open in the browser), user-generated content,
  messaging, advertising, gambling and contests. The rating is 4+.
- **Content rights:** answer that the app contains, shows or accesses
  third-party content and that you have the rights to it: bank logos and
  investment prices appear when the user turns those lookups on.
- **Pricing and Availability:** price **Free** in every country. Remove
  **China mainland**, which needs a security assessment and an AIGC filing.
- **Agreements:** the Free Apps agreement is active by default. Accept any
  updated agreement under **Business**. Declare the EU trader status under
  **Business** so the app can be offered in the EU.
