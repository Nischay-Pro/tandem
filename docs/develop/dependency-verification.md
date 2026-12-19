# Gradle dependency verification

The mobile build checks every dependency and plugin Gradle downloads against
`mobile/gradle/verification-metadata.xml`. Signed artifacts are checked against
the public keys in `mobile/gradle/verification-keyring.keys`, and unsigned ones
against their SHA-256 checksum. A build that downloads an artifact the file
does not list, or one whose checksum or signature does not match, fails.

The file covers what Gradle resolves. The Android SDK, the Gradle distribution
(pinned by `distributionSha256Sum` in the wrapper properties) and the
toolchain the Kotlin/Native compiler downloads for itself are outside it.

## Update the metadata after changing a dependency

You don't need Gradle on your machine. CI regenerates the files on Linux and
macOS, so the iOS-only artifacts are included, and commits them to your branch.

1. **Push your change** to a branch in this repository and open a pull request.
   When it changes a file that can alter what Gradle resolves (any
   `*.gradle.kts`, `gradle.properties`, `mobile/gradle/libs.versions.toml`,
   the Gradle wrapper, a `buildSrc` or `build-logic` directory, or the
   verification files themselves), the **Maintenance: Gradle dependency
   verification** workflow starts on its own and adds the
   `regenerate-gradle-verification` label to show checksums are pending.
   Drafts wait until they are marked ready for review.

   **Check:** the run finishes and adds a `build: update Gradle dependency
verification metadata` commit to your branch, or leaves it as it is when
   nothing changed. Either way it posts a successful **Gradle dependency
   checksums** status on that commit and removes the label.

2. **Review the diff** of `verification-metadata.xml` before merging: new
   entries should match the dependencies you added.

3. **Pull the commit** before you push again:

   ```sh title="Update branch before regenerating metadata"
   git pull --rebase
   ```

**Required CI** fails while a pull request that changes those files has no
successful **Gradle dependency checksums** status on its latest commit. Every
push starts a new regeneration and cancels the one in progress, so wait for it
to finish. Removing the label changes nothing: the workflow adds it back until
the status is there, and drops it once a push leaves nothing to regenerate. Add
the label by hand to regenerate anyway. Pull requests
from forks can't run the workflow. A maintainer regenerates the metadata for
them.

The commit and the status come from the **In Tandem We Trust** GitHub App
(`in-tandem-we-trust[bot]`), installed on this repository only. Its key is kept
in the `tandem-bot` environment, which only the workflow's commit job and the
weekly baseline profile's refresh job use. The commit job mints a short-lived
token only after every script has run, and the refresh job mints one only after
checkout and the profile download. The refresh job runs only on main and asks only for
contents and pull requests, so it can push the profile branch and open a pull
request that CI runs on. **Required CI** accepts the status only when the App
posted it: any workflow can post statuses as `github-actions[bot]`, but only
those two jobs hold the App's key, and only the commit job asks for statuses.
Required CI also fails if anything under `.github/` other than those two jobs
mentions `TANDEM_BOT_` or the `tandem-bot` environment, if any expression reads
secrets or variables other than as `secrets.NAME` or `vars.NAME` (finding where
an expression ends as the runner does, and failing one that never ends), if an
environment name is neither plain text nor a single expression that is the whole
name and only chooses a literal by comparing `github.actor`, `github.event_name`
or `github.ref` with one, if any of those literals outside those jobs names the
`tandem-bot` environment, if `secrets: inherit` calls anything but a local
workflow, or if those keys or `inherit` are spelled in another case
(`scripts/check-bot-key-usage.py`, run with a hash-pinned PyYAML). That stops
such code from merging. It can't stop someone with write access from running a
workflow on a push. Because an App's push starts workflows like a person's, the
metadata commit gets its normal pull request checks, CodeQL included, without
anyone approving them. A new commit gets its status before it reaches the
branch, so those checks already see it. When nothing needed committing, the job
reruns the failed jobs of that commit's CI so they see the new status.

The workflow can't be started by hand. A run on the default branch would let the
branch's build write caches that the signed release builds restore.

### What a regeneration may change

Each run resolves everything from an empty Gradle cache, so its result depends
only on the build, then adds what it recorded to the base branch's files. It
only ever adds: entries for dependencies the build no longer uses stay. When
Gradle groups several groups under one key with a pattern, the run lists the
exact groups that key signed instead.

**Required CI** checks the same rules on every pull request, against the base
branch, so a hand edit can't loosen verification either:

- The `<configuration>` settings, apart from the trusted and ignored keys, match
  the base branch's and `main`'s byte for byte.
- No component, artifact, checksum, ignored key, trusted key or key scope is
  removed or changed, and no key leaves the keyring.
- A new trusted key, or a new scope for an existing one, names exact groups,
  never a pattern.
- No component, artifact or trusted key appears twice, since Gradle would merge
  the copies and accept either checksum.

Required CI and the regeneration run these checks with the base branch's
copies of `scripts/gradle-verification-metadata.py` and
`scripts/gradle-dependency-proof.py`, so a pull request can't change the rules
that judge it. A change to them takes effect once it is merged.

A deliberate change to the configuration needs its own pull request, approved by
the owner. `scripts/gradle-verification-metadata.py` holds these checks and
`scripts/tests/test_gradle_verification_metadata.py` tests them.

## Dependabot

Dependabot Gradle pull requests regenerate the metadata the same way. Their
runs get only Dependabot secrets, so the App's key and client ID are also kept
as the `TANDEM_BOT_KEY` and `TANDEM_BOT_CLIENT_ID` Dependabot repository
secrets. Without them the commit job fails and names the missing secret. Those
runs don't add or remove the label, because their token is read-only. Once the
workflow has pushed to a pull request, Dependabot no longer rebases it by
itself. When the pull request falls behind or the metadata conflicts with
another merged update, comment `@dependabot recreate`: Dependabot rebuilds the
branch and the workflow adds the metadata again.

## IDE source downloads

Sources and Javadoc jars are trusted without a checksum so that IDE sync can
download them. Everything the build compiles or packages is still verified.
