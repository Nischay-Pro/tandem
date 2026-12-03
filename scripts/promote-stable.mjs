#!/usr/bin/env node

import { readFile } from "node:fs/promises";
import { resolve } from "node:path";
import process from "node:process";
import { fileURLToPath } from "node:url";

const VERSION = /^(\d{4})\.(\d+)\.(\d+)$/;
const DAY_MS = 24 * 60 * 60 * 1000;

export function compareVersions(left, right) {
  const a = VERSION.exec(left).slice(1).map(Number);
  const b = VERSION.exec(right).slice(1).map(Number);
  for (let index = 0; index < 3; index += 1) {
    if (a[index] !== b[index]) {
      return a[index] - b[index];
    }
  }
  return 0;
}

export function isHeld(release) {
  return /\[hold\]/i.test(release.title ?? "");
}

export function choosePromotion({
  releases,
  now,
  version = "",
  force = false,
  minAgeDays = 7,
}) {
  const versioned = releases
    .filter((release) => !release.draft && VERSION.test(release.tag))
    .sort((left, right) => compareVersions(right.tag, left.tag));
  const notes = [];

  if (version) {
    const release = versioned.find(({ tag }) => tag === version);
    if (!release) {
      throw new Error(`${version} is not a published release.`);
    }
    if (isHeld(release) && !force) {
      throw new Error(`${version} is on hold; set force to promote it anyway.`);
    }
    return { version, notes: [`${version} was requested by hand.`] };
  }

  const stable = versioned.find(({ prerelease }) => !prerelease)?.tag ?? "";
  const nowMs = Date.parse(now);
  let newerHotfix = "";

  for (const release of versioned) {
    const { tag } = release;
    if (stable && compareVersions(tag, stable) <= 0) {
      break;
    }
    if (!release.prerelease) {
      continue;
    }
    const ageMs = nowMs - Date.parse(release.publishedAt);
    let reason = "";
    if (isHeld(release)) {
      reason = "it is on hold";
    } else if (newerHotfix) {
      reason = `the newer hotfix ${newerHotfix} replaces it`;
    } else if (ageMs < minAgeDays * DAY_MS) {
      reason = `it is under ${minAgeDays} days old`;
    }
    if (release.event !== "schedule" && !newerHotfix) {
      newerHotfix = tag;
    }
    if (!reason) {
      return {
        version: tag,
        notes: [...notes, `${tag} is the newest eligible beta.`],
      };
    }
    notes.push(`Skipped ${tag}: ${reason}.`);
  }

  notes.push(
    stable
      ? `Nothing newer than ${stable} is eligible.`
      : "No beta is eligible yet.",
  );
  return { version: "", notes };
}

async function main() {
  const inputPath = process.argv[2];
  if (!inputPath) {
    throw new Error("Usage: promote-stable.mjs <input.json>");
  }
  const input = JSON.parse(await readFile(resolve(inputPath), "utf8"));
  const { version, notes } = choosePromotion(input);
  for (const note of notes) {
    process.stderr.write(`${note}\n`);
  }
  if (version) {
    process.stdout.write(`${version}\n`);
  }
}

if (
  process.argv[1] &&
  resolve(process.argv[1]) === resolve(fileURLToPath(import.meta.url))
) {
  main().catch((error) => {
    process.stderr.write(`${error.message}\n`);
    process.exitCode = 1;
  });
}
