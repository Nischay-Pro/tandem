import { obsoleteNightlyVersionIds } from "./prune-nightly-api-versions.mjs";
import assert from "node:assert/strict";
import { test } from "node:test";

test("keeps the rolling tag and latest fourteen dated nightly versions", () => {
  const versions = Array.from({ length: 16 }, (_, index) => {
    const day = String(16 - index).padStart(2, "0");
    return {
      id: index + 1,
      metadata: {
        container: { tags: [`nightly-202611${day}`, `sha-${index}`] },
      },
    };
  });
  versions[0].metadata.container.tags.push("nightly");

  assert.deepEqual(obsoleteNightlyVersionIds([versions]), ["15", "16"]);
});

test("keeps duplicate digests that carry the rolling tag and ignores unrelated versions", () => {
  const pages = [
    [
      {
        id: 1,
        metadata: {
          container: { tags: ["nightly", "nightly-20260101", "sha-a"] },
        },
      },
      {
        id: 2,
        metadata: { container: { tags: ["nightly-20260101", "sha-b"] } },
      },
    ],
    [{ id: 3, metadata: { container: { tags: ["sha-c"] } } }],
  ];

  assert.deepEqual(obsoleteNightlyVersionIds(pages), []);
});

test("never prunes release images, even when they share a dated nightly tag", () => {
  const versions = Array.from({ length: 16 }, (_, index) => ({
    id: index + 1,
    metadata: {
      container: {
        tags: [`nightly-202611${String(16 - index).padStart(2, "0")}`],
      },
    },
  }));
  versions[14].metadata.container.tags.push("2026.11.2", "beta");
  versions[15].metadata.container.tags = ["2026.10.0"];
  const extra = [
    { id: 17, metadata: { container: { tags: ["2026.9.3"] } } },
    { id: 18, metadata: { container: { tags: ["stable", "latest"] } } },
  ];

  assert.deepEqual(obsoleteNightlyVersionIds([versions, extra]), []);
});

test("prunes old nightlies around a retained release", () => {
  const versions = Array.from({ length: 16 }, (_, index) => ({
    id: index + 1,
    metadata: {
      container: {
        tags: [`nightly-202611${String(16 - index).padStart(2, "0")}`],
      },
    },
  }));
  versions[15].metadata.container.tags.push("2026.11.0");

  assert.deepEqual(obsoleteNightlyVersionIds([versions]), ["15"]);
});
