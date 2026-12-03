import { choosePromotion, compareVersions } from "./promote-stable.mjs";
import assert from "node:assert/strict";
import { execFileSync } from "node:child_process";
import { mkdtempSync, writeFileSync } from "node:fs";
import { tmpdir } from "node:os";
import { dirname, join } from "node:path";
import process from "node:process";
import { test } from "node:test";
import { fileURLToPath } from "node:url";

const now = "2026-12-20T06:00:00Z";

function beta(tag, publishedAt, event = "schedule", extra = {}) {
  return {
    tag,
    title: `Tandem ${tag}`,
    prerelease: true,
    draft: false,
    publishedAt,
    event,
    ...extra,
  };
}

function stable(tag) {
  return beta(tag, "2026-11-01T06:00:00Z", "schedule", { prerelease: false });
}

test("orders versions numerically", () => {
  assert.ok(compareVersions("2026.12.10", "2026.12.9") > 0);
  assert.ok(compareVersions("2027.1.0", "2026.12.9") > 0);
  assert.equal(compareVersions("2026.12.1", "2026.12.1"), 0);
});

test("promotes a beta exactly seven days old but not one a second younger", () => {
  const releases = [
    stable("2026.11.0"),
    beta("2026.12.2", "2026-12-13T06:00:00Z"),
  ];
  assert.equal(choosePromotion({ releases, now }).version, "2026.12.2");

  const younger = [
    stable("2026.11.0"),
    beta("2026.12.2", "2026-12-13T06:00:01Z"),
  ];
  const result = choosePromotion({ releases: younger, now });
  assert.equal(result.version, "");
  assert.match(result.notes.join("\n"), /2026\.12\.2: it is under 7 days old/);
});

test("a newer scheduled beta does not block an older eligible one", () => {
  const releases = [
    stable("2026.11.0"),
    beta("2026.12.3", "2026-12-19T06:00:00Z"),
    beta("2026.12.2", "2026-12-12T06:00:00Z"),
    beta("2026.12.1", "2026-12-05T06:00:00Z"),
  ];
  const result = choosePromotion({ releases, now });
  assert.equal(result.version, "2026.12.2");
  assert.match(result.notes[0], /Skipped 2026\.12\.3/);
});

test("a newer hotfix blocks every older beta until it is eligible itself", () => {
  const releases = [
    stable("2026.11.0"),
    beta("2026.12.3", "2026-12-18T06:00:00Z", "workflow_dispatch"),
    beta("2026.12.2", "2026-12-12T06:00:00Z"),
    beta("2026.12.1", "2026-12-05T06:00:00Z"),
  ];
  const result = choosePromotion({ releases, now });
  assert.equal(result.version, "");
  assert.match(
    result.notes.join("\n"),
    /2026\.12\.2: the newer hotfix 2026\.12\.3/,
  );
  assert.match(
    result.notes.join("\n"),
    /2026\.12\.1: the newer hotfix 2026\.12\.3/,
  );

  assert.equal(
    choosePromotion({ releases, now: "2026-12-25T06:00:00Z" }).version,
    "2026.12.3",
  );
});

test("a release with no known creating run counts as a hotfix", () => {
  const releases = [
    beta("2026.12.3", "2026-12-18T06:00:00Z", null),
    beta("2026.12.2", "2026-12-12T06:00:00Z"),
  ];
  assert.equal(choosePromotion({ releases, now }).version, "");
});

test("an eligible hotfix older than a scheduled beta is promoted", () => {
  const releases = [
    stable("2026.11.0"),
    beta("2026.12.3", "2026-12-19T06:00:00Z"),
    beta("2026.12.2", "2026-12-10T06:00:00Z", "workflow_dispatch"),
  ];
  assert.equal(choosePromotion({ releases, now }).version, "2026.12.2");
});

test("skips held betas and promotes the next eligible one", () => {
  const releases = [
    stable("2026.11.0"),
    beta("2026.12.2", "2026-12-12T06:00:00Z", "schedule", {
      title: "Tandem 2026.12.2 [HOLD]",
    }),
    beta("2026.12.1", "2026-12-05T06:00:00Z"),
  ];
  const result = choosePromotion({ releases, now });
  assert.equal(result.version, "2026.12.1");
  assert.match(result.notes[0], /2026\.12\.2: it is on hold/);
});

test("a held hotfix still blocks older betas", () => {
  const releases = [
    beta("2026.12.2", "2026-12-12T06:00:00Z", "workflow_dispatch", {
      title: "Tandem 2026.12.2 [hold]",
    }),
    beta("2026.12.1", "2026-12-05T06:00:00Z"),
  ];
  assert.equal(choosePromotion({ releases, now }).version, "");
});

test("never promotes a beta at or below the current stable", () => {
  const releases = [
    stable("2026.12.2"),
    beta("2026.12.1", "2026-12-05T06:00:00Z"),
    beta("2026.12.0", "2026-12-01T06:00:00Z"),
  ];
  const result = choosePromotion({ releases, now });
  assert.equal(result.version, "");
  assert.deepEqual(result.notes, ["Nothing newer than 2026.12.2 is eligible."]);
});

test("ignores drafts and non-version tags such as nightly", () => {
  const releases = [
    beta("nightly", "2026-11-01T06:00:00Z"),
    beta("2026.12.2", "2026-12-01T06:00:00Z", "schedule", { draft: true }),
  ];
  const result = choosePromotion({ releases, now });
  assert.equal(result.version, "");
  assert.deepEqual(result.notes, ["No beta is eligible yet."]);
});

test("a requested version skips the age and hotfix checks", () => {
  const releases = [
    stable("2026.11.0"),
    beta("2026.12.3", "2026-12-19T06:00:00Z", "workflow_dispatch"),
    beta("2026.12.2", "2026-12-19T05:00:00Z"),
  ];
  assert.equal(
    choosePromotion({ releases, now, version: "2026.12.2" }).version,
    "2026.12.2",
  );
});

test("a requested held version needs force", () => {
  const releases = [
    beta("2026.12.2", "2026-12-12T06:00:00Z", "schedule", {
      title: "Tandem 2026.12.2 [hold]",
    }),
  ];
  assert.throws(
    () => choosePromotion({ releases, now, version: "2026.12.2" }),
    /on hold/,
  );
  assert.equal(
    choosePromotion({ releases, now, version: "2026.12.2", force: true })
      .version,
    "2026.12.2",
  );
});

test("rolls back to an older full release and refuses unknown versions", () => {
  const releases = [stable("2026.12.3"), stable("2026.12.1")];
  assert.equal(
    choosePromotion({ releases, now, version: "2026.12.1" }).version,
    "2026.12.1",
  );
  assert.throws(
    () => choosePromotion({ releases, now, version: "2026.12.9" }),
    /not a published release/,
  );
});

test("prints the chosen version and writes the reasons to stderr", () => {
  const dir = mkdtempSync(join(tmpdir(), "promote-stable-"));
  const input = join(dir, "input.json");
  writeFileSync(
    input,
    JSON.stringify({
      releases: [beta("2026.12.2", "2026-12-01T06:00:00Z")],
      now,
    }),
  );
  const script = join(
    dirname(fileURLToPath(import.meta.url)),
    "promote-stable.mjs",
  );
  const stdout = execFileSync(process.execPath, [script, input], {
    encoding: "utf8",
    stdio: ["ignore", "pipe", "ignore"],
  });
  assert.equal(stdout, "2026.12.2\n");
});
