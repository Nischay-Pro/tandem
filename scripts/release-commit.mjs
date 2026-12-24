#!/usr/bin/env node

import { execFileSync } from "node:child_process";
import { resolve } from "node:path";
import process from "node:process";
import { fileURLToPath } from "node:url";

export const PHONE_TEST = "Phone test";
export const ANDROID_JOB = "Build and sign the Android and Wear OS apps";
export const IOS_JOB = "Build the unsigned iOS app";
const NIGHTLY_VERSION = /^\d{4}\.\d+\.\d+-nightly\.(\d+)$/;
const SHA = /^[0-9a-f]{40}$/;
const RELEASE_TAG = /^\d{4}\.\d+\.\d+$/;
const MAX_NOTES = 10;

export function parseTarget(input) {
  const version = NIGHTLY_VERSION.exec(input);
  if (version) {
    return { runNumber: Number(version[1]) };
  }
  if (SHA.test(input)) {
    return { sha: input };
  }
  throw new Error(
    `${input} is neither a nightly version (2026.12.16-nightly.44) nor a full commit sha.`,
  );
}

export function nightlyComplete(run) {
  return run.jobs[ANDROID_JOB] === "success" && run.jobs[IOS_JOB] === "success";
}

export function findNightly(target, runs) {
  const matching = runs.filter((run) =>
    target.sha ? run.sha === target.sha : run.runNumber === target.runNumber,
  );
  if (matching.length === 0) {
    throw new Error(
      `No nightly run on main matches ${target.sha ?? `run ${target.runNumber}`}.`,
    );
  }
  const complete = matching.find(nightlyComplete);
  if (!complete) {
    const [run] = matching;
    throw new Error(
      `Nightly run ${run.runNumber} for ${run.sha} is not complete: Android ${run.jobs[ANDROID_JOB] ?? "missing"}, iOS ${run.jobs[IOS_JOB] ?? "missing"}.`,
    );
  }
  return complete;
}

export function chooseReleaseCommit({
  runs,
  ciPassed,
  phoneTest,
  released,
  olderThanReleased,
  onMain,
}) {
  if (
    runs.length > 0 &&
    !runs.some((run) => ANDROID_JOB in run.jobs || IOS_JOB in run.jobs)
  ) {
    throw new Error(
      `No nightly run has the jobs "${ANDROID_JOB}" or "${IOS_JOB}"; was a job renamed in nightly.yml?`,
    );
  }
  const notes = [];
  const seen = new Set();
  const ordered = [...runs].sort((a, b) => b.runNumber - a.runNumber);
  for (const first of ordered) {
    if (seen.has(first.sha)) {
      continue;
    }
    seen.add(first.sha);
    const run =
      ordered.find(
        (other) => other.sha === first.sha && nightlyComplete(other),
      ) ?? first;
    let reason = "";
    if (!nightlyComplete(run)) {
      reason = "its nightly is not complete on Android and iOS";
    } else if (!onMain.includes(run.sha)) {
      reason = "it is not on main";
    } else if (released.includes(run.sha)) {
      reason = "it is already released";
    } else if (olderThanReleased.includes(run.sha)) {
      reason = "it is older than the newest release";
    } else if (!ciPassed.includes(run.sha)) {
      reason = "no successful CI run on main";
    } else if (phoneTest[run.sha] !== "success") {
      reason = `it has no passing "${PHONE_TEST}" status${phoneTest[run.sha] ? ` (${phoneTest[run.sha]})` : ""}`;
    }
    if (!reason) {
      return {
        sha: run.sha,
        notes: [
          `${run.sha} (nightly ${run.runNumber}) is the newest tested commit.`,
          ...notes,
        ],
      };
    }
    if (notes.length < MAX_NOTES) {
      notes.push(
        `Skipped ${run.sha.slice(0, 12)} (nightly ${run.runNumber}): ${reason}.`,
      );
    }
  }
  notes.push("Nothing tested to release this week.");
  return { sha: "", notes };
}

function gh(args) {
  return execFileSync("gh", args, {
    encoding: "utf8",
    maxBuffer: 64 * 1024 * 1024,
  });
}

function git(args) {
  return execFileSync("git", args, { encoding: "utf8" }).trim();
}

function isAncestor(sha, ref) {
  try {
    execFileSync("git", ["merge-base", "--is-ancestor", sha, ref], {
      stdio: "ignore",
    });
    return true;
  } catch (error) {
    if (error.status === 1) {
      return false;
    }
    throw error;
  }
}

function lines(output) {
  return output
    .split("\n")
    .filter(Boolean)
    .map((line) => JSON.parse(line));
}

export function fetchNightlyRuns(
  repo,
  query = "",
  keep = () => true,
  pages = true,
) {
  const found = lines(
    gh([
      "api",
      ...(pages ? ["--paginate"] : []),
      `repos/${repo}/actions/workflows/nightly.yml/runs?branch=main&per_page=${pages ? 100 : 30}${query}`,
      "--jq",
      ".workflow_runs[] | {id, runNumber: .run_number, sha: .head_sha, status, conclusion}",
    ]),
  );
  return found.filter(keep).map((run) => {
    const jobs = Object.fromEntries(
      lines(
        gh([
          "api",
          `repos/${repo}/actions/runs/${run.id}/jobs?per_page=100`,
          "--jq",
          ".jobs[] | {name, conclusion: (.conclusion // .status)}",
        ]),
      ).map(({ name, conclusion }) => [name, conclusion]),
    );
    return { ...run, jobs };
  });
}

function phoneTestState(repo, sha) {
  const [state] = gh([
    "api",
    "--paginate",
    `repos/${repo}/commits/${sha}/statuses?per_page=100`,
    "--jq",
    `.[] | select(.context == "${PHONE_TEST}") | .state`,
  ]).split("\n");
  return state;
}

function ciPassedFor(repo, sha) {
  return (
    gh([
      "api",
      `repos/${repo}/actions/workflows/ci.yml/runs?head_sha=${sha}&branch=main&status=success`,
      "--jq",
      '[.workflow_runs[] | select(.event == "push" or .event == "workflow_dispatch")] | length',
    ]).trim() !== "0"
  );
}

function releasedCommits() {
  return git(["tag", "--list"])
    .split("\n")
    .filter((tag) => RELEASE_TAG.test(tag))
    .map((tag) => ({ tag, sha: git(["rev-parse", `${tag}^{commit}`]) }));
}

function gather(repo, mainRef) {
  const releases = releasedCommits();
  const newest = releases
    .map(({ tag }) => tag)
    .sort((a, b) => {
      const [x, y] = [a, b].map((tag) => tag.split(".").map(Number));
      return x[0] - y[0] || x[1] - y[1] || x[2] - y[2];
    })
    .at(-1);
  const newestSha = releases.find(({ tag }) => tag === newest)?.sha;
  const runs = fetchNightlyRuns(repo, "", () => true, false);
  const shas = [...new Set(runs.map((run) => run.sha))];
  const released = releases.map(({ sha }) => sha);
  const onMain = shas.filter((sha) => isAncestor(sha, mainRef));
  const olderThanReleased = newestSha
    ? shas.filter((sha) => sha !== newestSha && isAncestor(sha, newestSha))
    : [];
  const candidates = onMain.filter(
    (sha) => !released.includes(sha) && !olderThanReleased.includes(sha),
  );
  return {
    runs,
    onMain,
    released,
    olderThanReleased,
    ciPassed: candidates.filter((sha) => ciPassedFor(repo, sha)),
    phoneTest: Object.fromEntries(
      candidates.map((sha) => [sha, phoneTestState(repo, sha)]),
    ),
  };
}

function main() {
  const repo = process.env.GITHUB_REPOSITORY;
  if (!repo) {
    throw new Error("GITHUB_REPOSITORY is not set.");
  }
  const { sha, notes } = chooseReleaseCommit(
    gather(repo, process.argv[2] ?? "HEAD"),
  );
  for (const note of notes) {
    process.stderr.write(`${note}\n`);
  }
  if (sha) {
    process.stdout.write(`${sha}\n`);
  }
}

if (
  process.argv[1] &&
  resolve(process.argv[1]) === resolve(fileURLToPath(import.meta.url))
) {
  try {
    main();
  } catch (error) {
    process.stderr.write(`${error.message}\n`);
    process.exitCode = 1;
  }
}
