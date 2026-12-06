import { ActualBudgetAccess } from "../src/actual-access.js";
import { describe, expect, it } from "vitest";

const stream = (text: string) => new Response(text).body;

function fakeFetch(
  responses: Array<{ ok: boolean; status: number; body?: unknown } | Error>,
) {
  const urls: string[] = [];
  const fetcher = async (
    url: string,
    init: { headers: Record<string, string>; redirect: string },
  ) => {
    urls.push(`${url} ${init.headers["x-actual-token"]}`);
    expect(init.redirect).toBe("error");
    const next = responses.shift()!;
    if (next instanceof Error) throw next;
    return {
      ok: next.ok,
      status: next.status,
      body: stream(next.body === "bad" ? "{bad" : JSON.stringify(next.body)),
    };
  };
  return { urls, fetcher };
}

describe("Actual budget access", () => {
  it("allows only budgets the session lists and caches the answer", async () => {
    let now = 0;
    const { urls, fetcher } = fakeFetch([
      {
        ok: true,
        status: 200,
        body: {
          data: [
            { groupId: "a" },
            { groupId: "gone", deleted: 1 },
            { name: "no group" },
          ],
        },
      },
      { ok: true, status: 200, body: { data: [] } },
    ]);
    const access = new ActualBudgetAccess(
      "https://actual.example",
      fetcher,
      () => now,
    );
    expect(await access.check("t", "a")).toBe("allowed");
    expect(await access.check("t", "gone")).toBe("denied");
    expect(await access.check("t", "a")).toBe("allowed");
    expect(urls).toEqual(["https://actual.example/sync/list-user-files t"]);
    now = 61_000;
    expect(await access.check("t", "a")).toBe("denied");
  });

  it("treats rejected sessions as signed out and outages as unavailable", async () => {
    const { fetcher } = fakeFetch([
      { ok: false, status: 401 },
      { ok: false, status: 403 },
      { ok: false, status: 500 },
      new Error("offline"),
      { ok: true, status: 200, body: "bad" },
      { ok: true, status: 200, body: { status: "ok" } },
    ]);
    const access = new ActualBudgetAccess("https://actual.example", fetcher);
    expect(await access.check("1", "a")).toBe("unauthenticated");
    expect(await access.check("2", "a")).toBe("unauthenticated");
    expect(await access.check("3", "a")).toBe("unavailable");
    expect(await access.check("4", "a")).toBe("unavailable");
    expect(await access.check("5", "a")).toBe("unavailable");
    expect(await access.check("6", "a")).toBe("unavailable");
    for (const unsafe of ["", "a b", "tok\u00e9n", "line\nbreak"]) {
      expect(await access.check(unsafe, "a")).toBe("unauthenticated");
    }
    expect(new ActualBudgetAccess("https://actual.example")).toBeInstanceOf(
      ActualBudgetAccess,
    );
  });

  it("remembers rejected tokens briefly and knows accepted ones", async () => {
    let now = 0;
    const { urls, fetcher } = fakeFetch([
      { ok: false, status: 401 },
      { ok: true, status: 200, body: { data: [{ groupId: "a" }] } },
      { ok: true, status: 200, body: { data: [{ groupId: "a" }] } },
    ]);
    const access = new ActualBudgetAccess(
      "https://actual.example",
      fetcher,
      () => now,
    );
    expect(await access.check("bad", "a")).toBe("unauthenticated");
    expect(await access.check("bad", "a")).toBe("unauthenticated");
    expect(access.isKnown("bad")).toBe(false);
    expect(urls).toHaveLength(1);
    now = 11_000;
    expect(await access.check("bad", "a")).toBe("allowed");
    expect(access.isKnown("bad")).toBe(true);
    expect(access.isKnown("never")).toBe(false);
    now = 80_000;
    expect(access.isKnown("bad")).toBe(false);
    expect(await access.check("bad", "a")).toBe("allowed");
  });

  it("keeps rejected tokens from crowding out accepted sessions", async () => {
    const fetcher = async (
      _url: string,
      init: { headers: Record<string, string> },
    ) => {
      const token = init.headers["x-actual-token"]!;
      return token.startsWith("ok")
        ? {
            ok: true,
            status: 200,
            body: stream(JSON.stringify({ data: [{ groupId: "a" }] })),
          }
        : { ok: false, status: 401, body: null };
    };
    const access = new ActualBudgetAccess("https://actual.example", fetcher);
    const sizes = () => {
      const maps = access as unknown as {
        cache: Map<string, unknown>;
        rejected: Map<string, unknown>;
      };
      return [maps.cache.size, maps.rejected.size];
    };
    expect(await access.check("ok-valid", "a")).toBe("allowed");
    for (let i = 0; i < 2_000; i++) await access.check(`guess${i}`, "a");
    expect(sizes()).toEqual([1, 1_000]);
    expect(access.isKnown("ok-valid")).toBe(true);
    for (let i = 0; i < 10_000; i++) await access.check(`ok${i}`, "a");
    expect(sizes()).toEqual([10_000, 1_000]);
    expect(access.isKnown("ok-valid")).toBe(false);
    expect(access.isKnown("ok9999")).toBe(true);
  });

  it("rechecks a budget missing from the cached list", async () => {
    let now = 0;
    const { urls, fetcher } = fakeFetch([
      { ok: true, status: 200, body: { data: [{ groupId: "a" }] } },
      {
        ok: true,
        status: 200,
        body: { data: [{ groupId: "a" }, { groupId: "new" }] },
      },
      { ok: false, status: 502 },
    ]);
    const access = new ActualBudgetAccess(
      "https://actual.example",
      fetcher,
      () => now,
    );
    expect(await access.check("t", "a")).toBe("allowed");
    expect(await access.check("t", "new")).toBe("denied");
    expect(urls).toHaveLength(1);
    now = 2_000;
    expect(await access.check("t", "new")).toBe("allowed");
    expect(urls).toHaveLength(2);
    now = 4_000;
    expect(await access.check("t", "other")).toBe("unavailable");
    expect(await access.check("t", "a")).toBe("allowed");
  });

  it("forgets an accepted token after fifteen seconds", async () => {
    let now = 0;
    const { fetcher } = fakeFetch([
      { ok: true, status: 200, body: { data: [{ groupId: "a" }] } },
      { ok: false, status: 401 },
    ]);
    const access = new ActualBudgetAccess(
      "https://actual.example",
      fetcher,
      () => now,
    );
    expect(await access.check("t", "a")).toBe("allowed");
    now = 14_999;
    expect(await access.check("t", "a")).toBe("allowed");
    now = 15_000;
    expect(await access.check("t", "a")).toBe("unauthenticated");
    expect(access.isKnown("t")).toBe(false);
  });

  it("shares one Actual lookup between concurrent checks", async () => {
    const { urls, fetcher } = fakeFetch([
      { ok: true, status: 200, body: { data: [{ groupId: "a" }] } },
    ]);
    const access = new ActualBudgetAccess("https://actual.example", fetcher);
    expect(
      await Promise.all([access.check("t", "a"), access.check("t", "b")]),
    ).toEqual(["allowed", "denied"]);
    expect(urls).toHaveLength(1);
  });

  it("refuses empty or oversized budget lists", async () => {
    const huge = JSON.stringify({
      data: [{ groupId: "a", name: "x".repeat(3 * 1024 * 1024) }],
    });
    const responses = [stream(huge), null];
    const access = new ActualBudgetAccess(
      "https://actual.example",
      async () => ({ ok: true, status: 200, body: responses.shift()! }),
    );
    expect(await access.check("big", "a")).toBe("unavailable");
    expect(await access.check("empty", "a")).toBe("unavailable");
  });

  it("answers from the lookup even when the cache has no room for it", async () => {
    const { fetcher } = fakeFetch([
      { ok: true, status: 200, body: { data: [{ groupId: "a" }] } },
    ]);
    const access = new ActualBudgetAccess("https://actual.example", fetcher);
    const cache = (access as unknown as { cache: Map<string, unknown> }).cache;
    cache.set = () => cache;
    expect(await access.check("t", "a")).toBe("allowed");
    expect(access.isKnown("t")).toBe(false);
  });
});
