# Gradle dependency verification

The mobile build checks every dependency and plugin Gradle downloads against
`mobile/gradle/verification-metadata.xml`. Signed artifacts are checked against
the public keys in `mobile/gradle/verification-keyring.keys`; unsigned ones
against their SHA-256 checksum. A build that downloads an artifact the file
does not list, or one whose checksum or signature does not match, fails.

The file covers what Gradle resolves. The Android SDK, the Gradle distribution
(pinned by `distributionSha256Sum` in the wrapper properties) and the
toolchain the Kotlin/Native compiler downloads for itself are outside it.

## Update the metadata after changing a dependency

You don't need Gradle on your machine. CI regenerates the files on Linux and
macOS, so the iOS-only artifacts are included, and commits them to your branch.

1. **Push your change** to a branch in this repository and open a pull request
   (a draft is fine). CI fails with `Dependency verification failed` for the
   new artifacts.

2. **Add the `regenerate-gradle-verification` label** to the pull request:

   ```sh
   gh api -X POST repos/{owner}/{repo}/issues/<number>/labels \
     -f 'labels[]=regenerate-gradle-verification'
   ```

   **Check:** the **Maintenance: Gradle dependency verification** run finishes
   and adds a `build: update Gradle dependency verification metadata` commit to
   your branch, then starts CI on that commit.

3. **Review the diff** of `verification-metadata.xml` before merging: new
   entries should match the dependencies you added.

4. **Pull the commit** before you push again:

   ```sh
   git pull --rebase
   ```

Each run rebuilds the file from scratch, so entries for dependencies the build
no longer uses disappear. The workflow removes the label after every run,
whether or not it committed; add it again to regenerate after more changes.
Pull requests from forks can't use the label; a maintainer regenerates the
metadata for them.

The workflow can't be started by hand. A run on the default branch would let the
branch's build write caches that the signed release builds restore.

## Dependabot

Dependabot Gradle pull requests regenerate the metadata on their own. Once the
workflow has pushed to a pull request, Dependabot no longer rebases it by
itself. When the pull request falls behind or the metadata conflicts with
another merged update, comment `@dependabot recreate`: Dependabot rebuilds the
branch and the workflow adds the metadata again.

## IDE source downloads

Sources and Javadoc jars are trusted without a checksum so that IDE sync can
download them. Everything the build compiles or packages is still verified.
