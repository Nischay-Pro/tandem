#!/usr/bin/env node

import {
  fetchNightlyRuns,
  findNightly,
  parseTarget,
  PHONE_TEST,
} from "./release-commit.mjs";
import { execFileSync } from "node:child_process";
import { resolve } from "node:path";
import process from "node:process";
import { fileURLToPath } from "node:url";

export function statusFor(run, failed) {
  return {
    state: failed ? "failure" : "success",
    context: PHONE_TEST,
    description: `${failed ? "Failed" : "Passed"} on nightly ${run.runNumber}`,
  };
}

const real = {
  fetchRuns: fetchNightlyRuns,
  compare: (repo, sha) =>
    execFileSync(
      "gh",
      ["api", `repos/${repo}/compare/main...${sha}`, "--jq", ".status"],
      { encoding: "utf8" },
    ).trim(),
  setStatus: (repo, sha, { state, context, description }) =>
    execFileSync("gh", [
      "api",
      `repos/${repo}/statuses/${sha}`,
      "-f",
      `state=${state}`,
      "-f",
      `context=${context}`,
      "-f",
      `description=${description}`,
      "--silent",
    ]),
};

export function recordPhoneTest(args, repo, deps = real) {
  const [input, flag] = args;
  const failed = flag === "--failed";
  const dryRun = flag === "--dry-run";
  if (!input || (flag && !failed && !dryRun)) {
    throw new Error(
      "Usage: phone-test.mjs <nightly version or commit sha> [--failed|--dry-run]",
    );
  }
  const target = parseTarget(input);
  const run = findNightly(
    target,
    deps.fetchRuns(
      repo,
      target.sha ? `&head_sha=${target.sha}` : "",
      (found) => (target.sha ? true : found.runNumber === target.runNumber),
    ),
  );
  const status = deps.compare(repo, run.sha);
  if (status !== "behind" && status !== "identical") {
    throw new Error(`${run.sha} is not on main.`);
  }
  const result = statusFor(run, failed);
  if (dryRun) {
    return `Would set ${result.context}: ${result.state} on ${run.sha} (nightly ${run.runNumber}).`;
  }
  deps.setStatus(repo, run.sha, result);
  return `${result.context}: ${result.state} on ${run.sha} (nightly ${run.runNumber}).`;
}

function main() {
  const repo = process.env.GITHUB_REPOSITORY ?? "Nischay-Pro/tandem";
  process.stdout.write(`${recordPhoneTest(process.argv.slice(2), repo)}\n`);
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
