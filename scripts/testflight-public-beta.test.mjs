import { tokenSource } from "./app-store-connect.mjs";
import {
  FEEDBACK_LINE,
  publishPublicBeta,
  whatsNew,
} from "./testflight-public-beta.mjs";
import assert from "node:assert/strict";
import test from "node:test";

const API = "https://api.appstoreconnect.apple.com/v1";

function build(processingState, usesNonExemptEncryption = null) {
  return {
    id: "build-1",
    attributes: { processingState, usesNonExemptEncryption },
  };
}

function appStoreConnect(routes) {
  const calls = [];
  const fetch = async (url, init) => {
    const path = url.slice(API.length);
    const body = init.body ? JSON.parse(init.body) : undefined;
    calls.push({ method: init.method, path, body });
    const key = `${init.method} ${path.split("?")[0]}`;
    const route = routes[key];
    if (!route) {
      throw new Error(`Unexpected ${key}`);
    }
    const reply = typeof route === "function" ? route(body) : route;
    return {
      status: reply.status,
      text: async () => (reply.json ? JSON.stringify(reply.json) : ""),
    };
  };
  return { calls, fetch };
}

function happyRoutes(overrides = {}) {
  return {
    "GET /apps": { status: 200, json: { data: [{ id: "app-1" }] } },
    "GET /betaGroups": { status: 200, json: { data: [{ id: "group-1" }] } },
    "GET /builds": { status: 200, json: { data: [build("VALID")] } },
    "PATCH /builds/build-1": { status: 200, json: { data: {} } },
    "GET /builds/build-1/betaBuildLocalizations": {
      status: 200,
      json: { data: [] },
    },
    "POST /betaBuildLocalizations": { status: 201, json: { data: {} } },
    "POST /betaGroups/group-1/relationships/builds": { status: 204 },
    "POST /betaAppReviewSubmissions": { status: 201, json: { data: {} } },
    ...overrides,
  };
}

function clock() {
  let time = 0;
  return {
    now: () => time,
    sleep: async (ms) => {
      time += ms;
    },
  };
}

function run(fetch, extra = {}) {
  const logs = [];
  const { now, sleep } = clock();
  return publishPublicBeta({
    version: "2026.12.1",
    changes: "• Faster sync",
    declaresNoEncryption: true,
    fetch,
    getToken: () => "token",
    pollIntervalMs: 10,
    timeoutMs: 100,
    now,
    sleep,
    log: (line) => logs.push(line),
    ...extra,
  }).then(() => logs);
}

test("waits for the newest upload to finish processing", async () => {
  const states = [[], [build("PROCESSING")], [build("VALID", false)]];
  const { calls, fetch } = appStoreConnect(
    happyRoutes({
      "GET /builds": () => ({ status: 200, json: { data: states.shift() } }),
    }),
  );
  await run(fetch);
  const polls = calls.filter((call) => call.path.startsWith("/builds?"));
  assert.equal(polls.length, 3);
  assert.match(polls[0].path, /sort=-uploadedDate&limit=1/);
  assert.match(polls[0].path, /preReleaseVersion\.version\]=2026\.12\.1/);
});

for (const state of ["FAILED", "INVALID"]) {
  test(`fails when processing ends ${state}`, async () => {
    const { fetch } = appStoreConnect(
      happyRoutes({
        "GET /builds": { status: 200, json: { data: [build(state)] } },
      }),
    );
    await assert.rejects(run(fetch), new RegExp(state));
  });
}

test("fails when processing outlasts the limit", async () => {
  const { calls, fetch } = appStoreConnect(
    happyRoutes({
      "GET /builds": { status: 200, json: { data: [build("PROCESSING")] } },
    }),
  );
  await assert.rejects(run(fetch), /not processed within/);
  assert.equal(
    calls.filter((call) => call.path.startsWith("/builds?")).length,
    11,
  );
});

test("declares no export-regulated encryption when unanswered", async () => {
  const { calls, fetch } = appStoreConnect(happyRoutes());
  await run(fetch);
  const patch = calls.find((call) => call.method === "PATCH");
  assert.deepEqual(patch.body.data.attributes, {
    usesNonExemptEncryption: false,
  });
});

test("leaves an answered export compliance alone", async () => {
  const { calls, fetch } = appStoreConnect(
    happyRoutes({
      "GET /builds": { status: 200, json: { data: [build("VALID", false)] } },
    }),
  );
  await run(fetch);
  assert.ok(!calls.some((call) => call.path === "/builds/build-1"));
});

test("refuses to answer compliance without the Info.plist declaration", async () => {
  const { calls, fetch } = appStoreConnect(happyRoutes());
  await assert.rejects(
    run(fetch, { declaresNoEncryption: false }),
    /ITSAppUsesNonExemptEncryption/,
  );
  assert.ok(!calls.some((call) => call.method === "PATCH"));
});

test("creates the en-US What to Test text", async () => {
  const { calls, fetch } = appStoreConnect(happyRoutes());
  await run(fetch);
  const created = calls.find((call) => call.path === "/betaBuildLocalizations");
  assert.equal(created.body.data.attributes.locale, "en-US");
  assert.equal(
    created.body.data.attributes.whatsNew,
    `• Faster sync\n\n${FEEDBACK_LINE}`,
  );
  assert.equal(created.body.data.relationships.build.data.id, "build-1");
});

test("updates an existing en-US What to Test text", async () => {
  const { calls, fetch } = appStoreConnect(
    happyRoutes({
      "GET /builds/build-1/betaBuildLocalizations": {
        status: 200,
        json: {
          data: [
            { id: "loc-de", attributes: { locale: "de-DE" } },
            { id: "loc-en", attributes: { locale: "en-US" } },
          ],
        },
      },
      "PATCH /betaBuildLocalizations/loc-en": { status: 200, json: {} },
    }),
  );
  await run(fetch);
  assert.ok(!calls.some((call) => call.path === "/betaBuildLocalizations"));
  const patched = calls.find(
    (call) => call.path === "/betaBuildLocalizations/loc-en",
  );
  assert.match(patched.body.data.attributes.whatsNew, /^• Faster sync/);
});

test("treats an already added or submitted build as done", async () => {
  const { calls, fetch } = appStoreConnect(
    happyRoutes({
      "POST /betaGroups/group-1/relationships/builds": { status: 409 },
      "POST /betaAppReviewSubmissions": { status: 409 },
    }),
  );
  const logs = await run(fetch);
  assert.equal(calls.at(-1).path, "/betaAppReviewSubmissions");
  assert.match(logs.at(-1), /Added iOS build 2026\.12\.1/);
});

test("fails on other errors from the group or review", async () => {
  const group = appStoreConnect(
    happyRoutes({
      "POST /betaGroups/group-1/relationships/builds": { status: 422 },
    }),
  );
  await assert.rejects(run(group.fetch), /failed with 422/);
  const review = appStoreConnect(
    happyRoutes({ "POST /betaAppReviewSubmissions": { status: 500 } }),
  );
  await assert.rejects(run(review.fetch), /failed with 500/);
});

test("stops with a notice when the app or group is missing", async () => {
  const noApp = appStoreConnect(
    happyRoutes({ "GET /apps": { status: 200, json: { data: [] } } }),
  );
  assert.match((await run(noApp.fetch))[0], /::notice::.*has no app/);
  const noGroup = appStoreConnect(
    happyRoutes({ "GET /betaGroups": { status: 200, json: { data: [] } } }),
  );
  assert.match((await run(noGroup.fetch))[0], /::notice::No TestFlight group/);
  assert.equal(noGroup.calls.length, 2);
});

test("renews the token before it expires", () => {
  let time = 0;
  let issued = 0;
  const getToken = tokenSource(
    (seconds) => `token-${(issued += 1)}-${seconds}`,
    () => time,
  );
  assert.equal(getToken(), "token-1-0");
  time = 9 * 60_000;
  assert.equal(getToken(), "token-1-0");
  time = 10 * 60_000;
  assert.equal(getToken(), "token-2-600");
});

test("keeps What to Test within 4000 characters and ends with feedback", () => {
  const lines = Array.from(
    { length: 200 },
    (_, index) => `• Change ${index} ${"x".repeat(40)}`,
  );
  const text = whatsNew(lines.join("\n"));
  assert.ok(text.length <= 4000);
  assert.ok(text.endsWith(`\n\n${FEEDBACK_LINE}`));
  assert.ok(text.startsWith("• Change 0 "));
  assert.ok(!text.includes("Change 199"));
  assert.equal(whatsNew(""), `Bug fixes and improvements.\n\n${FEEDBACK_LINE}`);
});
