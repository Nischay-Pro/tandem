#!/usr/bin/env node

import { accessToken, client } from "./play-promote.mjs";
import console from "node:console";
import { createHash } from "node:crypto";
import { readdir, readFile } from "node:fs/promises";
import { join, resolve } from "node:path";
import process from "node:process";
import { fileURLToPath } from "node:url";

const TEXT = {
  title: "title.txt",
  shortDescription: "short_description.txt",
  fullDescription: "full_description.txt",
  video: "video.txt",
};
const SINGLE_IMAGES = ["icon", "featureGraphic", "promoGraphic", "tvBanner"];
const SCREENSHOTS = [
  "phoneScreenshots",
  "sevenInchScreenshots",
  "tenInchScreenshots",
  "tvScreenshots",
  "wearScreenshots",
];

async function readOptional(path) {
  try {
    return await readFile(path);
  } catch (error) {
    if (error.code === "ENOENT") {
      return undefined;
    }
    throw error;
  }
}

async function listOptional(path) {
  try {
    return await readdir(path);
  } catch (error) {
    if (error.code === "ENOENT") {
      return [];
    }
    throw error;
  }
}

export async function readListing(dir) {
  const text = {};
  for (const [field, file] of Object.entries(TEXT)) {
    const content = await readOptional(join(dir, file));
    if (content !== undefined) {
      text[field] = content.toString("utf8").trim();
    }
  }
  const images = {};
  for (const type of SINGLE_IMAGES) {
    const content = await readOptional(join(dir, "images", `${type}.png`));
    if (content) {
      images[type] = [content];
    }
  }
  for (const type of SCREENSHOTS) {
    const files = (await listOptional(join(dir, "images", type)))
      .filter((file) => file.endsWith(".png"))
      .sort((a, b) => a.localeCompare(b, "en", { numeric: true }));
    if (files.length > 0) {
      images[type] = await Promise.all(
        files.map((file) => readFile(join(dir, "images", type, file))),
      );
    }
  }
  return { text, images };
}

function sha256(content) {
  return createHash("sha256").update(content).digest("hex");
}

export async function uploadListings({
  listings,
  account,
  fetch,
  now = Date.now,
  log = console.log,
}) {
  const token = await accessToken(fetch, account, Math.floor(now() / 1000));
  const call = client(fetch, token);
  const edit = await call("POST", "/edits", {});
  const base = `/edits/${edit.id}/listings`;
  let changed = 0;
  for (const [language, { text, images }] of Object.entries(listings)) {
    const lang = encodeURIComponent(language);
    const current = await call("GET", `${base}/${lang}`, undefined, [200, 404]);
    if (
      Object.entries(text).some(([field, value]) => current?.[field] !== value)
    ) {
      await call("PUT", `${base}/${lang}`, { language, ...text });
      log(`Updated the ${language} listing text.`);
      changed += 1;
    }
    for (const [type, files] of Object.entries(images)) {
      const path = `${base}/${lang}/${type}`;
      const remote = (await call("GET", path)).images ?? [];
      const local = files.map(sha256);
      if (
        remote.length === local.length &&
        remote.every((image, index) => image.sha256 === local[index])
      ) {
        continue;
      }
      await call("DELETE", path, undefined, [200, 204]);
      for (const file of files) {
        await call("POST", `${path}?uploadType=media`, file);
      }
      log(`Uploaded ${files.length} ${type} for ${language}.`);
      changed += 1;
    }
  }
  if (changed === 0) {
    await call("DELETE", `/edits/${edit.id}`, undefined, [200, 204]);
    log("The Google Play listing is already up to date.");
    return;
  }
  await call("POST", `/edits/${edit.id}:commit`, {});
}

async function main() {
  const [root] = process.argv.slice(2);
  if (!root) {
    throw new Error("Usage: play-listing.mjs <metadata directory>");
  }
  const listings = {};
  for (const entry of await readdir(root, { withFileTypes: true })) {
    if (entry.isDirectory()) {
      listings[entry.name] = await readListing(join(root, entry.name));
    }
  }
  await uploadListings({
    listings,
    account: JSON.parse(process.env.PLAY_SERVICE_ACCOUNT_JSON),
    fetch: globalThis.fetch,
  });
}

if (
  process.argv[1] &&
  resolve(process.argv[1]) === resolve(fileURLToPath(import.meta.url))
) {
  main().catch((error) => {
    console.error(error.message);
    process.exitCode = 1;
  });
}
