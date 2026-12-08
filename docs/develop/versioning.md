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

| Build         | Version                    | Used for                                                                         |
| ------------- | -------------------------- | -------------------------------------------------------------------------------- |
| Release       | `YYYY.M.N`                 | Git tag, GitHub release, Android and Wear OS `versionName`, extension sync image |
| Nightly       | `YYYY.MM.DD-nightly.<run>` | Nightly app and the extension sync image built in the same run                   |
| Local and dev | `dev`                      | Anything built outside the release workflows                                     |

The extension sync image takes its version as the `TANDEM_VERSION`,
`TANDEM_COMMIT` and `TANDEM_BUILD_DATE` build arguments, which become
environment variables and the `org.opencontainers.image.version`, `.revision`
and `.created` labels.

The image is reproducible: `TANDEM_BUILD_DATE` is the commit time, and the
same time is used as `SOURCE_DATE_EPOCH` for file timestamps. To check a
published image, rebuild it with
`scripts/check-api-image-reproducible.sh https://github.com/Nischay-Pro/tandem.git#<commit> <version> <commit> <build date>`,
using a `docker-container` Buildx builder. The printed config digest must
match the published `linux/amd64` image's.

## Releases

Android versions follow the calendar: `YYYY.M.N`, where `N` counts the
releases in that month from `0`. Every Sunday the prerelease workflow takes
the newest `main` commit that passed CI and, if it isn't released yet, signs
the phone and Wear OS apps with the release key and publishes the APKs, App
Bundles, a CycloneDX SBOM of the phone app's libraries
(`Tandem-YYYY.M.N-sbom.cdx.json`) and `SHA256SUMS` as a GitHub prerelease with
build provenance attestations and an SBOM attestation on the phone APK. It then builds, tests and pushes the extension sync image from
the same commit as `tandem-api:YYYY.M.N` and `tandem-api:beta`, with the same
provenance and signature as the nightly image. Nightly pruning never removes
release images. Run the workflow by hand for an extra release. To ship a
prerelease, publish it as a full release on GitHub.

- **Signing:** the key lives only in the `release` environment, which only
  `main` can use, as `ANDROID_RELEASE_KEYSTORE_BASE64`,
  `ANDROID_RELEASE_KEYSTORE_PASSWORD`, `ANDROID_RELEASE_KEY_ALIAS` and
  `ANDROID_RELEASE_KEY_PASSWORD`. Nightly builds use their own key and the
  `app.tandemforactual.android.nightly` id, kept in the `nightly` environment,
  which only `main` can use. The nightly APKs, SBOM and `.ipa` carry the same
  attestations as a weekly release.
- **Version codes:** the commit count of the released commit, shared by the
  phone and watch apps, so every release installs over the last.
- **Google Play:** set the `PLAY_UPLOAD` variable and the
  `PLAY_SERVICE_ACCOUNT_JSON` secret to also upload both bundles to the beta
  tracks.
- **TestFlight:** when the `release` environment has `APPLE_TEAM_ID`, a
  release starts `ios-testflight.yml` on `main`, which archives the iOS app
  from the release tag, signs it with Xcode's cloud-managed App Store
  certificate and uploads it to App Store Connect for TestFlight. It needs
  `ASC_KEY_P8_BASE64` (the base64 of an Admin App Store Connect API key),
  `ASC_KEY_ID` and `ASC_ISSUER_ID` in the same environment. The build number
  is the run id followed by the attempt, so it grows with every run and
  rerun. A failed upload doesn't stop the release; run `ios-testflight.yml`
  by hand with a version, or none for the newest release tag, to retry.
- **Store listing:** the text and images live in
  `fastlane/metadata/android/en-US/`. A release uploads them to Google Play
  when they changed since the previous release; a failed listing upload
  doesn't stop the release. On the 2nd of each month the screenshot workflow
  frames fresh captures with `scripts/screenshots/store-assets.mjs` and opens
  a pull request when the images changed. Play's API has no foldable
  screenshots, so upload those in Play Console.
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
latest, and points the extension sync image's `stable` and `latest` tags at the
release's image without rebuilding it.

- **Hold one release:** add `[hold]` to its GitHub release title.
- **Hold all promotion:** set the `RELEASE_HOLD` repository variable to `true`.
- **Promote or roll back by hand:** run the workflow with a `version`. It skips
  the age and hotfix checks; tick `force` to promote a held release. Promoting
  an older version moves `stable`, `latest` and the GitHub latest marker back;
  automatic promotion resumes with the first release newer than the one rolled
  back from.
