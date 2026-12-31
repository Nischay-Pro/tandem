# Pull requests

For contributors opening a pull request. CI checks the title and description
described here. The [template](https://github.com/Nischay-Pro/tandem/blob/main/.github/pull_request_template.md) fills in
the structure for you.

## Scope

- **One feature per PR.** A reviewer should understand it in a few minutes.
  Split unrelated fixes, refactors and renames into their own PRs.
- **Open a draft early** so the direction can be checked before the work is
  finished. CI doesn't run on drafts: `Required CI` and the API breaking-change
  check fail at once until you mark the PR ready, which runs every check on its
  latest commit.
- **Document new features.** A new screen, setting, widget, notification or
  other user-facing feature ships with its docs and a `docs/features.yml`
  entry. See [Feature docs](feature-docs.md).
- **Stack dependent work.** When a PR builds on another open PR, base it on that
  branch and add `Stacked on #N.` to the description.

## Title

Use a [Conventional Commit](https://www.conventionalcommits.org/) title:
`type: summary`, for example `feat: add budget privacy mode` or
`fix(sync): keep pending changes after sign-in`. Don't add a `(#N)` suffix, because
GitHub adds the number to the squash commit. Commits on the branch follow the
same `type: summary` form.

Use `feat`, `fix`, `refactor`, `perf`, `docs`, `test`, `ci`, `build` or
`chore`, matching the type of change ticked in the template.

## Description

Two sections are required:

- **`## Summary`**: a short paragraph on what changed and why, then bold-led
  bullets for the details.
- **`## Testing`**: concrete bullets on how you checked it.

The template also has `## Type of change`, `## Screenshots` and
`## Checklist`. Add `### Bugs found while testing` under Summary when testing
turned up bugs you fixed. Use a table only for a real mapping, such as error to
action.

```md title="Pull request template"
## Summary

Sync Center now offers the step that fixes a failed sync instead of a retry
that fails the same way.

- **Sign in again** for expired or revoked sign-ins.
- **Check server address** when the address doesn't reach Tandem.

## Testing

- On a Fold emulator with the device revoked, Sync Center showed **Sign in
  again**, and the right password led back to "Synced just now".
- `SyncRecoveryTest` covers the error-to-action mapping.
- ktlint, Android host tests and the debug build
```

## Testing

Say what you ran and what it showed, not just that tests pass:

- the device or emulator scenario and the result you saw
- the test classes you added or changed
- the checks you ran, such as ktlint, host tests and the debug build.

See [Test Tandem](testing.md) for the commands.

## Screenshots

For UI changes, add before and after screenshots under `## Screenshots`. Use a
short recording for motion or transitions. Delete the section for changes with
no UI.

## Code and attribution

- **The submitting contributor owns the change.** Human-written and
  AI-generated patches go through the same review and testing. The contributor
  must understand and verify the entire change and is responsible for its
  correctness, security, maintainability, and licensing. See the
  [AI contribution policy](ai-contributions.md).
- **Keep code comments minimal.** Put the reasoning in the commit message or PR
  description instead.
- **Keep the description about the change.** Tool disclosure is not required.
  Leave tool and model names, tool attribution, and attribution trailers out
  of the description. Credit the submitting contributor for the work.

## What CI checks

The `Conventional PR title` job runs `scripts/check-pr-title.py` and
`scripts/check-pr-body.py` on every pull request, including when the title or
description is edited. The description check fails when:

- `## Summary` or `## Testing` is missing, empty or still holds the template
  hints
- it contains a recognized tool or model name, a tool-related term matched
  by the checker, a "Generated with" footer, a `Co-Authored-By` trailer, or
  a robot emoji. The checker scans the entire description, including comments.

Dependabot can't write these sections, so the `Maintenance: Dependabot PR description`
workflow replaces its description with a Summary (the "Bumps …" line) and a
Testing section whenever Dependabot opens or rewrites a pull request. The
description check reads the live description for Dependabot pull requests, so
it sees that change.

## Labels

The `Maintenance: Pull request labels` workflow labels pull requests from this
repository without running their code. Fork and Dependabot pull requests get a
read-only token, so the workflow skips them. Label those by hand:

- **Areas,** from the changed files (`.github/labeler.yml`): `android`, `ios`,
  `wear`, `watch`, `widgets`, `mobile-core`, `api`, `docs`, `ci`,
  `dependencies` and `translations`. They follow the pull request as it changes.
- **Type,** from the title: `feat` is `enhancement`, `fix` is `bug`, `perf` is
  `performance`, a `security` type or scope is `security`, and every other type
  is `internal`. Editing the title updates it.

The GitHub release notes group pull requests by type label into Security, New,
Fixes and Performance, leave out `internal` and Dependabot pull requests, and
show each title as a plain sentence without its `type(scope):` prefix. The
store notes list the `feat`, `fix` and `perf` titles the same way.
`scripts/github-labels.sh` creates the labels, and the workflow runs it when
the list changes or on demand.

Run the description check on a saved description with `python3 scripts/check-pr-body.py body.md`,
or on an existing PR:

```sh title="Check PR description locally"
gh pr view 60 --json body -q .body | python3 scripts/check-pr-body.py -
```
