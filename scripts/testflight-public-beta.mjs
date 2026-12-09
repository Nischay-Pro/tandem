#!/usr/bin/env node

import { Buffer } from "node:buffer";
import console from "node:console";
import { createPrivateKey, sign } from "node:crypto";
import { readFile } from "node:fs/promises";
import { dirname, resolve } from "node:path";
import process from "node:process";
import { setTimeout as delay } from "node:timers/promises";
import { fileURLToPath } from "node:url";

const API = "https://api.appstoreconnect.apple.com/v1";
const BUNDLE_ID = "app.tandemforactual.ios";
const TOKEN_LIFETIME_SECONDS = 15 * 60;
const TOKEN_REFRESH_SECONDS = 10 * 60;
const WHATS_NEW_LIMIT = 4000;
export const FEEDBACK_LINE =
  "Send feedback with a screenshot in Tandem (Share Beta Feedback), share a crash report from Settings → About → Crash reports, or open an issue at github.com/Nischay-Pro/tandem/issues.";

function base64url(value) {
  return Buffer.from(value).toString("base64url");
}

function signToken({ keyId, issuerId, privateKey }, nowSeconds) {
  const header = base64url(
    JSON.stringify({ alg: "ES256", kid: keyId, typ: "JWT" }),
  );
  const claims = base64url(
    JSON.stringify({
      iss: issuerId,
      iat: nowSeconds,
      exp: nowSeconds + TOKEN_LIFETIME_SECONDS,
      aud: "appstoreconnect-v1",
    }),
  );
  const signature = sign("sha256", Buffer.from(`${header}.${claims}`), {
    key: createPrivateKey(privateKey),
    dsaEncoding: "ieee-p1363",
  });
  return `${header}.${claims}.${base64url(signature)}`;
}

export function tokenSource(makeToken, now = Date.now) {
  let token;
  let issuedAt = -Infinity;
  return () => {
    const seconds = Math.floor(now() / 1000);
    if (seconds - issuedAt >= TOKEN_REFRESH_SECONDS) {
      token = makeToken(seconds);
      issuedAt = seconds;
    }
    return token;
  };
}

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

function client(fetch, getToken) {
  return async (method, path, body) => {
    const response = await fetch(`${API}${path}`, {
      method,
      headers: {
        authorization: `Bearer ${getToken()}`,
        ...(body ? { "content-type": "application/json" } : {}),
      },
      body: body ? JSON.stringify(body) : undefined,
    });
    const text = await response.text();
    return { status: response.status, json: text ? JSON.parse(text) : null };
  };
}

async function find(call, path) {
  const { status, json } = await call("GET", path);
  if (status !== 200) {
    throw new Error(`GET ${path} failed with ${status}.`);
  }
  return json.data[0];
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
  const app = await find(
    call,
    `/apps?filter[bundleId]=${encodeURIComponent(BUNDLE_ID)}&limit=1`,
  );
  if (!app) {
    log(`::notice::App Store Connect has no app ${BUNDLE_ID}.`);
    return;
  }
  const group = await find(
    call,
    `/betaGroups?filter[app]=${app.id}&filter[name]=${encodeURIComponent(groupName)}&limit=1`,
  );
  if (!group) {
    log(
      `::notice::No TestFlight group named ${groupName}; the iOS build stays internal.`,
    );
    return;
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
  const added = await call(
    "POST",
    `/betaGroups/${group.id}/relationships/builds`,
    { data: [{ type: "builds", id: build.id }] },
  );
  if (added.status !== 204 && added.status !== 409) {
    throw new Error(
      `Adding the build to ${groupName} failed with ${added.status}.`,
    );
  }
  const review = await call("POST", "/betaAppReviewSubmissions", {
    data: {
      type: "betaAppReviewSubmissions",
      relationships: { build: { data: { type: "builds", id: build.id } } },
    },
  });
  if (review.status !== 201 && review.status !== 409) {
    throw new Error(
      `Submitting the build for beta review failed with ${review.status}.`,
    );
  }
  log(`Added iOS build ${version} to the ${groupName} group.`);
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
  const credentials = {
    keyId: process.env.ASC_KEY_ID,
    issuerId: process.env.ASC_ISSUER_ID,
    privateKey: Buffer.from(process.env.ASC_KEY_P8_BASE64, "base64"),
  };
  await publishPublicBeta({
    version,
    groupName,
    changes: notesFile ? await readFile(notesFile, "utf8") : "",
    declaresNoEncryption:
      /<key>ITSAppUsesNonExemptEncryption<\/key>\s*<false\/>/.test(plist),
    fetch: globalThis.fetch,
    getToken: tokenSource((seconds) => signToken(credentials, seconds)),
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
