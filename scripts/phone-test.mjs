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

function main() {
  const [input, flag] = process.argv.slice(2);
  const failed = flag === "--failed";
  const dryRun = flag === "--dry-run";
  const repo = process.env.GITHUB_REPOSITORY ?? "Nischay-Pro/tandem";
  if (!input || (flag && !failed && !dryRun)) {
    throw new Error(
      "Usage: phone-test.mjs <nightly version or commit sha> [--failed|--dry-run]",
    );
  }
  const target = parseTarget(input);
  const run = findNightly(
    target,
    fetchNightlyRuns(
      repo,
      target.sha ? `&head_sha=${target.sha}` : "",
      (found) => (target.sha ? true : found.runNumber === target.runNumber),
    ),
  );
  const status = execFileSync(
    "gh",
    ["api", `repos/${repo}/compare/main...${run.sha}`, "--jq", ".status"],
    { encoding: "utf8" },
  ).trim();
  if (status !== "behind" && status !== "identical") {
    throw new Error(`${run.sha} is not on main.`);
  }
  const { state, context, description } = statusFor(run, failed);
  if (dryRun) {
    process.stdout.write(
      `Would set ${context}: ${state} on ${run.sha} (nightly ${run.runNumber}).\n`,
    );
    return;
  }
  execFileSync("gh", [
    "api",
    `repos/${repo}/statuses/${run.sha}`,
    "-f",
    `state=${state}`,
    "-f",
    `context=${context}`,
    "-f",
    `description=${description}`,
    "--silent",
  ]);
  process.stdout.write(
    `${context}: ${state} on ${run.sha} (nightly ${run.runNumber}).\n`,
  );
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
