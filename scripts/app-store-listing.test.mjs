import { API } from "./app-store-connect.mjs";
import {
  readListing,
  readScreenshots,
  reviewDetailsFromEnv,
  updateListing,
} from "./app-store-listing.mjs";
import assert from "node:assert/strict";
import { Buffer } from "node:buffer";
import { createHash } from "node:crypto";
import { mkdir, mkdtemp, rm, writeFile } from "node:fs/promises";
import { tmpdir } from "node:os";
import { join } from "node:path";
import test from "node:test";

const UPLOAD_URL = "https://upload.example/part";

function png(width, height, extra = "") {
  const header = Buffer.alloc(24);
  Buffer.from("89504e470d0a1a0a", "hex").copy(header);
  header.writeUInt32BE(13, 8);
  header.write("IHDR", 12);
  header.writeUInt32BE(width, 16);
  header.writeUInt32BE(height, 20);
  return Buffer.concat([header, Buffer.from(extra)]);
}

function md5(bytes) {
  return createHash("md5").update(bytes).digest("hex");
}

function appStoreConnect(routes) {
  const calls = [];
  const uploads = [];
  const fetch = async (url, init) => {
    if (url.startsWith(UPLOAD_URL)) {
      uploads.push({
        url,
        method: init.method,
        headers: init.headers,
        body: init.body,
      });
      return { ok: true, status: 200 };
    }
    const path = decodeURIComponent(url.slice(API.length));
    const body = init.body ? JSON.parse(init.body) : undefined;
    calls.push({ method: init.method, path, body });
    const [route, query = ""] = path.split("?");
    const key = `${init.method} ${route}`;
    const filter = query.match(/filter\[(versionString|appStoreState)\]/)?.[1];
    const reply = routes[`${key}?${filter}`] ?? routes[key];
    if (!reply) {
      throw new Error(`Unexpected ${key}`);
    }
    const value = typeof reply === "function" ? reply(body) : reply;
    return {
      status: value.status,
      text: async () => (value.json ? JSON.stringify(value.json) : ""),
    };
  };
  return { calls, uploads, fetch };
}

const none = { status: 200, json: { data: [] } };
const ok = { status: 200, json: { data: {} } };

const listing = {
  locales: {
    "en-US": {
      version: {
        description: "Budget.",
        keywords: "envelope,money",
        promotionalText: "Promo.",
        supportUrl: "https://example.com/support",
        marketingUrl: "https://example.com",
      },
      info: {
        name: "Tandem for Actual",
        subtitle: "Local-first envelope budgeting",
        privacyPolicyUrl: "https://example.com/privacy",
      },
    },
  },
  primaryCategory: "FINANCE",
  secondaryCategory: "PRODUCTIVITY",
  copyright: "2026 Nischay Mamidi",
  reviewNotes: "Use the demo server.",
};

const review = {
  notes: "Use the demo server.",
  demoAccountName: "https://tandem-demo.example",
  demoAccountPassword: "pw",
  demoAccountRequired: true,
};

const iphone = png(1320, 2868, "budget");
const screenshots = {
  "en-US": {
    APP_IPHONE_67: [
      { fileName: "01-budget.png", bytes: iphone, checksum: md5(iphone) },
    ],
  },
};

function version(attributes = {}) {
  return {
    id: "version-1",
    attributes: {
      appVersionState: "PREPARE_FOR_SUBMISSION",
      versionString: "2026.12.12",
      ...attributes,
    },
  };
}

function happyRoutes(overrides = {}) {
  return {
    "GET /apps": { status: 200, json: { data: [{ id: "app-1" }] } },
    "GET /apps/app-1/appStoreVersions?versionString": none,
    "GET /apps/app-1/appStoreVersions?appStoreState": {
      status: 200,
      json: { data: [version({ versionString: "1.0" })] },
    },
    "PATCH /appStoreVersions/version-1": (body) => ({
      status: 200,
      json: { data: version(body.data.attributes) },
    }),
    "GET /appStoreVersions/version-1/appStoreVersionLocalizations": none,
    "POST /appStoreVersionLocalizations": {
      status: 201,
      json: { data: { id: "text-1" } },
    },
    "GET /apps/app-1/appInfos": {
      status: 200,
      json: {
        data: [
          { id: "info-live", attributes: { state: "READY_FOR_DISTRIBUTION" } },
          { id: "info-1", attributes: { state: "PREPARE_FOR_SUBMISSION" } },
        ],
      },
    },
    "GET /appInfos/info-1/appInfoLocalizations": {
      status: 200,
      json: {
        data: [
          {
            id: "name-1",
            attributes: { locale: "en-US", name: "Tandem", subtitle: null },
          },
        ],
      },
    },
    "PATCH /appInfoLocalizations/name-1": ok,
    "PATCH /appInfos/info-1": ok,
    "GET /appStoreVersions/version-1/appStoreReviewDetail": {
      status: 200,
      json: { data: null },
    },
    "POST /appStoreReviewDetails": { status: 201, json: { data: {} } },
    "GET /appStoreVersionLocalizations/text-1/appScreenshotSets": none,
    "POST /appScreenshotSets": { status: 201, json: { data: { id: "set-1" } } },
    "POST /appScreenshots": {
      status: 201,
      json: {
        data: {
          id: "shot-1",
          attributes: {
            uploadOperations: [
              {
                method: "PUT",
                url: `${UPLOAD_URL}/1`,
                offset: 0,
                length: 10,
                requestHeaders: [{ name: "Content-Type", value: "image/png" }],
              },
              {
                method: "PUT",
                url: `${UPLOAD_URL}/2`,
                offset: 10,
                length: iphone.length - 10,
                requestHeaders: [],
              },
            ],
          },
        },
      },
    },
    "PATCH /appScreenshots/shot-1": ok,
    ...overrides,
  };
}

async function run(fetch, options = {}) {
  const logs = [];
  await updateListing({
    version: "2026.12.12",
    listing,
    review,
    whatsNew: "• Faster sync\n",
    screenshots,
    fetch,
    getToken: () => "token",
    log: (line) => logs.push(line),
    ...options,
  });
  return logs;
}

function sent(calls, method, path) {
  return calls.filter((call) => call.method === method && call.path === path);
}

test("fills an empty version: renames it, writes the text, review details and screenshots", async () => {
  const { calls, uploads, fetch } = appStoreConnect(happyRoutes());
  const logs = await run(fetch);
  const [rename, settings] = sent(
    calls,
    "PATCH",
    "/appStoreVersions/version-1",
  );
  assert.deepEqual(rename.body.data.attributes, {
    versionString: "2026.12.12",
    releaseType: "MANUAL",
  });
  assert.deepEqual(settings.body.data.attributes, {
    copyright: "2026 Nischay Mamidi",
  });
  const [text] = sent(calls, "POST", "/appStoreVersionLocalizations");
  assert.deepEqual(text.body.data.attributes, {
    locale: "en-US",
    ...listing.locales["en-US"].version,
    whatsNew: "• Faster sync",
  });
  assert.equal(
    text.body.data.relationships.appStoreVersion.data.id,
    "version-1",
  );
  const [name] = sent(calls, "PATCH", "/appInfoLocalizations/name-1");
  assert.deepEqual(name.body.data.attributes, listing.locales["en-US"].info);
  const [categories] = sent(calls, "PATCH", "/appInfos/info-1");
  assert.equal(
    categories.body.data.relationships.primaryCategory.data.id,
    "FINANCE",
  );
  assert.equal(
    categories.body.data.relationships.secondaryCategory.data.id,
    "PRODUCTIVITY",
  );
  const [details] = sent(calls, "POST", "/appStoreReviewDetails");
  assert.deepEqual(details.body.data.attributes, review);
  const [set] = sent(calls, "POST", "/appScreenshotSets");
  assert.equal(set.body.data.attributes.screenshotDisplayType, "APP_IPHONE_67");
  assert.equal(
    set.body.data.relationships.appStoreVersionLocalization.data.id,
    "text-1",
  );
  const [reserved] = sent(calls, "POST", "/appScreenshots");
  assert.deepEqual(reserved.body.data.attributes, {
    fileName: "01-budget.png",
    fileSize: iphone.length,
  });
  assert.equal(uploads.length, 2);
  assert.deepEqual(uploads[0].headers, { "Content-Type": "image/png" });
  assert.deepEqual(
    Buffer.concat(uploads.map((upload) => Buffer.from(upload.body))),
    iphone,
  );
  const [commit] = sent(calls, "PATCH", "/appScreenshots/shot-1");
  assert.deepEqual(commit.body.data.attributes, {
    uploaded: true,
    sourceFileChecksum: md5(iphone),
  });
  assert.match(logs.at(-1), /listing of iOS 2026\.12\.12 is up to date/);
});

test("changes nothing but the categories when the listing already matches", async () => {
  const done = { state: "COMPLETE" };
  const { calls, uploads, fetch } = appStoreConnect(
    happyRoutes({
      "GET /apps/app-1/appStoreVersions?versionString": {
        status: 200,
        json: {
          data: [
            version({
              copyright: "2026 Nischay Mamidi",
              releaseType: "MANUAL",
            }),
          ],
        },
      },
      "GET /appStoreVersions/version-1/appStoreVersionLocalizations": {
        status: 200,
        json: {
          data: [
            {
              id: "text-1",
              attributes: {
                locale: "en-US",
                ...listing.locales["en-US"].version,
                whatsNew: "• Faster sync",
              },
            },
          ],
        },
      },
      "GET /appInfos/info-1/appInfoLocalizations": {
        status: 200,
        json: {
          data: [
            {
              id: "name-1",
              attributes: { locale: "en-US", ...listing.locales["en-US"].info },
            },
          ],
        },
      },
      "GET /appStoreVersions/version-1/appStoreReviewDetail": {
        status: 200,
        json: { data: { id: "review-1", attributes: review } },
      },
      "GET /appStoreVersionLocalizations/text-1/appScreenshotSets": {
        status: 200,
        json: {
          data: [
            {
              id: "set-1",
              attributes: { screenshotDisplayType: "APP_IPHONE_67" },
            },
          ],
        },
      },
      "GET /appScreenshotSets/set-1/appScreenshots": {
        status: 200,
        json: {
          data: [
            {
              id: "old-1",
              attributes: {
                fileName: "01-budget.png",
                sourceFileChecksum: md5(iphone),
                assetDeliveryState: done,
              },
            },
          ],
        },
      },
    }),
  );
  await run(fetch);
  const writes = calls.filter((call) => call.method !== "GET");
  assert.deepEqual(
    writes.map((call) => `${call.method} ${call.path}`),
    ["PATCH /appInfos/info-1"],
  );
  assert.equal(uploads.length, 0);
});

test("replaces screenshots that changed", async () => {
  const { calls, fetch } = appStoreConnect(
    happyRoutes({
      "GET /appStoreVersionLocalizations/text-1/appScreenshotSets": {
        status: 200,
        json: {
          data: [
            {
              id: "set-1",
              attributes: { screenshotDisplayType: "APP_IPHONE_67" },
            },
          ],
        },
      },
      "GET /appScreenshotSets/set-1/appScreenshots": {
        status: 200,
        json: {
          data: [
            {
              id: "old-1",
              attributes: {
                fileName: "01-budget.png",
                sourceFileChecksum: "stale",
                assetDeliveryState: { state: "COMPLETE" },
              },
            },
          ],
        },
      },
      "DELETE /appScreenshots/old-1": { status: 204 },
    }),
  );
  await run(fetch);
  assert.equal(sent(calls, "DELETE", "/appScreenshots/old-1").length, 1);
  assert.equal(sent(calls, "POST", "/appScreenshotSets").length, 0);
  assert.equal(
    sent(calls, "POST", "/appScreenshots")[0].body.data.relationships
      .appScreenshotSet.data.id,
    "set-1",
  );
});

test("leaves What's New out of the first version", async () => {
  let attempts = 0;
  const { calls, fetch } = appStoreConnect(
    happyRoutes({
      "POST /appStoreVersionLocalizations": (body) => {
        attempts += 1;
        return body.data.attributes.whatsNew
          ? {
              status: 409,
              json: {
                errors: [{ source: { pointer: "/data/attributes/whatsNew" } }],
              },
            }
          : { status: 201, json: { data: { id: "text-1" } } };
      },
    }),
  );
  const logs = await run(fetch, { screenshots: null });
  assert.equal(attempts, 2);
  const [, retry] = sent(calls, "POST", "/appStoreVersionLocalizations");
  assert.equal(retry.body.data.attributes.whatsNew, undefined);
  assert.ok(logs.some((line) => /first App Store version/.test(line)));
});

test("refuses a version that is already submitted", async () => {
  const { calls, fetch } = appStoreConnect(
    happyRoutes({
      "GET /apps/app-1/appStoreVersions?versionString": {
        status: 200,
        json: { data: [version({ appVersionState: "WAITING_FOR_REVIEW" })] },
      },
    }),
  );
  await assert.rejects(run(fetch), /WAITING_FOR_REVIEW/);
  assert.ok(calls.every((call) => call.method === "GET"));
});

test("fails on API errors and a missing app", async () => {
  const noApp = appStoreConnect(happyRoutes({ "GET /apps": none }));
  await assert.rejects(run(noApp.fetch), /has no app/);
  const broken = appStoreConnect(
    happyRoutes({ "PATCH /appInfos/info-1": { status: 409 } }),
  );
  await assert.rejects(
    run(broken.fetch),
    /Setting the categories failed with 409/,
  );
  const noInfo = appStoreConnect(
    happyRoutes({ "GET /apps/app-1/appInfos": none }),
  );
  await assert.rejects(run(noInfo.fetch), /no editable app info/);
});

test("reads review details from the environment", () => {
  assert.deepEqual(
    reviewDetailsFromEnv(
      {
        APP_REVIEW_USERNAME: "https://tandem-demo.example",
        APP_REVIEW_PASSWORD: "pw",
        APP_REVIEW_EMAIL: "review@example.com",
        APP_REVIEW_PHONE: "",
      },
      "Notes.",
    ),
    {
      notes: "Notes.",
      demoAccountName: "https://tandem-demo.example",
      demoAccountPassword: "pw",
      contactEmail: "review@example.com",
      demoAccountRequired: true,
    },
  );
  assert.equal(reviewDetailsFromEnv({}, "Notes.").demoAccountRequired, false);
});

test("reads the committed listing", async () => {
  const committed = await readListing("fastlane/metadata/ios", 2027);
  assert.equal(committed.copyright, "2027 Nischay Mamidi");
  assert.equal(committed.primaryCategory, "FINANCE");
  assert.ok(committed.locales["en-US"].info.name.length <= 30);
  assert.match(committed.reviewNotes, /sign-in details/);
});

test("sorts screenshots into display types by size", async () => {
  const directory = await mkdtemp(join(tmpdir(), "app-store-shots-"));
  try {
    await mkdir(join(directory, "en-US"));
    await writeFile(join(directory, "en-US", "02-b.png"), png(2064, 2752));
    await writeFile(join(directory, "en-US", "01-a.png"), png(2064, 2752));
    await writeFile(join(directory, "en-US", "watch.png"), png(422, 514));
    await writeFile(join(directory, "en-US", "notes.txt"), "skip");
    const sets = await readScreenshots(directory);
    assert.deepEqual(
      sets["en-US"].APP_IPAD_PRO_3GEN_129.map((file) => file.fileName),
      ["01-a.png", "02-b.png"],
    );
    assert.equal(sets["en-US"].APP_WATCH_ULTRA[0].checksum, md5(png(422, 514)));
    await writeFile(join(directory, "en-US", "odd.png"), png(100, 100));
    await assert.rejects(readScreenshots(directory), /100x100/);
    await rm(join(directory, "en-US", "odd.png"));
    for (let index = 0; index < 10; index += 1) {
      await writeFile(join(directory, "en-US", `w${index}.png`), png(422, 514));
    }
    await assert.rejects(readScreenshots(directory), /11 APP_WATCH_ULTRA/);
  } finally {
    await rm(directory, { recursive: true, force: true });
  }
});
