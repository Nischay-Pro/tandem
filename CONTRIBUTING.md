# Contributing to Tandem

Tandem is an open-source, offline-first budgeting app for your own Actual
Budget server. It runs on Android, iPhone, iPad, Wear OS, and Apple Watch.
Bug reports, translations, documentation, testing, and code are welcome.

## Find work, report a bug, or suggest a feature

Browse the [open issues](https://github.com/Nischay-Pro/tandem/issues) before
starting. Add new evidence to an existing report when it covers the same issue.
For a change that affects several platforms, the data model, or sync behavior,
an issue or early draft PR is a good place to discuss the approach.

- **Bug reports.** Use the bug report form in the
  [issue chooser](https://github.com/Nischay-Pro/tandem/issues/new/choose).
  Describe what happened, what you expected, and how to reproduce it. Include
  the affected device and OS, the Tandem version from **About Tandem**, and the
  Actual server version if relevant. For sync problems, describe when the app
  was offline and what happened after reconnecting.
- **Feature requests.** Use the feature request form in the same chooser.
  Explain the budgeting task, who would benefit, and the outcome you want. If
  Actual Budget already handles the task, link to or describe its behavior.
- **Questions and docs corrections.** Use the usage question or documentation
  issue form, or ask in the [Tandem Discord](https://discord.gg/cFBCySFqvn).

Issues and PRs are public. Use fictional budgets and redact screenshots, logs,
and crash reports. Keep real budget files, transaction details, credentials,
and private server URLs out of public submissions.

## Set up your development environment

Use the [pinned toolchain](docs/develop/toolchain.md). The repository pins Node
and pnpm in [`mise.toml`](mise.toml) and Gradle through the wrapper in
[`mobile/`](mobile/). Install Docker with Compose v2 for the local API and
demo budget. Mobile builds use the Java version in the toolchain guide.

From a terminal:

```sh
git clone https://github.com/Nischay-Pro/tandem.git
cd tandem
pnpm install --frozen-lockfile
./scripts/install-git-hooks.sh
```

The [Git hook guide](docs/develop/testing.md#install-local-git-checks) explains
what runs at commit and push time, including light mode for machines that
cannot run Gradle. For repeatable app testing with fictional data, run
`pnpm demo:up` from the root. See the [demo budget guide](docs/develop/testing.md#demo-budget)
for the local server address and credentials.

The app syncs directly with Actual Budget. For changes to the optional Tandem
Extension Sync service, start the API and its PostgreSQL service from the
repository root:

```sh
docker compose -f docker-compose.dev.yml up --build api
```

See [Build Tandem from source](docs/develop/build-from-source.md#build-the-api)
for the capabilities check and how to connect that service to Actual.

### Android and Wear OS

Install the Android SDK specified in the toolchain guide and set
`ANDROID_HOME` if Gradle cannot find it. From the repository root:

```sh
cd mobile
./gradlew :androidApp:assembleDebug :wearApp:assembleDebug
```

The APKs are under `androidApp/build/outputs/apk/debug/` and
`wearApp/build/outputs/apk/debug/` relative to `mobile/`. Use the
[Android build guide](docs/develop/build-from-source.md#build-the-android-app)
for ADB installation. Verify the affected behavior on an emulator or device.
For watch features, check the watch flow and its interaction with the phone.

### iPhone, iPad, and Apple Watch

Use macOS with the pinned Xcode version and an Apple Silicon simulator. The
shared Compose build on macOS requires a merchant icon pack generated on Linux.
Follow the [iOS build guide](docs/develop/build-from-source.md#build-the-ios-app)
to generate and copy it. From `mobile/` on the Mac:

```sh
xcodebuild \
  -project iosApp/TandemForActual.xcodeproj \
  -scheme TandemForActual \
  -destination 'generic/platform=iOS Simulator' \
  ARCHS=arm64 ONLY_ACTIVE_ARCH=YES \
  CODE_SIGNING_ALLOWED=NO \
  build
```

The Xcode project builds and links the Kotlin framework. Use the simulator to
verify changes to the native host and shared UI. The
[iOS CI job](.github/workflows/ci.yml) also tests native host behavior and the
watch build when the change affects iOS.

## Work within Tandem's architecture

| Area                                                           | Where to work                                                                                                                                                                |
| -------------------------------------------------------------- | ---------------------------------------------------------------------------------------------------------------------------------------------------------------------------- |
| Shared Kotlin and Compose UI                                   | [`mobile/composeApp/`](mobile/composeApp/), with shared components under its `ui/design` package                                                                             |
| Local persistence and budget sync                              | [`mobile/data/`](mobile/data/)                                                                                                                                               |
| Kotlin HTTP clients for Actual and Extension Sync              | [`mobile/api-client/`](mobile/api-client/)                                                                                                                                   |
| Native app hosts and watch integration                         | [`mobile/androidApp/`](mobile/androidApp/), [`mobile/iosApp/`](mobile/iosApp/), [`mobile/wearApp/`](mobile/wearApp/), and [`mobile/watch-protocol/`](mobile/watch-protocol/) |
| Fastify API and PostgreSQL storage for optional Extension Sync | [`services/api/`](services/api/)                                                                                                                                             |
| Documentation and its Docusaurus site                          | [`docs/`](docs/) and [`website/`](website/)                                                                                                                                  |

- Keep shared behavior in the shared Kotlin modules and platform integrations
  in the appropriate host or platform source set. For data changes, preserve
  offline access and pending edits across reconnects and retries. Read the
  [offline sync and conflict guide](docs/using/offline-sync-and-conflicts.md).
- Reuse [shared UI components](docs/develop/ui-components.md) and follow the
  [UI wording guide](docs/develop/ui-writing.md). Put translatable copy and
  accessibility labels in resources where the UI uses Compose strings.
- Follow [.editorconfig](.editorconfig) and the existing ktlint, SwiftLint,
  ESLint, and Prettier conventions. Fix warnings and lint failures in the
  change. The [testing guide](docs/develop/testing.md#static-checks) describes
  the checks and stable dependency policy.
- For Extension Sync routes or schema changes, update the Fastify schema and
  Kotlin client as appropriate, regenerate the
  [OpenAPI contract](docs/api/openapi-v1.json) with `pnpm api:openapi:generate`,
  and update the relevant contract tests. See the
  [toolchain guide](docs/develop/toolchain.md#build-and-lint).

## Test and validate your change

Choose checks that cover the behavior you changed. For a bug fix, reproduce the
failure and cover the root cause with a regression test where practical.
For a sync or persistence change, exercise the relevant offline, reconnect,
retry, or upgrade case with a fictional budget.

| Change                             | Checks                                                                                                                                                                                                                                                                   |
| ---------------------------------- | ------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------ |
| Shared Kotlin, Android, or Wear OS | Run the affected JVM, Android host, or Android unit tests and lint tasks from the [mobile test guide](docs/develop/testing.md#mobile-checks). For example, run `./gradlew :composeApp:testAndroidHostTest :composeApp:ktlintCheck` from `mobile/` for shared UI changes. |
| iOS or watchOS                     | Build with Xcode on macOS and check the affected simulator flow. Use the [iOS CI job](.github/workflows/ci.yml) for Kotlin simulator and native host checks.                                                                                                             |
| Extension Sync API                 | From the repository root, run `docker compose -f docker-compose.dev.yml --profile test run --build --rm integration-tests`. This runs the quality gate with a disposable PostgreSQL database.                                                                            |
| Docs or translations               | Run `pnpm docs:check` for docs and `python3 scripts/check-translation-coverage.py` for changed translation resources. Format changed files with the repository's Prettier version.                                                                                       |

Review the required GitHub checks before merge. The
[CI and testing guide](docs/develop/testing.md) explains how checks are chosen
for docs-only changes, Android and iOS builds, and API compatibility.
Name the commands you ran, the platform or device you used, and what you
observed in the PR. Say which relevant checks you could not run.

## Commits and pull requests

- Keep the PR focused on one change. Target `main` unless the PR depends on
  another open branch. For a dependent PR, name that PR in the description.
- Use Conventional Commit titles for commits and PRs, such as
  `fix(sync): preserve queued edits after reconnect` or
  `docs: explain how to review a translation`. Leave the GitHub issue-number
  suffix off the PR title.
- Fill in the [PR template](.github/pull_request_template.md). CI requires a
  concrete **Summary** and **Testing** section. Include before and after
  screenshots or a short recording for visual changes, using demo data.
- Open a draft for early feedback if useful. Mark it ready for review when you
  want the full required checks to run. See the
  [PR guide](docs/develop/pull-requests.md) for the title types and CI rules.

## Translate Tandem or improve the docs

- **Translations.** Use [Tandem on Weblate](https://hosted.weblate.org/engage/tandem/)
  to translate or review the shared UI. Preserve placeholders and check the
  wording in context. For new English source text, edit the
  [Compose source strings](mobile/composeApp/src/commonMain/composeResources/values/strings.xml)
  and follow the [resource conventions](docs/develop/ui-writing.md#text-resources-and-translation).
  Missing translations fall back to English.
- **Documentation.** Start with the [docs index](docs/README.md). Use the
  labels people see in the app and test the steps you write. Update the relevant
  docs and [`docs/features.yml`](docs/features.yml) when you add or change a
  user-facing surface. The [feature docs guide](docs/develop/feature-docs.md)
  explains the mapping, screenshots, and validation.

## Report security vulnerabilities privately

Use the [private GitHub vulnerability form](https://github.com/Nischay-Pro/tandem/security/advisories/new).
Include the affected version, impact, and verified reproduction information
with sensitive data removed. Keep reports out of issues, PRs, and Discord.
See the [security policy](SECURITY.md) for supported versions and disclosure.

## AI and LLM contributions

**Tandem evaluates contributions based on their quality, correctness, security and maintainability—not on whether they were written by a human or generated by an AI.**

Human-written, AI-assisted, and entirely AI-generated patches are welcome.
We apply the same review and testing standards regardless of the tools used.
There is no requirement to disclose AI use, add an attribution tag, or name
a model. Follow the [existing PR format](docs/develop/pull-requests.md#code-and-attribution)
and keep tool names and attribution out of the PR description.

- **Own the submission.** The person submitting the patch owns the contribution
  and is accountable for it. Read and understand the entire change. Be able to
  explain your implementation choices, tradeoffs, and test results. You are
  responsible for its correctness, security, maintainability, and licensing.
- **Verify before submitting.** Test the behavior you claim. Fix the root cause
  of a bug instead of hiding an error, weakening a check, or suppressing a
  symptom. AI-generated reviews can help you spot problems. You remain
  responsible for reviewing the patch and confirming the findings.
- **Report evidence honestly.** Fabricated test results, benchmarks, and
  vulnerability reports are prohibited. Review any generated description or
  report for accuracy before posting it. We reject unverified, speculative,
  low-quality, and spam submissions regardless of origin.
- **Check rights and privacy.** Review generated code for license compatibility
  and third-party material as you would any other code. Use fictional examples
  when seeking help from external tools and keep credentials and private
  financial data out of their inputs.

## Licensing and contributor responsibilities

Tandem is licensed under [AGPL-3.0-or-later](LICENSE). Submit only material you
have the right to contribute under Tandem's license. Preserve applicable
copyright and license notices for third-party material, and verify license
compatibility before introducing code, assets, or dependencies. This applies
to generated material too. Tandem's
[dependency license check](docs/develop/testing.md#static-checks) covers
production npm packages.

Keep contributions reviewable, respond to feedback about your change, and
correct any claims that turn out to be inaccurate.
