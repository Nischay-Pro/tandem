import { statusFor } from "./phone-test.mjs";
import {
  ANDROID_JOB,
  chooseReleaseCommit,
  findNightly,
  IOS_JOB,
  parseTarget,
} from "./release-commit.mjs";
import assert from "node:assert/strict";
import { test } from "node:test";

const a = "a".repeat(40);
const b = "b".repeat(40);
const c = "c".repeat(40);

function run(
  runNumber,
  sha,
  jobs = { [ANDROID_JOB]: "success", [IOS_JOB]: "success" },
) {
  return { id: runNumber, runNumber, sha, jobs };
}

function facts(overrides = {}) {
  return {
    runs: [run(44, a)],
    ciPassed: [a, b, c],
    phoneTest: { [a]: "success", [b]: "success", [c]: "success" },
    released: [],
    olderThanReleased: [],
    onMain: [a, b, c],
    ...overrides,
  };
}

test("parses a nightly version or a full sha and rejects the rest", () => {
  assert.deepEqual(parseTarget("2026.12.16-nightly.44"), { runNumber: 44 });
  assert.deepEqual(parseTarget(a), { sha: a });
  assert.throws(() => parseTarget("2026.12.16"), /neither a nightly version/);
  assert.throws(() => parseTarget("abc123"), /neither a nightly version/);
});

test("finds a complete nightly by run number or sha", () => {
  const runs = [
    run(44, a),
    run(45, b, { [ANDROID_JOB]: "success", [IOS_JOB]: "in_progress" }),
  ];
  assert.equal(findNightly({ runNumber: 44 }, runs).sha, a);
  assert.equal(findNightly({ sha: a }, runs).runNumber, 44);
  assert.throws(() => findNightly({ runNumber: 45 }, runs), /iOS in_progress/);
  assert.throws(() => findNightly({ sha: c }, runs), /No nightly run/);
  assert.throws(() => findNightly({ runNumber: 9 }, runs), /run 9/);
});

test("picks the newest commit that passed everything", () => {
  const result = chooseReleaseCommit(facts({ runs: [run(44, a), run(45, b)] }));
  assert.equal(result.sha, b);
});

test("skips newer commits with a reason and falls back to an older tested one", () => {
  const result = chooseReleaseCommit(
    facts({
      runs: [run(44, a), run(45, b), run(46, c)],
      phoneTest: { [a]: "success", [b]: "failure" },
    }),
  );
  assert.equal(result.sha, a);
  assert.match(
    result.notes.join("\n"),
    /nightly 46\): it has no passing "Phone test" status/,
  );
  assert.match(
    result.notes.join("\n"),
    /nightly 45\): it has no passing "Phone test" status \(failure\)/,
  );
});

test("each rule blocks a commit", () => {
  const cases = [
    [{ runs: [run(44, a, { [ANDROID_JOB]: "success" })] }, /not complete/],
    [{ onMain: [] }, /not on main/],
    [{ released: [a] }, /already released/],
    [{ olderThanReleased: [a] }, /older than the newest release/],
    [{ ciPassed: [] }, /CI did not pass/],
    [{ phoneTest: {} }, /no passing "Phone test"/],
  ];
  for (const [overrides, reason] of cases) {
    const result = chooseReleaseCommit(facts(overrides));
    assert.equal(result.sha, "");
    assert.match(result.notes.join("\n"), reason);
    assert.match(result.notes.at(-1), /Nothing tested to release this week/);
  }
});

test("a commit with several nightlies is judged once and notes stay short", () => {
  const runs = Array.from({ length: 30 }, (_, i) =>
    run(i + 1, String(i % 10).repeat(40)),
  );
  const result = chooseReleaseCommit(
    facts({ runs, onMain: [], phoneTest: {} }),
  );
  assert.equal(result.sha, "");
  assert.equal(result.notes.length, 11);
});

test("the phone test status carries no device details", () => {
  assert.deepEqual(statusFor(run(44, a), false), {
    state: "success",
    context: "Phone test",
    description: "Passed on nightly 44",
  });
  assert.equal(statusFor(run(44, a), true).state, "failure");
});
