import {
  findBrokenLinks,
  findStaleTerms,
  findUnindexedDocs,
  markdownFiles,
  pinnedPnpmVersion,
  versionMentionErrors,
} from "./check-docs.mjs";
import assert from "node:assert/strict";
import { mkdirSync, mkdtempSync, rmSync, writeFileSync } from "node:fs";
import { tmpdir } from "node:os";
import { join } from "node:path";
import test from "node:test";

test("discovers Markdown files without Git and skips generated data", () => {
  const root = mkdtempSync(join(tmpdir(), "tandem-doc-files-"));
  try {
    mkdirSync(join(root, "docs", "nested"), { recursive: true });
    mkdirSync(join(root, ".dev-tmp"), { recursive: true });
    mkdirSync(join(root, "node_modules", "package"), { recursive: true });
    writeFileSync(join(root, ".dockerignore"), "/STATUS.md\n");
    writeFileSync(join(root, "README.md"), "# Tandem\n");
    writeFileSync(join(root, "docs", "nested", "guide.md"), "# Guide\n");
    writeFileSync(join(root, ".dev-tmp", "local.md"), "# Local\n");
    writeFileSync(join(root, "STATUS.md"), "# Local status\n");
    writeFileSync(
      join(root, "node_modules", "package", "README.md"),
      "# Generated dependency\n",
    );

    assert.deepEqual(markdownFiles(root, "git-executable-not-installed"), [
      "README.md",
      join("docs", "nested", "guide.md"),
    ]);
  } finally {
    rmSync(root, { recursive: true, force: true });
  }
});

test("requires every prose page under docs to appear in its index", () => {
  const root = mkdtempSync(join(tmpdir(), "tandem-doc-index-"));
  try {
    mkdirSync(join(root, "docs", "deploy"), { recursive: true });
    writeFileSync(
      join(root, "docs", "README.md"),
      "[Install](deploy/install.md)\n",
    );
    writeFileSync(join(root, "docs", "deploy", "install.md"), "# Install\n");
    writeFileSync(join(root, "docs", "deploy", "backup.md"), "# Backup\n");

    assert.deepEqual(
      findUnindexedDocs(root, [
        "docs/README.md",
        "docs/deploy/install.md",
        "docs/deploy/backup.md",
      ]),
      ["docs/README.md is missing index entry for docs/deploy/backup.md."],
    );
    assert.deepEqual(
      findUnindexedDocs(root, ["docs/README.md", "docs/deploy/install.md"]),
      [],
    );
  } finally {
    rmSync(root, { recursive: true, force: true });
  }
});

test("checks local file links and GitHub-style heading anchors", () => {
  const root = mkdtempSync(join(tmpdir(), "tandem-doc-links-"));
  try {
    mkdirSync(join(root, "docs"));
    writeFileSync(
      join(root, "README.md"),
      "[guide](docs/guide.md?raw=1#quick-start)\n",
    );
    writeFileSync(join(root, "docs/guide.md"), "# Quick start\n");

    assert.deepEqual(findBrokenLinks(root, ["README.md", "docs/guide.md"]), []);
  } finally {
    rmSync(root, { recursive: true, force: true });
  }
});

test("builds heading anchors the way the docs site does", () => {
  const root = mkdtempSync(join(tmpdir(), "tandem-doc-slugs-"));
  try {
    writeFileSync(
      join(root, "README.md"),
      [
        "[site](guide.md#local--lan-address)",
        "[collapsed](guide.md#local-lan-address)",
        "[code](guide.md#appfunctions-open_app_feature)",
      ].join("\n"),
    );
    writeFileSync(
      join(root, "guide.md"),
      "# Local / LAN address\n\n## AppFunctions (\x60OPEN_APP_FEATURE\x60)\n",
    );

    assert.deepEqual(findBrokenLinks(root, ["README.md", "guide.md"]), [
      join(root, "README.md") +
        ": 2: missing heading #local-lan-address in " +
        join(root, "guide.md"),
    ]);
  } finally {
    rmSync(root, { recursive: true, force: true });
  }
});

test("reports missing files and anchors while ignoring code and external links", () => {
  const root = mkdtempSync(join(tmpdir(), "tandem-doc-links-"));
  const tick = String.fromCharCode(96);
  try {
    writeFileSync(
      join(root, "README.md"),
      [
        "[missing file](nope.md)",
        "[missing heading](guide.md#not-there)",
        "[external](https://example.com)",
        tick + "[inline code](also-missing.md)" + tick,
        tick.repeat(3) + "md",
        "[fenced code](still-missing.md)",
        tick.repeat(3),
      ].join("\n"),
    );
    writeFileSync(join(root, "guide.md"), "# Present\n");

    assert.deepEqual(findBrokenLinks(root, ["README.md", "guide.md"]), [
      join(root, "README.md") + ": 1: missing local link nope.md",
      join(root, "README.md") +
        ": 2: missing heading #not-there in " +
        join(root, "guide.md"),
    ]);
  } finally {
    rmSync(root, { recursive: true, force: true });
  }
});

test("accepts source-aligned versions and reports stale or missing versions", () => {
  const pattern = /Android Gradle plugin:\s*([\d.]+)/i;
  assert.deepEqual(
    versionMentionErrors(
      "mobile.md",
      "Android Gradle plugin",
      "Android Gradle plugin: 9.5.0",
      pattern,
      "9.5.0",
    ),
    [],
  );
  assert.deepEqual(
    versionMentionErrors(
      "mobile.md",
      "Android Gradle plugin",
      "Android Gradle plugin: 9.3.1",
      pattern,
      "9.5.0",
    ),
    [
      "mobile.md documents Android Gradle plugin 9.3.1; source specifies 9.5.0.",
    ],
  );
  assert.deepEqual(
    versionMentionErrors(
      "mobile.md",
      "Android Gradle plugin",
      "No tool version here.",
      pattern,
      "9.5.0",
    ),
    ["mobile.md does not document Android Gradle plugin."],
  );
});

test("checks inline Android SDK targets as well as the toolchain summary", () => {
  const pattern = /Android \(compileSdk\s+(\d+),\s*minSdk\s+(\d+)\)/gi;
  assert.deepEqual(
    versionMentionErrors(
      "toolchain.md",
      "Android module SDK targets",
      "The module targets Android (compileSdk 37, minSdk 26).",
      pattern,
      "37",
      "26",
    ),
    [],
  );
  assert.deepEqual(
    versionMentionErrors(
      "toolchain.md",
      "Android module SDK targets",
      "Targets Android (compileSdk 37, minSdk 26), while another module uses Android (compileSdk 36, minSdk 26).",
      pattern,
      "37",
      "26",
    ),
    [
      "toolchain.md documents Android module SDK targets 36; source specifies 37.",
    ],
  );
});

test("flags retired terminology except in a history file", () => {
  const root = mkdtempSync(join(tmpdir(), "tandem-doc-terms-"));
  try {
    writeFileSync(
      join(root, "guide.md"),
      "Old pairing and change-feed wording.\n",
    );
    writeFileSync(
      join(root, "HISTORY.md"),
      "Pairing was used in an old release.\n",
    );
    writeFileSync(join(root, "decisions.md"), "Pairing remains a decision.\n");

    assert.deepEqual(
      findStaleTerms(root, ["guide.md", "HISTORY.md", "decisions.md"]),
      [
        "guide.md: 1: stale term pairing",
        "guide.md: 1: stale term change-feed",
        "decisions.md: 1: stale term Pairing",
      ],
    );
  } finally {
    rmSync(root, { recursive: true, force: true });
  }
});

test("requires the pnpm pin to carry a sha512 hash", () => {
  const hash = "0a".repeat(64);
  assert.equal(pinnedPnpmVersion(`pnpm@12.16.1+sha512.${hash}`), "12.16.1");
  assert.equal(pinnedPnpmVersion("pnpm@12.16.1"), undefined);
  assert.equal(pinnedPnpmVersion("pnpm@12.16.1+sha512.abc"), undefined);
  assert.equal(pinnedPnpmVersion(`pnpm@12.16.1+sha256.${hash}`), undefined);
  assert.equal(pinnedPnpmVersion(undefined), undefined);
});
