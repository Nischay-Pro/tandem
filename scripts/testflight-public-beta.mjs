#!/usr/bin/env node

import { Buffer } from "node:buffer";
import console from "node:console";
import { createPrivateKey, sign } from "node:crypto";
import process from "node:process";

const { fetch } = globalThis;
const API = "https://api.appstoreconnect.apple.com/v1";
const BUNDLE_ID = "app.tandemforactual.ios";

function base64url(value) {
  return Buffer.from(value).toString("base64url");
}

function token({ keyId, issuerId, privateKey }) {
  const now = Math.floor(Date.now() / 1000);
  const header = base64url(
    JSON.stringify({ alg: "ES256", kid: keyId, typ: "JWT" }),
  );
  const claims = base64url(
    JSON.stringify({
      iss: issuerId,
      iat: now,
      exp: now + 15 * 60,
      aud: "appstoreconnect-v1",
    }),
  );
  const signature = sign("sha256", Buffer.from(`${header}.${claims}`), {
    key: createPrivateKey(privateKey),
    dsaEncoding: "ieee-p1363",
  });
  return `${header}.${claims}.${base64url(signature)}`;
}

async function request(jwt, path, body) {
  const response = await fetch(`${API}${path}`, {
    method: body ? "POST" : "GET",
    headers: {
      authorization: `Bearer ${jwt}`,
      ...(body ? { "content-type": "application/json" } : {}),
    },
    body: body ? JSON.stringify(body) : undefined,
  });
  const text = await response.text();
  return {
    status: response.status,
    json: text ? JSON.parse(text) : null,
  };
}

async function find(jwt, path) {
  const { status, json } = await request(jwt, path);
  if (status !== 200) {
    throw new Error(`GET ${path} failed with ${status}.`);
  }
  return json.data[0];
}

async function main() {
  const [version, groupName = "Public beta"] = process.argv.slice(2);
  if (!version) {
    throw new Error("Usage: testflight-public-beta.mjs <version> [group]");
  }
  const jwt = token({
    keyId: process.env.ASC_KEY_ID,
    issuerId: process.env.ASC_ISSUER_ID,
    privateKey: Buffer.from(process.env.ASC_KEY_P8_BASE64, "base64"),
  });
  const app = await find(
    jwt,
    `/apps?filter[bundleId]=${encodeURIComponent(BUNDLE_ID)}&limit=1`,
  );
  if (!app) {
    console.log(`::notice::App Store Connect has no app ${BUNDLE_ID}.`);
    return;
  }
  const group = await find(
    jwt,
    `/betaGroups?filter[app]=${app.id}&filter[name]=${encodeURIComponent(groupName)}&limit=1`,
  );
  if (!group) {
    console.log(
      `::notice::No TestFlight group named ${groupName}; the iOS build stays internal.`,
    );
    return;
  }
  const build = await find(
    jwt,
    `/builds?filter[app]=${app.id}&filter[preReleaseVersion.version]=${encodeURIComponent(version)}&sort=-uploadedDate&limit=1`,
  );
  if (!build) {
    console.log(`::notice::TestFlight has no iOS build of ${version}.`);
    return;
  }
  const added = await request(
    jwt,
    `/betaGroups/${group.id}/relationships/builds`,
    { data: [{ type: "builds", id: build.id }] },
  );
  if (added.status !== 204) {
    throw new Error(
      `Adding the build to ${groupName} failed with ${added.status}.`,
    );
  }
  const review = await request(jwt, "/betaAppReviewSubmissions", {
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
  console.log(`Added iOS build ${version} to the ${groupName} group.`);
}

main().catch((error) => {
  console.error(error.message);
  process.exitCode = 1;
});
