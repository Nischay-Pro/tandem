import { API } from "./app-store-connect.mjs";
import { submitForReview } from "./app-store-submit.mjs";
import assert from "node:assert/strict";
import test from "node:test";

function appStoreConnect(routes) {
  const calls = [];
  const fetch = async (url, init) => {
    const path = decodeURIComponent(url.slice(API.length));
    const body = init.body ? JSON.parse(init.body) : undefined;
    calls.push({ method: init.method, path, body });
    const [route, query = ""] = path.split("?");
    const key = `${init.method} ${route}`;
    const reply =
      routes[
        `${key}?${query.match(/filter\[(versionString|appStoreState)\]/)?.[1]}`
      ] ?? routes[key];
    if (!reply) {
      throw new Error(`Unexpected ${key}`);
    }
    return {
      status: reply.status,
      text: async () =>
        reply.text ?? (reply.json ? JSON.stringify(reply.json) : ""),
    };
  };
  return { calls, fetch };
}

const none = { status: 200, json: { data: [] } };

function version(state = "PREPARE_FOR_SUBMISSION", id = "version-1") {
  return { id, attributes: { appVersionState: state } };
}

function happyRoutes(overrides = {}) {
  return {
    "GET /apps": { status: 200, json: { data: [{ id: "app-1" }] } },
    "GET /builds": { status: 200, json: { data: [{ id: "build-1" }] } },
    "GET /apps/app-1/appStoreVersions?versionString": none,
    "GET /apps/app-1/appStoreVersions?appStoreState": none,
    "POST /appStoreVersions": { status: 201, json: { data: version() } },
    "PATCH /appStoreVersions/version-1/relationships/build": { status: 204 },
    "GET /appStoreVersions/version-1/appStoreVersionLocalizations": {
      status: 200,
      json: {
        data: [{ id: "text-1", attributes: { locale: "en-US", whatsNew: "" } }],
      },
    },
    "PATCH /appStoreVersionLocalizations/text-1": { status: 200, json: {} },
    "GET /reviewSubmissions": none,
    "POST /reviewSubmissions": {
      status: 201,
      json: { data: { id: "submission-1" } },
    },
    "POST /reviewSubmissionItems": { status: 201, json: { data: {} } },
    "PATCH /reviewSubmissions/submission-1": { status: 200, json: {} },
    ...overrides,
  };
}

function run(fetch, whatsNew = "") {
  const logs = [];
  return submitForReview({
    version: "2026.12.1",
    whatsNew,
    fetch,
    getToken: () => "token",
    log: (line) => logs.push(line),
  }).then(() => logs);
}

test("creates the version, attaches the newest valid build and submits it", async () => {
  const { calls, fetch } = appStoreConnect(happyRoutes());
  const logs = await run(fetch);
  const buildQuery = calls.find((call) => call.path.startsWith("/builds?"));
  assert.match(
    buildQuery.path,
    /filter\[preReleaseVersion\.version\]=2026\.12\.1/,
  );
  assert.match(buildQuery.path, /filter\[processingState\]=VALID/);
  assert.match(buildQuery.path, /sort=-uploadedDate&limit=1/);
  const created = calls.find((call) => call.path === "/appStoreVersions");
  assert.deepEqual(created.body.data.attributes, {
    platform: "IOS",
    versionString: "2026.12.1",
    releaseType: "MANUAL",
  });
  assert.equal(created.body.data.relationships.app.data.id, "app-1");
  const attached = calls.find((call) =>
    call.path.endsWith("/relationships/build"),
  );
  assert.deepEqual(attached.body, { data: { type: "builds", id: "build-1" } });
  const submission = calls.find(
    (call) => call.method === "POST" && call.path === "/reviewSubmissions",
  );
  assert.equal(submission.body.data.attributes.platform, "IOS");
  const item = calls.find((call) => call.path === "/reviewSubmissionItems");
  assert.equal(
    item.body.data.relationships.reviewSubmission.data.id,
    "submission-1",
  );
  assert.equal(
    item.body.data.relationships.appStoreVersion.data.id,
    "version-1",
  );
  assert.deepEqual(calls.at(-1).body.data.attributes, { submitted: true });
  assert.match(logs.at(-1), /Submitted iOS 2026\.12\.1/);
});

test("reuses the version for the release and an open draft submission", async () => {
  const { calls, fetch } = appStoreConnect(
    happyRoutes({
      "GET /apps/app-1/appStoreVersions?versionString": {
        status: 200,
        json: { data: [version()] },
      },
      "GET /reviewSubmissions": {
        status: 200,
        json: { data: [{ id: "submission-1" }] },
      },
    }),
  );
  await run(fetch);
  assert.ok(
    !calls.some(
      (call) => call.method === "POST" && call.path === "/appStoreVersions",
    ),
  );
  assert.ok(
    !calls.some(
      (call) => call.method === "POST" && call.path === "/reviewSubmissions",
    ),
  );
  assert.match(
    calls.find((call) => call.path.startsWith("/reviewSubmissions?")).path,
    /filter\[state\]=READY_FOR_REVIEW/,
  );
});

test("renames an unsubmitted version left from an earlier release", async () => {
  const { calls, fetch } = appStoreConnect(
    happyRoutes({
      "GET /apps/app-1/appStoreVersions?appStoreState": {
        status: 200,
        json: { data: [version("PREPARE_FOR_SUBMISSION", "version-1")] },
      },
      "PATCH /appStoreVersions/version-1": {
        status: 200,
        json: { data: version() },
      },
    }),
  );
  await run(fetch);
  const renamed = calls.find(
    (call) => call.path === "/appStoreVersions/version-1",
  );
  assert.equal(renamed.body.data.attributes.versionString, "2026.12.1");
  assert.ok(!calls.some((call) => call.path === "/appStoreVersions"));
});

test("treats a version already in review as submitted", async () => {
  const { calls, fetch } = appStoreConnect(
    happyRoutes({
      "GET /apps/app-1/appStoreVersions?versionString": {
        status: 200,
        json: { data: [version("WAITING_FOR_REVIEW")] },
      },
    }),
  );
  const logs = await run(fetch);
  assert.match(logs.at(-1), /already submitted.*WAITING_FOR_REVIEW/);
  assert.ok(!calls.some((call) => call.method === "PATCH"));
});

const conflict = {
  status: 409,
  json: { errors: [{ detail: "Missing screenshots." }] },
};

function items(versionId) {
  return {
    status: 200,
    json: {
      data: [
        {
          relationships: {
            appStoreVersion: {
              data: { type: "appStoreVersions", id: versionId },
            },
          },
        },
      ],
    },
  };
}

test("treats a version already in the review submission as added", async () => {
  const { calls, fetch } = appStoreConnect(
    happyRoutes({
      "POST /reviewSubmissionItems": conflict,
      "GET /reviewSubmissions/submission-1/items": items("version-1"),
    }),
  );
  assert.match((await run(fetch)).at(-1), /Submitted iOS/);
  assert.match(
    calls.find((call) => call.path.includes("/items?")).path,
    /include=appStoreVersion/,
  );
});

test("fails when the review submission rejects the version", async () => {
  const { fetch } = appStoreConnect(
    happyRoutes({
      "POST /reviewSubmissionItems": conflict,
      "GET /reviewSubmissions/submission-1/items": items("version-0"),
    }),
  );
  await assert.rejects(
    run(fetch),
    /Adding iOS 2026\.12\.1 .* failed with 409: Missing screenshots\./,
  );
});

test("fails with Apple's errors when the submission is rejected", async () => {
  const { fetch } = appStoreConnect(
    happyRoutes({ "PATCH /reviewSubmissions/submission-1": conflict }),
  );
  await assert.rejects(
    run(fetch),
    /App Store review failed with 409: Missing screenshots\./,
  );
});

test("fails clearly on responses that aren't JSON", async () => {
  const html = (status) =>
    appStoreConnect(happyRoutes({ "GET /apps": { status, text: "<html>" } }));
  await assert.rejects(run(html(200).fetch), /GET \/apps.* isn't JSON/);
  await assert.rejects(run(html(503).fetch), /GET \/apps.*failed with 503\./);
});

test("fails on other API errors", async () => {
  const attach = appStoreConnect(
    happyRoutes({
      "PATCH /appStoreVersions/version-1/relationships/build": { status: 422 },
    }),
  );
  await assert.rejects(run(attach.fetch), /Attaching build build-1.*422/);
  const submit = appStoreConnect(
    happyRoutes({ "PATCH /reviewSubmissions/submission-1": { status: 500 } }),
  );
  await assert.rejects(run(submit.fetch), /App Store review failed with 500/);
});

test("stops with a notice when the app or build is missing", async () => {
  const noApp = appStoreConnect(happyRoutes({ "GET /apps": none }));
  assert.match((await run(noApp.fetch))[0], /::notice::.*has no app/);
  const noBuild = appStoreConnect(happyRoutes({ "GET /builds": none }));
  assert.match(
    (await run(noBuild.fetch))[0],
    /::notice::TestFlight has no processed iOS build 2026\.12\.1/,
  );
  assert.equal(noBuild.calls.length, 2);
});

test("fills an empty What's New with the release notes", async () => {
  const { calls, fetch } = appStoreConnect(happyRoutes());
  await run(fetch, "• Faster sync\n");
  const saved = calls.find(
    (call) => call.path === "/appStoreVersionLocalizations/text-1",
  );
  assert.deepEqual(saved.body.data.attributes, { whatsNew: "• Faster sync" });
  const empty = appStoreConnect(happyRoutes());
  await run(empty.fetch);
  assert.equal(
    empty.calls.find(
      (call) => call.path === "/appStoreVersionLocalizations/text-1",
    ).body.data.attributes.whatsNew,
    "Bug fixes and improvements.",
  );
});

test("keeps a What's New that is already written", async () => {
  const { calls, fetch } = appStoreConnect(
    happyRoutes({
      "GET /appStoreVersions/version-1/appStoreVersionLocalizations": {
        status: 200,
        json: {
          data: [
            { id: "text-1", attributes: { locale: "en-US", whatsNew: "Hi" } },
          ],
        },
      },
    }),
  );
  await run(fetch, "• Faster sync");
  assert.ok(
    !calls.some((call) =>
      call.path.startsWith("/appStoreVersionLocalizations"),
    ),
  );
});

test("submits the first version, which can't have What's New", async () => {
  const { fetch } = appStoreConnect(
    happyRoutes({
      "PATCH /appStoreVersionLocalizations/text-1": {
        status: 409,
        json: {
          errors: [{ source: { pointer: "/data/attributes/whatsNew" } }],
        },
      },
    }),
  );
  const logs = await run(fetch, "• Faster sync");
  assert.ok(logs.some((line) => /first App Store version/.test(line)));
  assert.match(logs.at(-1), /Submitted iOS/);
});
