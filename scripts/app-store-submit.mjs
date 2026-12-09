#!/usr/bin/env node

import {
  BUNDLE_ID,
  client,
  find,
  findApp,
  tokenFromEnv,
} from "./app-store-connect.mjs";
import console from "node:console";
import { resolve } from "node:path";
import process from "node:process";
import { fileURLToPath } from "node:url";

const EDITABLE_STATES = [
  "PREPARE_FOR_SUBMISSION",
  "DEVELOPER_REJECTED",
  "REJECTED",
  "METADATA_REJECTED",
  "INVALID_BINARY",
];

function versionState(appStoreVersion) {
  const { appVersionState, appStoreState } = appStoreVersion.attributes;
  return appVersionState ?? appStoreState;
}

function expect(result, statuses, what) {
  if (!statuses.includes(result.status)) {
    throw new Error(`${what} failed with ${result.status}.`);
  }
  return result.json;
}

async function appStoreVersion(call, appId, version) {
  const versions = `/apps/${appId}/appStoreVersions?filter[platform]=IOS`;
  const existing = await find(
    call,
    `${versions}&filter[versionString]=${encodeURIComponent(version)}&limit=1`,
  );
  if (existing) {
    return existing;
  }
  const editable = await find(
    call,
    `${versions}&filter[appStoreState]=${EDITABLE_STATES.join(",")}&limit=1`,
  );
  if (editable) {
    const renamed = await call("PATCH", `/appStoreVersions/${editable.id}`, {
      data: {
        type: "appStoreVersions",
        id: editable.id,
        attributes: { versionString: version },
      },
    });
    return expect(renamed, [200], `Renaming App Store version ${editable.id}`)
      .data;
  }
  const created = await call("POST", "/appStoreVersions", {
    data: {
      type: "appStoreVersions",
      attributes: { platform: "IOS", versionString: version },
      relationships: { app: { data: { type: "apps", id: appId } } },
    },
  });
  return expect(created, [201], `Creating App Store version ${version}`).data;
}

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

export async function submitForReview({
  version,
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
  const submission = await reviewSubmission(call, app.id);
  expect(
    await call("POST", "/reviewSubmissionItems", {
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
    }),
    [201, 409],
    `Adding iOS ${version} to the review submission`,
  );
  expect(
    await call("PATCH", `/reviewSubmissions/${submission.id}`, {
      data: {
        type: "reviewSubmissions",
        id: submission.id,
        attributes: { submitted: true },
      },
    }),
    [200, 409],
    "Submitting for App Store review",
  );
  log(`Submitted iOS ${version} for App Store review.`);
}

async function main() {
  const [version] = process.argv.slice(2);
  if (!version) {
    throw new Error("Usage: app-store-submit.mjs <version>");
  }
  await submitForReview({
    version,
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
