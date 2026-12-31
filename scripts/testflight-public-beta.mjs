#!/usr/bin/env node

import {
  BUNDLE_ID,
  client,
  find,
  findApp,
  tokenFromEnv,
} from "./app-store-connect.mjs";
import console from "node:console";
import { appendFile, readFile } from "node:fs/promises";
import { dirname, resolve } from "node:path";
import process from "node:process";
import { setTimeout as delay } from "node:timers/promises";
import { fileURLToPath } from "node:url";

const WHATS_NEW_LIMIT = 4000;
export const FEEDBACK_LINE =
  "Send feedback with a screenshot in Tandem (Share Beta Feedback), share a crash report from Settings → About → Crash reports, or open an issue at github.com/Nischay-Pro/tandem/issues.";

export function whatsNew(changes) {
  const body = changes.trim() || "Bug fixes and improvements.";
  const room = WHATS_NEW_LIMIT - FEEDBACK_LINE.length - 2;
  let kept = "";
  for (const line of body.split("\n")) {
    const next = kept ? `${kept}\n${line}` : line;
    if (next.length > room) {
      break;
    }
    kept = next;
  }
  return `${kept}\n\n${FEEDBACK_LINE}`;
}

async function waitForBuild(call, appId, version, options) {
  const { pollIntervalMs, timeoutMs, now, sleep, log } = options;
  const path = `/builds?filter[app]=${appId}&filter[preReleaseVersion.version]=${encodeURIComponent(version)}&sort=-uploadedDate&limit=1`;
  const deadline = now() + timeoutMs;
  for (;;) {
    const build = await find(call, path);
    const state = build?.attributes?.processingState;
    if (state === "VALID") {
      return build;
    }
    if (state === "FAILED" || state === "INVALID") {
      throw new Error(
        `App Store Connect marked iOS build ${version} ${state}.`,
      );
    }
    if (now() + pollIntervalMs > deadline) {
      throw new Error(
        `iOS build ${version} was not processed within ${Math.round(timeoutMs / 60000)} minutes (state: ${state ?? "not uploaded"}).`,
      );
    }
    log(`iOS build ${version} is ${state ?? "not listed yet"}; waiting.`);
    await sleep(pollIntervalMs);
  }
}

async function declareExportCompliance(call, build, declaresNoEncryption) {
  if (build.attributes.usesNonExemptEncryption != null) {
    return;
  }
  if (!declaresNoEncryption) {
    throw new Error(
      "Info.plist doesn't declare ITSAppUsesNonExemptEncryption as false; answer export compliance in App Store Connect.",
    );
  }
  const { status } = await call("PATCH", `/builds/${build.id}`, {
    data: {
      type: "builds",
      id: build.id,
      attributes: { usesNonExemptEncryption: false },
    },
  });
  if (status !== 200) {
    throw new Error(`Setting export compliance failed with ${status}.`);
  }
}

async function setWhatsNew(call, buildId, text) {
  const { status, json } = await call(
    "GET",
    `/builds/${buildId}/betaBuildLocalizations?limit=50`,
  );
  if (status !== 200) {
    throw new Error(`Reading the What to Test text failed with ${status}.`);
  }
  const existing = json.data.find(
    (localization) => localization.attributes.locale === "en-US",
  );
  const saved = existing
    ? await call("PATCH", `/betaBuildLocalizations/${existing.id}`, {
        data: {
          type: "betaBuildLocalizations",
          id: existing.id,
          attributes: { whatsNew: text },
        },
      })
    : await call("POST", "/betaBuildLocalizations", {
        data: {
          type: "betaBuildLocalizations",
          attributes: { locale: "en-US", whatsNew: text },
          relationships: { build: { data: { type: "builds", id: buildId } } },
        },
      });
  if (saved.status !== (existing ? 200 : 201)) {
    throw new Error(
      `Saving the What to Test text failed with ${saved.status}.`,
    );
  }
}

const IN_REVIEW_OR_APPROVED = ["WAITING_FOR_REVIEW", "IN_REVIEW", "APPROVED"];

function conflict(result) {
  const errors = (result.json?.errors ?? [])
    .map((error) =>
      [error.code, error.detail ?? error.title].filter(Boolean).join(": "),
    )
    .filter(Boolean);
  return errors.length ? errors.join("; ") : "no error details";
}

async function addToGroup(call, group, groupName, build, version, log) {
  const added = await call(
    "POST",
    `/betaGroups/${group.id}/relationships/builds`,
    { data: [{ type: "builds", id: build.id }] },
  );
  if (added.status === 204) {
    return;
  }
  if (added.status === 409) {
    const member = await find(
      call,
      `/betaGroups?filter[id]=${group.id}&filter[builds]=${build.id}&limit=1`,
    );
    if (member) {
      log(`iOS build ${version} was already in the ${groupName} group.`);
      return;
    }
  }
  throw new Error(
    `Adding iOS build ${version} (${build.id}) to the ${groupName} group failed with ${added.status}: ${conflict(added)}.`,
  );
}

async function submitForReview(call, build, version, log) {
  const review = await call("POST", "/betaAppReviewSubmissions", {
    data: {
      type: "betaAppReviewSubmissions",
      relationships: { build: { data: { type: "builds", id: build.id } } },
    },
  });
  if (review.status === 201) {
    log(`Submitted iOS build ${version} for beta review.`);
    return;
  }
  if (review.status === 409) {
    const existing = await call(
      "GET",
      `/builds/${build.id}/betaAppReviewSubmission`,
    );
    const state =
      existing.status === 200
        ? existing.json?.data?.attributes?.betaReviewState
        : undefined;
    if (IN_REVIEW_OR_APPROVED.includes(state)) {
      log(
        `iOS build ${version} was already submitted for beta review (${state}).`,
      );
      return;
    }
    throw new Error(
      `Apple refused the beta review of iOS build ${version} (${build.id}), whose review state is ${state ?? "unknown"}: ${conflict(review)}.`,
    );
  }
  throw new Error(
    `Submitting iOS build ${version} (${build.id}) for beta review failed with ${review.status}: ${conflict(review)}.`,
  );
}

export async function publishPublicBeta({
  version,
  groupName = "Public beta",
  changes = "",
  declaresNoEncryption,
  fetch,
  getToken,
  pollIntervalMs = 30_000,
  timeoutMs = 55 * 60_000,
  now = Date.now,
  sleep = delay,
  log = console.log,
}) {
  const call = client(fetch, getToken);
  const app = await findApp(call);
  if (!app) {
    log(`::notice::App Store Connect has no app ${BUNDLE_ID}.`);
    return false;
  }
  const group = await find(
    call,
    `/betaGroups?filter[app]=${app.id}&filter[name]=${encodeURIComponent(groupName)}&limit=1`,
  );
  if (!group) {
    log(
      `::notice::No TestFlight group named ${groupName}; the iOS build stays internal.`,
    );
    return false;
  }
  const build = await waitForBuild(call, app.id, version, {
    pollIntervalMs,
    timeoutMs,
    now,
    sleep,
    log,
  });
  await declareExportCompliance(call, build, declaresNoEncryption);
  await setWhatsNew(call, build.id, whatsNew(changes));
  await addToGroup(call, group, groupName, build, version, log);
  await submitForReview(call, build, version, log);
  log(`Added iOS build ${version} to the ${groupName} group.`);
  return true;
}

async function main() {
  const [version, groupName = "Public beta"] = process.argv.slice(2);
  if (!version) {
    throw new Error("Usage: testflight-public-beta.mjs <version> [group]");
  }
  const root = resolve(dirname(fileURLToPath(import.meta.url)), "..");
  const plist = await readFile(
    resolve(root, "mobile/iosApp/Info.plist"),
    "utf8",
  );
  const notesFile = process.env.TESTFLIGHT_NOTES_FILE;
  const published = await publishPublicBeta({
    version,
    groupName,
    changes: notesFile ? await readFile(notesFile, "utf8") : "",
    declaresNoEncryption:
      /<key>ITSAppUsesNonExemptEncryption<\/key>\s*<false\/>/.test(plist),
    fetch: globalThis.fetch,
    getToken: tokenFromEnv(),
  });
  if (process.env.GITHUB_OUTPUT) {
    await appendFile(process.env.GITHUB_OUTPUT, `published=${published}\n`);
  }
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
