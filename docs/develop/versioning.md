# App and server versioning

The app syncs budgets with Actual directly and is tested against one Actual
release at a time (see [Actual compatibility](../concepts/actual-compatibility.md)).
When Actual changes its sync protocol or schema, update the pinned release, the
recorded fixtures and the compatibility script together.

## Extension sync

The optional extension sync service and the app also ship separately.
`GET /extension/v1/capabilities` needs no sign-in and returns:

| Field         | Meaning                                                                                                |
| ------------- | ------------------------------------------------------------------------------------------------------ |
| `apiVersion`  | The contract version. It changes only when a request changes meaning.                                  |
| `features`    | Named behaviours the service supports, such as `planning-records`.                                     |
| `budgetQuota` | The `records` and `bytes` each budget may store. The app warns when its receipt photo limit won't fit. |

Rules for changes:

- **Add, don't change.** Add a field, value or route; never change what an
  existing one means.
- **Name new behaviour** in the `features` list and have the app check for it.
- **Wait, don't fail.** Planning records that need a missing feature wait on the
  device and sync once the service reports it. Budget sync never waits on it.

Release versions and `apiVersion` are independent. Keep
`apiVersion` at `1` until the first public release.

## Version strings

Tandem follows Home Assistant's calendar versioning. `scripts/version.sh` is
the one place that computes a version; every workflow, build script and the
Gradle and Xcode fallbacks call it.

| Build   | Version                  | Used for                                                        |
| ------- | ------------------------ | --------------------------------------------------------------- |
| Release | `YYYY.M.N`               | Git tag, GitHub release, every app, the extension sync image    |
| Nightly | `YYYY.M.N-nightly.<run>` | Nightly apps and the extension sync image built in the same run |
| Local   | `YYYY.M.N-local`         | Gradle, Xcode and API builds outside the release workflows      |

`N` counts the releases in a month from `0`. Nightly and local builds carry
the version of the next release, so they sort after the previous release and
before their own; the app compares the gateway's version in that order.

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

## Releases

Every Sunday `release.yml` takes the newest `main` commit that passed CI and,
if it isn't released yet, builds every platform before it publishes anything:

1. **Build:** the signed phone and Wear OS APKs and App Bundles with a
   CycloneDX SBOM of the phone app, the unsigned iOS app, the App Store
   iOS app (`ios-testflight.yml`), and the extension sync image, tested and
   pushed only as `tandem-api:release-<commit>`.
2. **Publish**, once every build succeeded: the GitHub prerelease with
   `SHA256SUMS`, build provenance and an SBOM attestation; the Google Play
   beta tracks and store listing; TestFlight; the F-Droid repository; and the
   `tandem-api:YYYY.M.N` and `beta` tags.

Each Sunday release is a beta on both stores: the Google Play testing track
and the TestFlight public beta. Promotion moves it to production a week later
(see [Promotion to stable](#promotion-to-stable)).

Run the workflow by hand for a hotfix release, or with `republish` to upload
an existing release to Google Play again.

- **Signing:** the key lives only in the `release` environment, which only
  `main` can use, as `ANDROID_RELEASE_KEYSTORE_BASE64`,
  `ANDROID_RELEASE_KEYSTORE_PASSWORD`, `ANDROID_RELEASE_KEY_ALIAS` and
  `ANDROID_RELEASE_KEY_PASSWORD`. Nightly builds use their own key and the
  `app.tandemforactual.android.nightly` id, kept in the `nightly` environment,
  which only `main` can use. The nightly APKs, SBOM and `.ipa` carry the same
  attestations as a release.
- **Google Play:** set the `PLAY_UPLOAD` variable to `true` and the
  `PLAY_SERVICE_ACCOUNT_JSON` secret in the `release` environment to also
  upload both bundles to the beta tracks.
- **TestFlight:** when the `release` environment has `APPLE_TEAM_ID`, the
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
  when they changed since the previous release; a failed listing upload
  doesn't stop the release. On the 2nd of each month the screenshot workflow
  frames fresh captures with `scripts/screenshots/store-assets.mjs`, rebuilds
  the website screenshots with `scripts/screenshots/site-assets.mjs` (mapped in
  `site-images.json`), and opens a pull request when the images changed. Play's
  API has no foldable screenshots, so upload those in Play Console.
- **F-Droid:** the documentation site serves an F-Droid repository at
  `/fdroid/repo`, built by `scripts/build-fdroid-repo.sh` from the phone APKs
  of the last four releases, which the site hosts. F-Droid clients don't follow
  redirects, so the APKs can't stay on GitHub releases. The newest full release
  is the suggested version, so betas reach only clients with unstable updates
  on. Each release and promotion rebuilds the site. The index key lives in the
  `release` environment as `FDROID_REPO_KEYSTORE_BASE64` and
  `FDROID_REPO_KEYSTORE_PASSWORD`; a new key makes every user add the
  repository again.

## Promotion to stable

A daily workflow promotes the newest prerelease that is at least seven days old
and newer than the current stable release. A newer prerelease from a manual
run (a hotfix) blocks older ones until it has had its own week; newer Sunday
prereleases don't. Promotion marks the GitHub release as a full release and
latest, points the extension sync image's `stable` and `latest` tags at the
release's image without rebuilding it. Two switches in the `release`
environment also move it to the stores; both are off until set to `true`:

- **`PLAY_PRODUCTION`:** moves the phone and Wear OS releases from their
  testing tracks to `production` and `wear:production`, keeping the bundles and
  release notes. Turn it on once Google grants the app production access.
- **`APP_STORE_SUBMIT`:** creates the App Store version, attaches the newest
  processed TestFlight build of the release and submits it for review. Turn it
  on once the App Store listing is complete (screenshots, description, privacy
  answers, age rating and review contact). It needs `APPLE_TEAM_ID` and the App
  Store Connect key used for TestFlight.

A switch that is off leaves a notice on the run and the store keeps the beta.

- **Hold one release:** add `[hold]` to its GitHub release title.
- **Hold all promotion:** set the `RELEASE_HOLD` repository variable to `true`.
- **Promote or roll back by hand:** run the workflow with a `version`. It skips
  the age and hotfix checks; tick `force` to promote a held release. Promoting
  an older version moves `stable`, `latest` and the GitHub latest marker back;
  automatic promotion resumes with the first release newer than the one rolled
  back from.
