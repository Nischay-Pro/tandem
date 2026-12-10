#!/usr/bin/env node

import { Buffer } from "node:buffer";
import console from "node:console";
import { createPrivateKey, sign } from "node:crypto";
import { resolve } from "node:path";
import process from "node:process";
import { fileURLToPath, URLSearchParams } from "node:url";

export const PACKAGE = "app.tandemforactual.android";
const HOST = "https://androidpublisher.googleapis.com";
const APP = `/androidpublisher/v3/applications/${PACKAGE}`;
const SCOPE = "https://www.googleapis.com/auth/androidpublisher";
const DEFAULT_TOKEN_URI = "https://oauth2.googleapis.com/token";

function base64url(value) {
  return Buffer.from(value).toString("base64url");
}

export function serviceAccountAssertion(account, nowSeconds) {
  const header = base64url(JSON.stringify({ alg: "RS256", typ: "JWT" }));
  const claims = base64url(
    JSON.stringify({
      iss: account.client_email,
      scope: SCOPE,
      aud: account.token_uri ?? DEFAULT_TOKEN_URI,
      iat: nowSeconds,
      exp: nowSeconds + 3600,
    }),
  );
  const signature = sign(
    "sha256",
    Buffer.from(`${header}.${claims}`),
    createPrivateKey(account.private_key),
  );
  return `${header}.${claims}.${base64url(signature)}`;
}

function parseJson(text, what) {
  if (!text) {
    return null;
  }
  try {
    return JSON.parse(text);
  } catch {
    throw new Error(`${what} returned a response that isn't JSON.`);
  }
}

function errorMessage(text) {
  try {
    return JSON.parse(text)?.error?.message;
  } catch {
    return undefined;
  }
}

export async function accessToken(fetch, account, nowSeconds) {
  const response = await fetch(account.token_uri ?? DEFAULT_TOKEN_URI, {
    method: "POST",
    headers: { "content-type": "application/x-www-form-urlencoded" },
    body: new URLSearchParams({
      grant_type: "urn:ietf:params:oauth:grant-type:jwt-bearer",
      assertion: serviceAccountAssertion(account, nowSeconds),
    }).toString(),
  });
  if (response.status !== 200) {
    throw new Error(
      `Google sign-in for the service account failed with ${response.status}.`,
    );
  }
  return parseJson(await response.text(), "Google sign-in")?.access_token;
}

export function client(fetch, token) {
  return async (method, path, body, ok = [200]) => {
    const upload = body instanceof Uint8Array;
    const json = body && !upload;
    const response = await fetch(
      `${HOST}${upload ? "/upload" : ""}${APP}${path}`,
      {
        method,
        headers: {
          authorization: `Bearer ${token}`,
          ...(upload ? { "content-type": "image/png" } : {}),
          ...(json ? { "content-type": "application/json" } : {}),
        },
        body: json ? JSON.stringify(body) : body,
      },
    );
    const text = await response.text();
    if (!ok.includes(response.status)) {
      const detail = errorMessage(text);
      throw new Error(
        `${method} ${path} failed with ${response.status}${detail ? `: ${detail}` : "."}`,
      );
    }
    return parseJson(text, `${method} ${path}`);
  };
}

function matches(release, version, versionCode) {
  return (
    release.name === version ||
    (versionCode != null &&
      (release.versionCodes ?? []).includes(String(versionCode)))
  );
}

export async function promote({
  version,
  versionCode,
  moves,
  account,
  fetch,
  now = Date.now,
  log = console.log,
}) {
  const token = await accessToken(fetch, account, Math.floor(now() / 1000));
  const call = client(fetch, token);
  const edit = await call("POST", "/edits", {});
  const tracks = (name) =>
    call("GET", `/edits/${edit.id}/tracks/${encodeURIComponent(name)}`);
  let changed = 0;
  for (const { from, to } of moves) {
    const target = await tracks(to);
    if (
      (target.releases ?? []).some(
        (release) =>
          matches(release, version, versionCode) &&
          release.status === "completed",
      )
    ) {
      log(`${version} is already on the ${to} track.`);
      continue;
    }
    const source = (await tracks(from)).releases?.find((release) =>
      matches(release, version, versionCode),
    );
    if (!source) {
      await call("DELETE", `/edits/${edit.id}`, undefined, [200, 204]);
      throw new Error(`Google Play's ${from} track has no release ${version}.`);
    }
    await call("PUT", `/edits/${edit.id}/tracks/${encodeURIComponent(to)}`, {
      track: to,
      releases: [
        {
          name: source.name,
          versionCodes: source.versionCodes,
          releaseNotes: source.releaseNotes,
          status: "completed",
        },
      ],
    });
    log(`Moved ${version} from the ${from} track to ${to}.`);
    changed += 1;
  }
  if (changed === 0) {
    await call("DELETE", `/edits/${edit.id}`, undefined, [200, 204]);
    return;
  }
  await call("POST", `/edits/${edit.id}:commit`, {});
}

export function parseMoves(args) {
  return args.map((arg) => {
    const [from, to] = arg.split("=");
    if (!from || !to) {
      throw new Error(`Expected <source track>=<target track>, got ${arg}.`);
    }
    return { from, to };
  });
}

async function main() {
  const [version, ...moves] = process.argv.slice(2);
  if (!version || moves.length === 0) {
    throw new Error(
      "Usage: play-promote.mjs <version> <source track>=<target track>...",
    );
  }
  await promote({
    version,
    versionCode: process.env.VERSION_CODE || undefined,
    moves: parseMoves(moves),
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
