import type { Access, BudgetAccess } from "../src/actual-access.js";
import { buildApp } from "../src/app.js";
import { localBuild } from "../src/config.js";
import { hashAll } from "../src/murmur.js";
import { type ExtensionStore, InMemoryExtensionStore } from "../src/store.js";
import { at, cellOf, message } from "./store-contract.js";
import type { FastifyRequest } from "fastify";
import { createHash } from "node:crypto";
import { describe, expect, it } from "vitest";

const budget = "9f1c2a6e-budget";
const sealed = (second: number, cell = "a") => ({
  ...message(second, cell, "c2VhbGVk"),
  iv: "AAECAwQFBgcICQoL",
});

function allow(answer: Access = "allowed"): BudgetAccess & { calls: string[] } {
  const calls: string[] = [];
  return {
    calls,
    async check(token, budgetId) {
      calls.push(`${token}:${budgetId}`);
      return answer;
    },
  };
}

async function app(
  store: ExtensionStore = new InMemoryExtensionStore(),
  access: BudgetAccess = allow(),
) {
  return buildApp({ store, access, actualServerUrl: "https://actual.example" });
}

const auth = { "x-actual-token": "token" };

describe("extension sync", () => {
  it("limits each session's request rate", async () => {
    const known = { ...allow(), isKnown: (token: string) => token !== "guess" };
    const server = await buildApp({
      store: new InMemoryExtensionStore(),
      access: known,
      actualServerUrl: "https://actual.example",
      requestsPerMinute: 2,
    });
    const get = (headers: Record<string, string> = {}) =>
      server.inject({
        method: "GET",
        url: "/extension/v1/budgets/b1/messages",
        headers,
      });
    expect((await get(auth)).statusCode).toBe(200);
    expect((await get(auth)).statusCode).toBe(200);
    const limited = await get(auth);
    expect(limited.statusCode).toBe(429);
    expect(limited.json()).toEqual({
      error: {
        code: "rate_limited",
        message: "Too many requests. Try again in a minute.",
      },
    });
    expect((await get({ "x-actual-token": "other" })).statusCode).toBe(200);
    expect((await get()).statusCode).toBe(401);
  });

  it("hashes session tokens before storing rate-limit keys", async () => {
    const secret = "actual-session-secret-token";
    const expectedKey = `t:${createHash("sha256").update(secret).digest("hex")}`;
    const server = await buildApp({
      store: new InMemoryExtensionStore(),
      access: { ...allow(), isKnown: (token) => token === secret },
      actualServerUrl: "https://actual.example",
      requestsPerMinute: 2,
    });
    expect(
      (
        await server.inject({
          method: "GET",
          url: "/extension/v1/budgets/b1/messages",
          headers: { "x-actual-token": secret },
        })
      ).statusCode,
    ).toBe(200);
    const inspectRateLimit = server.createRateLimit();
    const knownRate = await inspectRateLimit(
      {
        headers: { "x-actual-token": secret },
        ip: "127.0.0.1",
        routeOptions: {},
      } as unknown as FastifyRequest,
      { increment: false },
    );
    expect(knownRate.key).toBe(expectedKey);
    expect(knownRate.key).not.toContain(secret);
    expect(knownRate).toMatchObject({ isAllowed: false, remaining: 1 });

    const emptyRate = await inspectRateLimit(
      {
        headers: { "x-actual-token": "" },
        ip: "127.0.0.1",
        routeOptions: {},
      } as unknown as FastifyRequest,
      { increment: false },
    );
    expect(emptyRate.key).toBe("ip:127.0.0.1");
  });

  it("limits unverified tokens by client address", async () => {
    const access = allow("denied");
    const server = await buildApp({
      store: new InMemoryExtensionStore(),
      access,
      actualServerUrl: "https://actual.example",
      requestsPerMinute: 50,
      unverifiedRequestsPerMinute: 2,
      trustProxy: true,
    });
    const get = (token: string, ip: string) =>
      server.inject({
        method: "GET",
        url: "/extension/v1/budgets/b1/messages",
        headers: { "x-actual-token": token, "x-forwarded-for": ip },
      });
    expect((await get("a", "203.0.113.1")).statusCode).toBe(403);
    expect((await get("b", "203.0.113.1")).statusCode).toBe(403);
    expect((await get("c", "203.0.113.1")).statusCode).toBe(429);
    expect((await get("d", "203.0.113.2")).statusCode).toBe(403);
    expect(access.calls).toHaveLength(3);
    for (let i = 0; i < 3; i++) {
      for (const probe of ["live", "ready"]) {
        const health = await server.inject({
          url: `/extension/v1/health/${probe}`,
          headers: { "x-forwarded-for": "203.0.113.1" },
        });
        expect(health.statusCode).toBe(200);
      }
    }
  });

  it("reports health and capabilities", async () => {
    const server = await app();
    const live = await server.inject({ url: "/extension/v1/health/live" });
    expect(live.json()).toEqual({ status: "ok" });
    expect(live.headers).toMatchObject({
      "cache-control": "no-store",
      "x-content-type-options": "nosniff",
      "x-frame-options": "DENY",
      "referrer-policy": "no-referrer",
      "content-security-policy": "default-src 'none'; frame-ancestors 'none'",
    });
    expect(
      (await server.inject({ url: "/extension/v1/health/ready" })).json(),
    ).toEqual({ status: "ok" });
    const missing = await server.inject({ url: "/extension/v1/nope" });
    expect(missing.statusCode).toBe(404);
    expect(missing.json()).toEqual({
      error: { code: "not_found", message: "There's nothing at this address." },
    });
    expect(
      (await server.inject({ url: "/extension/v1/capabilities" })).json(),
    ).toEqual({
      apiVersion: 1,
      version: localBuild().version,
      commit: null,
      buildDate: null,
      features: ["planning-messages", "planning-key", "planning-key-reset"],
      budgetQuota: { messages: 500_000, bytes: 2_147_483_648 },
    });
    const released = await buildApp({
      store: new InMemoryExtensionStore(),
      access: allow(),
      actualServerUrl: "https://actual.example",
      build: {
        version: "2026.12.4",
        commit: "0123456789ab",
        buildDate: "2026-12-06",
      },
    });
    expect(
      (await released.inject({ url: "/extension/v1/capabilities" })).json(),
    ).toMatchObject({
      version: "2026.12.4",
      commit: "0123456789ab",
      buildDate: "2026-12-06",
    });
    const broken = await app({
      ...new InMemoryExtensionStore(),
      ping: async () => Promise.reject(new Error("down")),
    } as unknown as ExtensionStore);
    const ready = await broken.inject({ url: "/extension/v1/health/ready" });
    expect(ready.statusCode).toBe(503);
    expect(ready.json().error.code).toBe("storage_unavailable");
  });

  it("requires an Actual session that can open the budget", async () => {
    const unsigned = await (
      await app()
    ).inject({ url: `/extension/v1/budgets/${budget}/messages` });
    expect(unsigned.statusCode).toBe(401);
    const denied = await (
      await app(undefined, allow("denied"))
    ).inject({
      url: `/extension/v1/budgets/${budget}/messages`,
      headers: auth,
    });
    expect(denied.statusCode).toBe(403);
    expect(denied.json().error.code).toBe("budget_forbidden");
    const expired = await (
      await app(undefined, allow("unauthenticated"))
    ).inject({
      url: `/extension/v1/budgets/${budget}/messages`,
      headers: auth,
    });
    expect(expired.statusCode).toBe(401);
    expect(expired.json().error.code).toBe("sign_in_required");
    const down = await (
      await app(undefined, allow("unavailable"))
    ).inject({ url: `/extension/v1/budgets/${budget}/key`, headers: auth });
    expect(down.statusCode).toBe(503);
    for (const [method, url, payload] of [
      [
        "PUT",
        `/extension/v1/budgets/${budget}/key`,
        {
          keyId: "k",
          wrappedKey: "AA==",
          wrapSalt: "AA==",
          keyCheck: "AA==",
          expectedKeyId: null,
        },
      ],
      [
        "POST",
        `/extension/v1/budgets/${budget}/key/reset`,
        {
          keyId: "k",
          wrappedKey: "AA==",
          wrapSalt: "AA==",
          keyCheck: "AA==",
          expectedKeyId: null,
        },
      ],
      [
        "POST",
        `/extension/v1/budgets/${budget}/messages`,
        { messages: [sealed(1)] },
      ],
    ] as const) {
      expect(
        (
          await (
            await app(undefined, allow("denied"))
          ).inject({ method, url, payload, headers: auth })
        ).statusCode,
      ).toBe(403);
      expect(
        (await (await app()).inject({ method, url, payload })).statusCode,
      ).toBe(401);
    }
    expect(
      (
        await (
          await app()
        ).inject({
          url: "/extension/v1/budgets/bad%20id/messages",
          headers: auth,
        })
      ).statusCode,
    ).toBe(400);
  });

  it("stores sealed messages and pages them by sequence", async () => {
    const access = allow();
    const server = await app(new InMemoryExtensionStore(), access);
    const send = (messages: object[], budgetId = budget) =>
      server.inject({
        method: "POST",
        url: `/extension/v1/budgets/${budgetId}/messages`,
        payload: { messages },
        headers: auth,
      });
    const read = async (query: string) =>
      (
        await server.inject({
          url: `/extension/v1/budgets/${budget}/messages?${query}`,
          headers: auth,
        })
      ).json();
    expect((await send([sealed(1), sealed(2, "b")])).json()).toEqual({
      stored: 2,
      hash: hashAll([at(1), at(2)]),
    });
    expect((await send([sealed(1)])).json()).toEqual({
      stored: 0,
      hash: hashAll([at(1), at(2)]),
    });
    expect((await send([sealed(3)])).json().stored).toBe(1);
    expect(await read("limit=1")).toEqual({
      messages: [{ ...sealed(2, "b"), seq: 2 }],
      cursor: 2,
      hasMore: true,
      hash: hashAll([at(2), at(3)]),
    });
    expect(await read("after=2")).toMatchObject({
      messages: [{ cell: cellOf("a"), timestamp: at(3), seq: 3 }],
      cursor: 3,
      hasMore: false,
    });
    expect(await read("after=3")).toEqual({
      messages: [],
      cursor: 3,
      hasMore: false,
      hash: hashAll([at(2), at(3)]),
    });
    for (const invalid of [
      [],
      [{ ...sealed(4), iv: "not base64!" }],
      [{ ...sealed(4), ciphertext: "" }],
      [{ ...sealed(4), cell: "A".repeat(32) }],
      [{ ...sealed(4), timestamp: "2026-12-10T10:00:00.000Z" }],
      Array.from({ length: 501 }, (_, index) => sealed(index % 60, `${index}`)),
    ])
      expect((await send(invalid)).statusCode).toBe(400);
    expect((await read(`limit=501`)).error.code).toBe("FST_ERR_VALIDATION");
    expect(access.calls[0]).toBe(`token:${budget}`);
  });

  it("shares one wrapped planning key per budget", async () => {
    const server = await app();
    const url = `/extension/v1/budgets/${budget}/key`;
    const key = {
      keyId: "key-1",
      wrappedKey: "d3JhcHBlZA==",
      wrapSalt: "c2FsdA==",
      keyCheck: "Y2hlY2s=",
    };
    expect((await server.inject({ url, headers: auth })).statusCode).toBe(404);
    expect(
      (
        await server.inject({
          method: "PUT",
          url,
          headers: auth,
          payload: { ...key, expectedKeyId: null },
        })
      ).json(),
    ).toEqual({ status: "stored" });
    expect((await server.inject({ url, headers: auth })).json()).toEqual(key);
    const raced = await server.inject({
      method: "PUT",
      url,
      headers: auth,
      payload: { ...key, keyId: "key-2", expectedKeyId: null },
    });
    expect(raced.statusCode).toBe(409);
    expect(
      (
        await server.inject({
          method: "PUT",
          url,
          headers: auth,
          payload: { ...key, keyId: "key-2", expectedKeyId: "key-1" },
        })
      ).json(),
    ).toEqual({ status: "stored" });
    for (const invalid of [
      { ...key, expectedKeyId: "x".repeat(65) },
      { ...key, expectedKeyId: "" },
      { ...key, wrapSalt: "", expectedKeyId: "key-2" },
      { ...key, keyCheck: "A".repeat(68), expectedKeyId: "key-2" },
      { ...key, wrappedKey: "A".repeat(1028), expectedKeyId: "key-2" },
    ]) {
      const refused = await server.inject({
        method: "PUT",
        url,
        headers: auth,
        payload: invalid,
      });
      expect(refused.statusCode).toBe(400);
      expect(refused.json().error.code).toBeTypeOf("string");
    }
    for (const iv of ["", "A".repeat(68)]) {
      const refused = await server.inject({
        method: "POST",
        url: `/extension/v1/budgets/${budget}/messages`,
        headers: auth,
        payload: { messages: [{ ...sealed(1), iv }] },
      });
      expect(refused.statusCode).toBe(400);
    }
  });

  it("starts a budget's planning over only for its members", async () => {
    const store = new InMemoryExtensionStore();
    const key = {
      keyId: "key-1",
      wrappedKey: "d3JhcHBlZA==",
      wrapSalt: "c2FsdA==",
      keyCheck: "Y2hlY2s=",
    };
    const scope = `https://actual.example|${budget}`;
    await store.putKey(scope, key, null);
    await store.send(scope, [sealed(1)]);
    const url = `/extension/v1/budgets/${budget}/key/reset`;
    const payload = { ...key, keyId: "key-2", expectedKeyId: "key-1" };
    for (const [answer, status] of [
      ["denied", 403],
      ["unauthenticated", 401],
    ] as const) {
      const refused = await (
        await app(store, allow(answer))
      ).inject({ method: "POST", url, headers: auth, payload });
      expect(refused.statusCode).toBe(status);
    }
    expect(await store.key(scope)).toEqual(key);
    expect((await store.messages(scope, 0, 10)).messages).toHaveLength(1);
    const server = await app(store);
    const stale = await server.inject({
      method: "POST",
      url,
      headers: auth,
      payload: { ...payload, expectedKeyId: "key-0" },
    });
    expect(stale.statusCode).toBe(409);
    expect(stale.json()).toMatchObject({
      error: { code: "key_conflict" },
      currentKeyId: "key-1",
    });
    const reset = await server.inject({
      method: "POST",
      url,
      headers: auth,
      payload,
    });
    expect(reset.json()).toEqual({ status: "reset" });
    expect(await store.key(scope)).toEqual({ ...key, keyId: "key-2" });
    expect((await store.messages(scope, 0, 10)).messages).toEqual([]);
    const invalid = await server.inject({
      method: "POST",
      url,
      headers: auth,
      payload: { ...payload, wrapSalt: "" },
    });
    expect(invalid.statusCode).toBe(400);
  });

  it("hides unexpected storage failures from clients and logs them", async () => {
    class BrokenStore extends InMemoryExtensionStore {
      override async messages(): Promise<never> {
        throw new Error('relation "planning_messages" does not exist');
      }
    }
    const lines: string[] = [];
    const server = await buildApp({
      store: new BrokenStore(),
      access: allow(),
      actualServerUrl: "https://actual.example",
      logger: { stream: { write: (line: string) => lines.push(line) } },
    });
    const failed = await server.inject({
      url: `/extension/v1/budgets/${budget}/messages`,
      headers: auth,
    });
    expect(failed.statusCode).toBe(500);
    expect(failed.json()).toEqual({
      error: {
        code: "internal_error",
        message: "Something went wrong on the server.",
      },
    });
    expect(failed.body).not.toContain("planning_messages");
    expect(lines.join("")).toContain("planning_messages");

    class UpstreamFailureStore extends InMemoryExtensionStore {
      override async messages(): Promise<never> {
        throw Object.assign(new Error("upstream bad gateway"), {
          statusCode: 502,
        });
      }
    }
    const upstream = await app(new UpstreamFailureStore());
    const upstreamFailed = await upstream.inject({
      url: `/extension/v1/budgets/${budget}/messages`,
      headers: auth,
    });
    expect(upstreamFailed.statusCode).toBe(500);
    expect(upstreamFailed.json()).toEqual({
      error: {
        code: "internal_error",
        message: "Something went wrong on the server.",
      },
    });
    expect(upstreamFailed.body).not.toContain("upstream bad gateway");
  });

  it("wraps 4xx Fastify errors in the standard error envelope", async () => {
    const server = await app();
    const malformedJson = await server.inject({
      method: "POST",
      url: `/extension/v1/budgets/${budget}/messages`,
      payload: "{bad",
      headers: { ...auth, "content-type": "application/json" },
    });
    expect(malformedJson.statusCode).toBe(400);
    expect(malformedJson.json()).toEqual({
      error: {
        code: "FST_ERR_CTP_INVALID_JSON_BODY",
        message: expect.any(String),
      },
    });

    const unsupportedMedia = await server.inject({
      method: "POST",
      url: `/extension/v1/budgets/${budget}/messages`,
      payload: "<message/>",
      headers: { ...auth, "content-type": "application/xml" },
    });
    expect(unsupportedMedia.statusCode).toBe(415);
    expect(unsupportedMedia.json()).toEqual({
      error: {
        code: "FST_ERR_CTP_INVALID_MEDIA_TYPE",
        message: "Unsupported Media Type",
      },
    });

    class UncodedClientErrorStore extends InMemoryExtensionStore {
      override async messages(): Promise<never> {
        throw Object.assign(new Error("Invalid cursor"), { statusCode: 400 });
      }
    }
    const uncodedServer = await app(new UncodedClientErrorStore());
    const uncoded = await uncodedServer.inject({
      url: `/extension/v1/budgets/${budget}/messages`,
      headers: auth,
    });
    expect(uncoded.statusCode).toBe(400);
    expect(uncoded.json()).toEqual({
      error: {
        code: "bad_request",
        message: "Invalid cursor",
      },
    });
  });

  it("rejects cursors outside what storage can hold", async () => {
    const server = await app();
    const invalidQuery = await server.inject({
      url: `/extension/v1/budgets/${budget}/messages?after=99999999999999999999`,
      headers: auth,
    });
    expect(invalidQuery.statusCode).toBe(400);
    expect(invalidQuery.json()).toEqual({
      error: {
        code: "FST_ERR_VALIDATION",
        message: expect.any(String),
      },
    });
  });

  it("publishes an OpenAPI description", async () => {
    const server = await app();
    await server.ready();
    const document = server.swagger() as { paths: Record<string, unknown> };
    expect(Object.keys(document.paths)).toContain(
      "/extension/v1/budgets/{budgetId}/messages",
    );
    await new InMemoryExtensionStore().close();
  });

  it("checks the database at most once a second for readiness probes", async () => {
    let now = 0;
    let pings = 0;
    let up = true;
    const store = new InMemoryExtensionStore();
    store.ping = async () => {
      pings++;
      if (!up) throw new Error("down");
    };
    const server = await buildApp({
      store,
      access: allow(),
      actualServerUrl: "https://actual.example",
      now: () => now,
    });
    const probe = async () =>
      (await server.inject({ url: "/extension/v1/health/ready" })).statusCode;
    expect(await Promise.all([probe(), probe(), probe()])).toEqual([
      200, 200, 200,
    ]);
    expect(pings).toBe(1);
    up = false;
    now = 999;
    expect(await probe()).toBe(200);
    now = 1_000;
    expect(await probe()).toBe(503);
    expect(pings).toBe(2);
  });

  it("refuses sends past the budget's storage quota", async () => {
    const server = await app(
      new InMemoryExtensionStore({ messages: 1, bytes: 1_000 }),
    );
    const send = (messages: object[]) =>
      server.inject({
        method: "POST",
        url: `/extension/v1/budgets/${budget}/messages`,
        payload: { messages },
        headers: auth,
      });
    expect(
      (await server.inject({ url: "/extension/v1/capabilities" })).json()
        .budgetQuota,
    ).toEqual({ messages: 1, bytes: 1_000 });
    expect((await send([sealed(1)])).statusCode).toBe(200);
    const refused = await send([sealed(2, "b")]);
    expect(refused.statusCode).toBe(413);
    expect(refused.json().error.code).toBe("quota_exceeded");
    expect((await send([sealed(3)])).json().stored).toBe(1);
  });

  it("refuses key ids with characters storage can't hold", async () => {
    const server = await app();
    const refused = await server.inject({
      method: "PUT",
      url: `/extension/v1/budgets/${budget}/key`,
      headers: auth,
      payload: {
        keyId: "key\u0000",
        wrappedKey: "AA==",
        wrapSalt: "AA==",
        keyCheck: "AA==",
        expectedKeyId: "k\u0000",
      },
    });
    expect(refused.statusCode).toBe(400);
    expect(refused.json().error.code).toBe("FST_ERR_VALIDATION");
  });
});
