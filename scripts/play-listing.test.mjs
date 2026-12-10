import { readListing, uploadListings } from "./play-listing.mjs";
import { PACKAGE } from "./play-promote.mjs";
import assert from "node:assert/strict";
import { Buffer } from "node:buffer";
import { createHash, generateKeyPairSync } from "node:crypto";
import { mkdir, mkdtemp, rm, writeFile } from "node:fs/promises";
import { tmpdir } from "node:os";
import { join } from "node:path";
import test from "node:test";

const APP = `/androidpublisher/v3/applications/${PACKAGE}`;
const HOST = "https://androidpublisher.googleapis.com";
const TOKEN_URI = "https://oauth2.googleapis.com/token";
const account = {
  client_email: "ci@example.iam.gserviceaccount.com",
  private_key: generateKeyPairSync("rsa", {
    modulusLength: 2048,
  }).privateKey.export({ type: "pkcs8", format: "pem" }),
  token_uri: TOKEN_URI,
};

function sha256(content) {
  return createHash("sha256").update(content).digest("hex");
}

function play(routes) {
  const calls = [];
  const fetch = async (url, init) => {
    if (url === TOKEN_URI) {
      return {
        status: 200,
        text: async () => JSON.stringify({ access_token: "token" }),
      };
    }
    const upload = url.startsWith(`${HOST}/upload${APP}`);
    const path = decodeURIComponent(
      url.slice((upload ? `${HOST}/upload${APP}` : `${HOST}${APP}`).length),
    );
    calls.push({
      method: init.method,
      path,
      upload,
      type: init.headers["content-type"],
      body: init.body,
    });
    const reply = routes[`${init.method} ${path}`] ?? { status: 200, json: {} };
    return {
      status: reply.status,
      text: async () => (reply.json ? JSON.stringify(reply.json) : ""),
    };
  };
  return { calls, fetch };
}

const icon = Buffer.from("icon");
const shots = [Buffer.from("one"), Buffer.from("two")];
const text = {
  title: "Tandem",
  shortDescription: "Short",
  fullDescription: "Full",
};
const listings = {
  "en-US": { text, images: { icon: [icon], phoneScreenshots: shots } },
};
const base = "/edits/edit-1/listings/en-US";

function upToDate(overrides = {}) {
  return {
    "POST /edits": { status: 200, json: { id: "edit-1" } },
    [`GET ${base}`]: { status: 200, json: { language: "en-US", ...text } },
    [`GET ${base}/icon`]: {
      status: 200,
      json: { images: [{ id: "i", sha256: sha256(icon) }] },
    },
    [`GET ${base}/phoneScreenshots`]: {
      status: 200,
      json: { images: shots.map((shot) => ({ sha256: sha256(shot) })) },
    },
    ...overrides,
  };
}

function upload(fetch) {
  const logs = [];
  return uploadListings({
    listings,
    account,
    fetch,
    now: () => 1_000_000,
    log: (line) => logs.push(line),
  }).then(() => logs);
}

test("discards the edit when the listing is already on Google Play", async () => {
  const { calls, fetch } = play(upToDate());
  const logs = await upload(fetch);
  assert.deepEqual(calls.at(-1), {
    method: "DELETE",
    path: "/edits/edit-1",
    upload: false,
    type: undefined,
    body: undefined,
  });
  assert.ok(!calls.some((call) => call.method === "PUT" || call.upload));
  assert.match(logs.at(-1), /already up to date/);
});

test("updates changed text and replaces changed screenshots in order", async () => {
  const { calls, fetch } = play(
    upToDate({
      [`GET ${base}`]: { status: 404, json: { error: { message: "none" } } },
      [`GET ${base}/phoneScreenshots`]: {
        status: 200,
        json: { images: [{ sha256: sha256(shots[1]) }] },
      },
    }),
  );
  await upload(fetch);
  const put = calls.find((call) => call.method === "PUT");
  assert.equal(put.path, base);
  assert.deepEqual(JSON.parse(put.body), { language: "en-US", ...text });
  assert.ok(
    calls.some(
      (call) =>
        call.method === "DELETE" && call.path === `${base}/phoneScreenshots`,
    ),
  );
  const uploads = calls.filter((call) => call.upload);
  assert.deepEqual(
    uploads.map((call) => [call.path, call.type, call.body.toString()]),
    [
      [`${base}/phoneScreenshots?uploadType=media`, "image/png", "one"],
      [`${base}/phoneScreenshots?uploadType=media`, "image/png", "two"],
    ],
  );
  assert.ok(
    !calls.some(
      (call) => call.path === `${base}/icon` && call.method === "DELETE",
    ),
  );
  assert.equal(calls.at(-1).path, "/edits/edit-1:commit");
});

test("fails with Google's error when an upload is rejected", async () => {
  const { fetch } = play(
    upToDate({
      [`GET ${base}/icon`]: { status: 200, json: { images: [] } },
      [`POST ${base}/icon?uploadType=media`]: {
        status: 400,
        json: { error: { message: "Icon must be 512x512." } },
      },
    }),
  );
  await assert.rejects(
    upload(fetch),
    /failed with 400: Icon must be 512x512\./,
  );
});

test("reads text, single images and sorted screenshots", async () => {
  const dir = await mkdtemp(join(tmpdir(), "play-listing-"));
  try {
    await mkdir(join(dir, "images", "phoneScreenshots"), { recursive: true });
    await mkdir(join(dir, "images", "foldableScreenshots"), {
      recursive: true,
    });
    await writeFile(join(dir, "title.txt"), "Tandem\n");
    await writeFile(join(dir, "images", "icon.png"), "icon");
    for (const name of ["10_en-US.png", "2_en-US.png", "1_en-US.png"]) {
      await writeFile(join(dir, "images", "phoneScreenshots", name), name);
    }
    await writeFile(join(dir, "images", "foldableScreenshots", "1.png"), "f");
    const listing = await readListing(dir);
    assert.deepEqual(listing.text, { title: "Tandem" });
    assert.deepEqual(Object.keys(listing.images), ["icon", "phoneScreenshots"]);
    assert.deepEqual(listing.images.phoneScreenshots.map(String), [
      "1_en-US.png",
      "2_en-US.png",
      "10_en-US.png",
    ]);
  } finally {
    await rm(dir, { recursive: true, force: true });
  }
});
