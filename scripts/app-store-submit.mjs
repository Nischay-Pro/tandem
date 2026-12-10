#!/usr/bin/env node

import {
  appStoreVersion,
  BUNDLE_ID,
  client,
  EDITABLE_STATES,
  expect,
  fillWhatsNew,
  find,
  findApp,
  tokenFromEnv,
  versionState,
} from "./app-store-connect.mjs";
import console from "node:console";
import { readFile } from "node:fs/promises";
import { resolve } from "node:path";
import process from "node:process";
import { fileURLToPath } from "node:url";

async function reviewSubmission(call, appId) {
  const draft = await find(
    call,
    `/reviewSubmissions?filter[app]=${appId}&filter[platform]=IOS&filter[state]=READY_FOR_REVIEW&limit=1`,
  );
  if (draft) {
    return draft;
  }
  const created = await call("POST", "/reviewSubmissions", {
    data: {
      type: "reviewSubmissions",
      attributes: { platform: "IOS" },
      relationships: { app: { data: { type: "apps", id: appId } } },
    },
  });
  return expect(created, [201], "Creating the review submission").data;
}

async function hasItem(call, submissionId, versionId) {
  const items = expect(
    await call(
      "GET",
      `/reviewSubmissions/${submissionId}/items?include=appStoreVersion&limit=50`,
    ),
    [200],
    "Reading the review submission items",
  ).data;
  return items.some(
    (item) => item.relationships?.appStoreVersion?.data?.id === versionId,
  );
}

export async function submitForReview({
  version,
  whatsNew = "",
  fetch,
  getToken,
  log = console.log,
}) {
  const call = client(fetch, getToken);
  const app = await findApp(call);
  if (!app) {
    log(`::notice::App Store Connect has no app ${BUNDLE_ID}.`);
    return;
  }
  const build = await find(
    call,
    `/builds?filter[app]=${app.id}&filter[preReleaseVersion.version]=${encodeURIComponent(version)}&filter[processingState]=VALID&sort=-uploadedDate&limit=1`,
  );
  if (!build) {
    log(
      `::notice::TestFlight has no processed iOS build ${version}; nothing was submitted to the App Store.`,
    );
    return;
  }
  const storeVersion = await appStoreVersion(call, app.id, version);
  const state = versionState(storeVersion);
  if (state && !EDITABLE_STATES.includes(state)) {
    log(`iOS ${version} is already submitted to the App Store (${state}).`);
    return;
  }
  expect(
    await call(
      "PATCH",
      `/appStoreVersions/${storeVersion.id}/relationships/build`,
      { data: { type: "builds", id: build.id } },
    ),
    [204],
    `Attaching build ${build.id} to iOS ${version}`,
  );
  await fillWhatsNew(call, storeVersion.id, whatsNew, log);
  const submission = await reviewSubmission(call, app.id);
  const added = await call("POST", "/reviewSubmissionItems", {
    data: {
      type: "reviewSubmissionItems",
      relationships: {
        reviewSubmission: {
          data: { type: "reviewSubmissions", id: submission.id },
        },
        appStoreVersion: {
          data: { type: "appStoreVersions", id: storeVersion.id },
        },
      },
    },
  });
  if (
    added.status !== 409 ||
    !(await hasItem(call, submission.id, storeVersion.id))
  ) {
    expect(added, [201], `Adding iOS ${version} to the review submission`);
  }
  expect(
    await call("PATCH", `/reviewSubmissions/${submission.id}`, {
      data: {
        type: "reviewSubmissions",
        id: submission.id,
        attributes: { submitted: true },
      },
    }),
    [200],
    "Submitting for App Store review",
  );
  log(`Submitted iOS ${version} for App Store review.`);
}

async function main() {
  const [version] = process.argv.slice(2);
  if (!version) {
    throw new Error("Usage: app-store-submit.mjs <version>");
  }
  const notesFile = process.env.APP_STORE_WHATS_NEW_FILE;
  await submitForReview({
    version,
    whatsNew: notesFile ? await readFile(notesFile, "utf8") : "",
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
