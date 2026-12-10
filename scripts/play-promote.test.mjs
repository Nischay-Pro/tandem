import "./play-listing.test.mjs";
import { PACKAGE, parseMoves, promote } from "./play-promote.mjs";
import assert from "node:assert/strict";
import { Buffer } from "node:buffer";
import { generateKeyPairSync, verify } from "node:crypto";
import test from "node:test";
import { URLSearchParams } from "node:url";

const API = `https://androidpublisher.googleapis.com/androidpublisher/v3/applications/${PACKAGE}`;
const TOKEN_URI = "https://oauth2.googleapis.com/token";
const { privateKey, publicKey } = generateKeyPairSync("rsa", {
  modulusLength: 2048,
});
const account = {
  client_email: "ci@example.iam.gserviceaccount.com",
  private_key: privateKey.export({ type: "pkcs8", format: "pem" }),
  token_uri: TOKEN_URI,
};

function release(name, versionCodes, status = "completed") {
  return {
    name,
    versionCodes,
    status,
    releaseNotes: [{ language: "en-US", text: `• ${name}` }],
  };
}

function play(routes) {
  const calls = [];
  const fetch = async (url, init) => {
    if (url === TOKEN_URI) {
      calls.push({ method: init.method, path: "token", body: init.body });
      return {
        status: 200,
        text: async () => JSON.stringify({ access_token: "token" }),
      };
    }
    const path = decodeURIComponent(url.slice(API.length));
    const body = init.body ? JSON.parse(init.body) : undefined;
    calls.push({ method: init.method, path, body });
    const key = `${init.method} ${path}`;
    const reply = routes[key] ?? { status: 200, json: {} };
    return {
      status: reply.status,
      text: async () =>
        reply.text ?? (reply.json ? JSON.stringify(reply.json) : ""),
    };
  };
  return { calls, fetch };
}

function happyRoutes(overrides = {}) {
  return {
    "POST /edits": { status: 200, json: { id: "edit-1" } },
    "GET /edits/edit-1/tracks/alpha": {
      status: 200,
      json: {
        track: "alpha",
        releases: [release("2026.12.1", ["400012349"])],
      },
    },
    "GET /edits/edit-1/tracks/wear:alpha": {
      status: 200,
      json: {
        track: "wear:alpha",
        releases: [release("2026.12.1", ["400012348"])],
      },
    },
    "GET /edits/edit-1/tracks/production": {
      status: 200,
      json: { track: "production", releases: [release("2026.11.3", ["1"])] },
    },
    "GET /edits/edit-1/tracks/wear:production": {
      status: 200,
      json: { track: "wear:production", releases: [] },
    },
    ...overrides,
  };
}

const moves = parseMoves(["alpha=production", "wear:alpha=wear:production"]);

function run(fetch, extra = {}) {
  const logs = [];
  return promote({
    version: "2026.12.1",
    moves,
    account,
    fetch,
    now: () => 1_000_000,
    log: (line) => logs.push(line),
    ...extra,
  }).then(() => logs);
}

test("signs a service-account assertion for the token", async () => {
  const { calls, fetch } = play(happyRoutes());
  await run(fetch);
  const form = new URLSearchParams(calls[0].body);
  assert.equal(
    form.get("grant_type"),
    "urn:ietf:params:oauth:grant-type:jwt-bearer",
  );
  const [header, claims, signature] = form.get("assertion").split(".");
  assert.deepEqual(JSON.parse(Buffer.from(header, "base64url")), {
    alg: "RS256",
    typ: "JWT",
  });
  const decoded = JSON.parse(Buffer.from(claims, "base64url"));
  assert.equal(decoded.iss, account.client_email);
  assert.equal(decoded.aud, TOKEN_URI);
  assert.equal(decoded.iat, 1000);
  assert.ok(
    verify(
      "sha256",
      Buffer.from(`${header}.${claims}`),
      publicKey,
      Buffer.from(signature, "base64url"),
    ),
  );
});

test("moves the phone and Wear OS releases to production in one edit", async () => {
  const { calls, fetch } = play(happyRoutes());
  await run(fetch);
  const puts = calls.filter((call) => call.method === "PUT");
  assert.deepEqual(
    puts.map((call) => call.path),
    ["/edits/edit-1/tracks/production", "/edits/edit-1/tracks/wear:production"],
  );
  assert.deepEqual(puts[0].body, {
    track: "production",
    releases: [
      {
        name: "2026.12.1",
        versionCodes: ["400012349"],
        releaseNotes: [{ language: "en-US", text: "• 2026.12.1" }],
        status: "completed",
      },
    ],
  });
  assert.equal(puts[1].body.releases[0].versionCodes[0], "400012348");
  assert.equal(calls.at(-1).path, "/edits/edit-1:commit");
  assert.equal(calls.at(-1).method, "POST");
});

test("finds the release by version code when the name differs", async () => {
  const { calls, fetch } = play(
    happyRoutes({
      "GET /edits/edit-1/tracks/alpha": {
        status: 200,
        json: { releases: [release("400012349 (2026.12.1)", ["400012349"])] },
      },
    }),
  );
  await run(fetch, { versionCode: 400012349, moves: [moves[0]] });
  const put = calls.find((call) => call.method === "PUT");
  assert.equal(put.body.releases[0].name, "400012349 (2026.12.1)");
});

test("skips a track that already has the release and commits nothing new", async () => {
  const done = {
    status: 200,
    json: { releases: [release("2026.12.1", ["400012349"])] },
  };
  const { calls, fetch } = play(
    happyRoutes({
      "GET /edits/edit-1/tracks/production": done,
      "GET /edits/edit-1/tracks/wear:production": done,
    }),
  );
  const logs = await run(fetch);
  assert.match(logs[0], /already on the production track/);
  assert.ok(!calls.some((call) => call.method === "PUT"));
  assert.equal(calls.at(-1).method, "DELETE");
});

test("fails and discards the edit when the testing track lacks the release", async () => {
  const { calls, fetch } = play(
    happyRoutes({
      "GET /edits/edit-1/tracks/wear:alpha": {
        status: 200,
        json: { releases: [release("2026.12.0", ["400012000"])] },
      },
    }),
  );
  await assert.rejects(
    run(fetch),
    /wear:alpha track has no release 2026\.12\.1/,
  );
  assert.equal(calls.at(-1).method, "DELETE");
  assert.ok(!calls.some((call) => call.path.endsWith(":commit")));
});

test("fails on an API error", async () => {
  const { fetch } = play(
    happyRoutes({ "POST /edits/edit-1:commit": { status: 403 } }),
  );
  await assert.rejects(run(fetch), /commit failed with 403/);
});

test("reports Google's error message", async () => {
  const { fetch } = play(
    happyRoutes({
      "POST /edits/edit-1:commit": {
        status: 400,
        json: { error: { message: "Release notes are too long." } },
      },
    }),
  );
  await assert.rejects(
    run(fetch),
    /commit failed with 400: Release notes are too long\./,
  );
});

test("fails clearly on a response that isn't JSON", async () => {
  const { fetch } = play(
    happyRoutes({ "POST /edits": { status: 200, text: "<html>" } }),
  );
  await assert.rejects(
    run(fetch),
    /POST \/edits returned a response that isn't JSON/,
  );
});

test("fails clearly on a 5xx page with HTML", async () => {
  const { fetch } = play(
    happyRoutes({ "POST /edits": { status: 502, text: "<html>" } }),
  );
  await assert.rejects(run(fetch), /POST \/edits failed with 502\./);
});

test("parses track moves", () => {
  assert.deepEqual(moves, [
    { from: "alpha", to: "production" },
    { from: "wear:alpha", to: "wear:production" },
  ]);
  assert.throws(() => parseMoves(["alpha"]), /Expected/);
});
