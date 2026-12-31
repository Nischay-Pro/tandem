# Contributing to Tandem

Help improve Tandem by reporting problems, translating the app, improving the
docs, or submitting code. Use the guides below to find the workflow for your
contribution.

## Report a problem or suggest a feature

Search [existing issues](https://github.com/Nischay-Pro/tandem/issues) first.
Use the [issue forms](https://github.com/Nischay-Pro/tandem/issues/new/choose)
for bugs, feature requests, usage questions, and docs corrections. Include the
affected device, app version from **About Tandem**, expected and actual
behavior, and steps to reproduce a bug. Include the Actual server version for
connection or sync problems. For a feature request, describe the budgeting
task and the outcome you want. Use fictional budget data and remove private
details from logs and screenshots.

For questions, you can also ask in the [Tandem Discord](https://discord.gg/cFBCySFqvn).
Report security vulnerabilities through [GitHub’s private reporting form](https://github.com/Nischay-Pro/tandem/security/advisories/new).
See the [security policy](https://github.com/Nischay-Pro/tandem/blob/main/SECURITY.md)
for supported versions and disclosure.

## Translate or improve the docs

- [Translate Tandem on Weblate](https://hosted.weblate.org/engage/tandem/) to
  contribute or review translations for the shared UI.
- See [UI wording](develop/ui-writing.md) for app text and [Feature docs](develop/feature-docs.md)
  for documenting a new or changed screen, setting, or app feature.

## Contribute code

1. [Build from source](develop/build-from-source.md) to set up the API, Android,
   Wear OS, or iOS. Use the [pinned toolchain](develop/toolchain.md) for the
   platform you are working on.
2. Read [Architecture and trust](concepts/architecture-and-trust.md) for the
   boundaries between the mobile app, Actual, and the optional Extension Sync
   service. For UI changes, reuse the [shared mobile UI parts](develop/ui-components.md).
3. [Test Tandem](develop/testing.md) and record the checks and device scenarios
   you ran. For sync changes, test the relevant offline and reconnect behavior
   with a [demo budget](develop/testing.md#demo-budget).
4. Follow the [pull request guide](develop/pull-requests.md) to prepare a focused PR.
   An issue or a draft PR is a good place to discuss changes that span several
   platforms or alter sync behavior.

## Contributor responsibilities and licensing

Tandem is licensed under [AGPL-3.0-or-later](https://github.com/Nischay-Pro/tandem/blob/main/LICENSE).
Submit material you have the right to contribute under that license, preserve
third-party notices, and verify compatibility before adding code, assets, or
dependencies. Read the [AI contribution policy](develop/ai-contributions.md)
for Tandem's review and accountability standards.
