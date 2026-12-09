#!/usr/bin/env node

import { readScreenshots } from "../app-store-listing.mjs";
import console from "node:console";
import { copyFile, mkdir, readdir } from "node:fs/promises";
import { join } from "node:path";
import process from "node:process";

const SETS = {
  iphone: {
    capture: "iphone-pro-max-light",
    screens: ["budget", "activity", "accounts", "reports", "category"],
  },
  ipad: {
    capture: "ipad-light",
    screens: ["budget", "activity", "accounts", "reports", "category"],
  },
  watch: {
    capture: "apple-watch-ultra",
    screens: ["glance", "bills", "add"],
  },
};

async function pngs(directory, found = new Map()) {
  for (const entry of await readdir(directory, { withFileTypes: true })) {
    const path = join(directory, entry.name);
    if (entry.isDirectory()) {
      await pngs(path, found);
    } else if (entry.name.endsWith(".png") && !found.has(entry.name)) {
      found.set(entry.name, path);
    }
  }
  return found;
}

const [captures, output] = process.argv.slice(2);
if (!captures || !output) {
  throw new Error("Usage: app-store-sets.mjs <captures> <output>");
}
const found = await pngs(captures);
const locale = join(output, "en-US");
await mkdir(locale, { recursive: true });
for (const [set, { capture, screens }] of Object.entries(SETS)) {
  for (const [index, screen] of screens.entries()) {
    const name = `${capture}-${screen}.png`;
    const source = found.get(name);
    if (!source) {
      console.log(
        `::warning::No ${name} capture; the ${set} set is missing it.`,
      );
      continue;
    }
    const target = `${set}-${String(index + 1).padStart(2, "0")}-${screen}.png`;
    await copyFile(source, join(locale, target));
  }
}
const sets = await readScreenshots(output);
for (const [type, files] of Object.entries(sets["en-US"] ?? {})) {
  console.log(`- ${type}: ${files.map((file) => file.fileName).join(", ")}`);
}
