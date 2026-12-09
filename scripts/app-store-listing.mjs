#!/usr/bin/env node

import {
  appStoreVersion,
  BUNDLE_ID,
  client,
  EDITABLE_STATES,
  expect,
  findApp,
  fitLines,
  rejectsWhatsNew,
  tokenFromEnv,
  versionState,
} from "./app-store-connect.mjs";
import console from "node:console";
import { createHash } from "node:crypto";
import { readdir, readFile } from "node:fs/promises";
import { dirname, join, resolve } from "node:path";
import process from "node:process";
import { fileURLToPath } from "node:url";
import { parseArgs } from "node:util";

const REVIEW_DIRECTORY = "review_information";
const EDITABLE_INFO_STATES = [...EDITABLE_STATES, "READY_FOR_REVIEW"];
const MAX_SCREENSHOTS = 10;
const VERSION_TEXT = {
  description: "description.txt",
  keywords: "keywords.txt",
  promotionalText: "promotional_text.txt",
  supportUrl: "support_url.txt",
  marketingUrl: "marketing_url.txt",
};
const INFO_TEXT = {
  name: "name.txt",
  subtitle: "subtitle.txt",
  privacyPolicyUrl: "privacy_url.txt",
};
const DISPLAY_TYPES = {
  "1320x2868": "APP_IPHONE_67",
  "1290x2796": "APP_IPHONE_67",
  "2064x2752": "APP_IPAD_PRO_3GEN_129",
  "2048x2732": "APP_IPAD_PRO_3GEN_129",
  "422x514": "APP_WATCH_ULTRA",
  "410x502": "APP_WATCH_ULTRA",
  "416x496": "APP_WATCH_SERIES_10",
};
const REVIEW_ENV = {
  contactFirstName: "APP_REVIEW_FIRST_NAME",
  contactLastName: "APP_REVIEW_LAST_NAME",
  contactPhone: "APP_REVIEW_PHONE",
  contactEmail: "APP_REVIEW_EMAIL",
  demoAccountName: "APP_REVIEW_USERNAME",
  demoAccountPassword: "APP_REVIEW_PASSWORD",
};

async function text(path) {
  return (await readFile(path, "utf8")).replace(/\n+$/, "");
}

async function texts(directory, files) {
  const values = {};
  for (const [attribute, file] of Object.entries(files)) {
    values[attribute] = await text(join(directory, file));
  }
  return values;
}

export async function readListing(directory, year) {
  const entries = await readdir(directory, { withFileTypes: true });
  const locales = {};
  for (const entry of entries) {
    if (entry.isDirectory() && entry.name !== REVIEW_DIRECTORY) {
      const folder = join(directory, entry.name);
      locales[entry.name] = {
        version: await texts(folder, VERSION_TEXT),
        info: await texts(folder, INFO_TEXT),
      };
    }
  }
  return {
    locales,
    primaryCategory: await text(join(directory, "primary_category.txt")),
    secondaryCategory: await text(join(directory, "secondary_category.txt")),
    copyright: `${year} ${await text(join(directory, "copyright.txt"))}`,
    reviewNotes: await text(join(directory, REVIEW_DIRECTORY, "notes.txt")),
  };
}

export function reviewDetailsFromEnv(env, notes) {
  const details = { notes };
  for (const [attribute, name] of Object.entries(REVIEW_ENV)) {
    if (env[name]) {
      details[attribute] = env[name];
    }
  }
  details.demoAccountRequired = Boolean(details.demoAccountPassword);
  return details;
}

export function pngSize(bytes) {
  const signature = "89504e470d0a1a0a";
  if (bytes.subarray(0, 8).toString("hex") !== signature) {
    return null;
  }
  return `${bytes.readUInt32BE(16)}x${bytes.readUInt32BE(20)}`;
}

export async function readScreenshots(directory) {
  const sets = {};
  for (const locale of await readdir(directory, { withFileTypes: true })) {
    if (!locale.isDirectory()) {
      continue;
    }
    const folder = join(directory, locale.name);
    for (const name of (await readdir(folder)).sort()) {
      if (!name.endsWith(".png")) {
        continue;
      }
      const bytes = await readFile(join(folder, name));
      const size = pngSize(bytes);
      const displayType = DISPLAY_TYPES[size];
      if (!displayType) {
        throw new Error(
          `${locale.name}/${name} is ${size ?? "not a PNG"}, which isn't an App Store screenshot size.`,
        );
      }
      const forLocale = (sets[locale.name] ??= {});
      (forLocale[displayType] ??= []).push({
        fileName: name,
        bytes,
        checksum: createHash("md5").update(bytes).digest("hex"),
      });
    }
  }
  for (const [locale, forLocale] of Object.entries(sets)) {
    for (const [displayType, files] of Object.entries(forLocale)) {
      if (files.length > MAX_SCREENSHOTS) {
        throw new Error(
          `${locale} has ${files.length} ${displayType} screenshots; the App Store allows ${MAX_SCREENSHOTS}.`,
        );
      }
    }
  }
  return sets;
}

function changed(current, wanted) {
  return Object.fromEntries(
    Object.entries(wanted).filter(
      ([key, value]) => (current?.[key] ?? "") !== value,
    ),
  );
}

async function list(call, path, what) {
  return expect(await call("GET", path), [200], `Reading ${what}`).data;
}

async function editableAppInfo(call, appId) {
  const infos = await list(call, `/apps/${appId}/appInfos`, "the app info");
  const editable = infos.find((info) =>
    EDITABLE_INFO_STATES.includes(
      info.attributes.state ?? info.attributes.appStoreState,
    ),
  );
  if (!editable) {
    throw new Error(
      "App Store Connect has no editable app info; the app's name and categories can't change right now.",
    );
  }
  return editable;
}

async function saveLocalization(call, options) {
  const { type, parent, existing, locale, attributes, log } = options;
  if (existing) {
    const update = changed(existing.attributes, attributes);
    if (!Object.keys(update).length) {
      log(`${type} ${locale} is up to date.`);
      return { result: null, id: existing.id };
    }
    const result = await call("PATCH", `/${type}/${existing.id}`, {
      data: { type, id: existing.id, attributes: update },
    });
    return { result, id: existing.id };
  }
  const result = await call("POST", `/${type}`, {
    data: {
      type,
      attributes: { locale, ...attributes },
      relationships: { [parent.relationship]: { data: parent.data } },
    },
  });
  return { result, id: result.json?.data?.id };
}

async function saveVersionText(call, storeVersion, listing, whatsNew, log) {
  const existing = await list(
    call,
    `/appStoreVersions/${storeVersion.id}/appStoreVersionLocalizations?limit=50`,
    "the App Store version text",
  );
  const ids = {};
  for (const [locale, { version }] of Object.entries(listing.locales)) {
    const options = {
      type: "appStoreVersionLocalizations",
      parent: {
        relationship: "appStoreVersion",
        data: { type: "appStoreVersions", id: storeVersion.id },
      },
      existing: existing.find((item) => item.attributes.locale === locale),
      locale,
      log,
    };
    const attributes = whatsNew
      ? { ...version, whatsNew: fitLines(whatsNew) }
      : version;
    let saved = await saveLocalization(call, { ...options, attributes });
    if (saved.result && rejectsWhatsNew(saved.result)) {
      log(`The first App Store version has no What's New; ${locale} skips it.`);
      saved = await saveLocalization(call, { ...options, attributes: version });
    }
    if (saved.result) {
      expect(saved.result, [200, 201], `Saving the ${locale} version text`);
      log(`Saved the ${locale} description, keywords and links.`);
    }
    ids[locale] = saved.id;
  }
  return ids;
}

async function saveAppInfo(call, appInfo, listing, log) {
  const existing = await list(
    call,
    `/appInfos/${appInfo.id}/appInfoLocalizations?limit=50`,
    "the app name",
  );
  for (const [locale, { info }] of Object.entries(listing.locales)) {
    const { result } = await saveLocalization(call, {
      type: "appInfoLocalizations",
      parent: {
        relationship: "appInfo",
        data: { type: "appInfos", id: appInfo.id },
      },
      existing: existing.find((item) => item.attributes.locale === locale),
      locale,
      attributes: info,
      log,
    });
    if (result) {
      expect(result, [200, 201], `Saving the ${locale} name and subtitle`);
      log(`Saved the ${locale} name, subtitle and privacy policy URL.`);
    }
  }
  expect(
    await call("PATCH", `/appInfos/${appInfo.id}`, {
      data: {
        type: "appInfos",
        id: appInfo.id,
        relationships: {
          primaryCategory: {
            data: { type: "appCategories", id: listing.primaryCategory },
          },
          secondaryCategory: {
            data: { type: "appCategories", id: listing.secondaryCategory },
          },
        },
      },
    }),
    [200],
    "Setting the categories",
  );
  log(
    `Categories: ${listing.primaryCategory}, then ${listing.secondaryCategory}.`,
  );
}

async function saveVersionSettings(call, storeVersion, copyright, log) {
  const update = changed(storeVersion.attributes, {
    copyright,
    releaseType: "MANUAL",
  });
  if (!Object.keys(update).length) {
    return;
  }
  expect(
    await call("PATCH", `/appStoreVersions/${storeVersion.id}`, {
      data: {
        type: "appStoreVersions",
        id: storeVersion.id,
        attributes: update,
      },
    }),
    [200],
    "Setting the copyright and manual release",
  );
  log(`Set ${Object.keys(update).join(" and ")} on the App Store version.`);
}

async function saveReviewDetails(call, storeVersion, details, log) {
  const current = await call(
    "GET",
    `/appStoreVersions/${storeVersion.id}/appStoreReviewDetail`,
  );
  const existing = current.status === 200 ? current.json?.data : null;
  if (!existing && current.status !== 404 && current.status !== 200) {
    throw new Error(
      `Reading the review details failed with ${current.status}.`,
    );
  }
  if (existing) {
    const update = changed(existing.attributes, details);
    if (!Object.keys(update).length) {
      log("The review details are up to date.");
      return;
    }
    expect(
      await call("PATCH", `/appStoreReviewDetails/${existing.id}`, {
        data: {
          type: "appStoreReviewDetails",
          id: existing.id,
          attributes: update,
        },
      }),
      [200],
      "Saving the review details",
    );
  } else {
    expect(
      await call("POST", "/appStoreReviewDetails", {
        data: {
          type: "appStoreReviewDetails",
          attributes: details,
          relationships: {
            appStoreVersion: {
              data: { type: "appStoreVersions", id: storeVersion.id },
            },
          },
        },
      }),
      [201],
      "Saving the review details",
    );
  }
  log("Saved the review contact, demo account and notes.");
}

async function uploadScreenshot(call, fetch, setId, file) {
  const reserved = expect(
    await call("POST", "/appScreenshots", {
      data: {
        type: "appScreenshots",
        attributes: { fileName: file.fileName, fileSize: file.bytes.length },
        relationships: {
          appScreenshotSet: { data: { type: "appScreenshotSets", id: setId } },
        },
      },
    }),
    [201],
    `Reserving ${file.fileName}`,
  ).data;
  for (const operation of reserved.attributes.uploadOperations) {
    const response = await fetch(operation.url, {
      method: operation.method,
      headers: Object.fromEntries(
        (operation.requestHeaders ?? []).map(({ name, value }) => [
          name,
          value,
        ]),
      ),
      body: file.bytes.subarray(
        operation.offset,
        operation.offset + operation.length,
      ),
    });
    if (!response.ok) {
      throw new Error(
        `Uploading ${file.fileName} failed with ${response.status}.`,
      );
    }
  }
  expect(
    await call("PATCH", `/appScreenshots/${reserved.id}`, {
      data: {
        type: "appScreenshots",
        id: reserved.id,
        attributes: { uploaded: true, sourceFileChecksum: file.checksum },
      },
    }),
    [200],
    `Committing ${file.fileName}`,
  );
}

async function saveScreenshots(call, fetch, localizationId, locale, sets, log) {
  const existingSets = await list(
    call,
    `/appStoreVersionLocalizations/${localizationId}/appScreenshotSets?limit=50`,
    `the ${locale} screenshot sets`,
  );
  for (const [displayType, files] of Object.entries(sets)) {
    let set = existingSets.find(
      (item) => item.attributes.screenshotDisplayType === displayType,
    );
    if (set) {
      const current = await list(
        call,
        `/appScreenshotSets/${set.id}/appScreenshots?limit=50`,
        `the ${locale} ${displayType} screenshots`,
      );
      const same =
        current.length === files.length &&
        current.every(
          (shot, index) =>
            shot.attributes.fileName === files[index].fileName &&
            shot.attributes.sourceFileChecksum === files[index].checksum &&
            shot.attributes.assetDeliveryState?.state === "COMPLETE",
        );
      if (same) {
        log(`${locale} ${displayType} screenshots are up to date.`);
        continue;
      }
      for (const shot of current) {
        expect(
          await call("DELETE", `/appScreenshots/${shot.id}`),
          [204],
          `Deleting screenshot ${shot.id}`,
        );
      }
    } else {
      set = expect(
        await call("POST", "/appScreenshotSets", {
          data: {
            type: "appScreenshotSets",
            attributes: { screenshotDisplayType: displayType },
            relationships: {
              appStoreVersionLocalization: {
                data: {
                  type: "appStoreVersionLocalizations",
                  id: localizationId,
                },
              },
            },
          },
        }),
        [201],
        `Creating the ${locale} ${displayType} screenshot set`,
      ).data;
    }
    for (const file of files) {
      await uploadScreenshot(call, fetch, set.id, file);
    }
    log(`Uploaded ${files.length} ${locale} ${displayType} screenshots.`);
  }
}

export async function updateListing({
  version,
  listing,
  review,
  whatsNew = "",
  screenshots = null,
  fetch,
  getToken,
  log = console.log,
}) {
  const call = client(fetch, getToken);
  const app = await findApp(call);
  if (!app) {
    throw new Error(`App Store Connect has no app ${BUNDLE_ID}.`);
  }
  const storeVersion = await appStoreVersion(call, app.id, version);
  const state = versionState(storeVersion);
  if (state && !EDITABLE_STATES.includes(state)) {
    throw new Error(
      `iOS ${version} is ${state}; only a version that isn't submitted can change its listing.`,
    );
  }
  log(`Updating the listing of iOS ${version}.`);
  await saveVersionSettings(call, storeVersion, listing.copyright, log);
  const localizationIds = await saveVersionText(
    call,
    storeVersion,
    listing,
    whatsNew,
    log,
  );
  await saveAppInfo(call, await editableAppInfo(call, app.id), listing, log);
  await saveReviewDetails(call, storeVersion, review, log);
  for (const [locale, sets] of Object.entries(screenshots ?? {})) {
    if (!localizationIds[locale]) {
      throw new Error(
        `There are screenshots for ${locale} but no listing text.`,
      );
    }
    await saveScreenshots(
      call,
      fetch,
      localizationIds[locale],
      locale,
      sets,
      log,
    );
  }
  log(`The App Store listing of iOS ${version} is up to date.`);
}

async function main() {
  const { values, positionals } = parseArgs({
    allowPositionals: true,
    options: {
      screenshots: { type: "string" },
      "whats-new": { type: "string" },
    },
  });
  const [version] = positionals;
  if (!version) {
    throw new Error(
      "Usage: app-store-listing.mjs <version> [--whats-new <file>] [--screenshots <directory>]",
    );
  }
  const root = resolve(dirname(fileURLToPath(import.meta.url)), "..");
  const listing = await readListing(
    join(root, "fastlane", "metadata", "ios"),
    new Date().getUTCFullYear(),
  );
  await updateListing({
    version,
    listing,
    review: reviewDetailsFromEnv(process.env, listing.reviewNotes),
    whatsNew: values["whats-new"]
      ? await readFile(values["whats-new"], "utf8")
      : "",
    screenshots: values.screenshots
      ? await readScreenshots(values.screenshots)
      : null,
    fetch: globalThis.fetch,
    getToken: tokenFromEnv(),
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
