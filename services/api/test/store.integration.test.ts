import { hashAll } from "../src/murmur.js";
import { PostgresExtensionStore } from "../src/store.js";
import {
  at,
  dropsMessagesWithTheKeyThatSealedThem,
  keepsEachBudgetWithinItsQuota,
  keepsTheNewestMessagePerCell,
  message,
  resetsTheKeyAndDropsEveryMessage,
} from "./store-contract.js";
import pg from "pg";
import { afterAll, beforeAll, describe, expect, it } from "vitest";

const url = process.env.DATABASE_URL;

describe.skipIf(!url)("Postgres extension store", () => {
  let store: PostgresExtensionStore;
  const scope = `test|${Date.now()}`;

  beforeAll(async () => {
    store = new PostgresExtensionStore(new pg.Pool({ connectionString: url }));
    await store.ensureSchema();
    await store.ensureSchema();
  });

  afterAll(async () => {
    await store.close();
  });

  it("keeps the newest message for each cell and pages by sequence", async () => {
    await store.ping();
    await keepsTheNewestMessagePerCell(store, `${scope}|cells`);
  });

  it("drops messages with the key that sealed them", async () => {
    await dropsMessagesWithTheKeyThatSealedThem(store, `${scope}|keys`);
  });

  it("resets the key and drops every message", async () => {
    await resetsTheKeyAndDropsEveryMessage(store, `${scope}|reset`);
  });

  it("keeps each budget within its quota", async () => {
    const limited = new PostgresExtensionStore(
      new pg.Pool({ connectionString: url }),
      { messages: 2, bytes: 20 },
    );
    await keepsEachBudgetWithinItsQuota(limited, `${scope}|quota`);
    await limited.close();
  });

  it("stores each cell once when two devices send at the same time", async () => {
    const raced = `${scope}|race`;
    const results = await Promise.all([
      store.send(raced, [message(1, "a"), message(2, "b")]),
      store.send(raced, [message(3, "a"), message(2, "b")]),
      store.send(raced, [message(1, "a")]),
    ]);
    expect(results.every((it) => it.status === "stored")).toBe(true);
    const page = await store.messages(raced, 0, 10);
    expect(page.messages.map((it) => it.timestamp).sort()).toEqual([
      at(2),
      at(3),
    ]);
    expect(page.hash).toBe(hashAll([at(2), at(3)]));
    const seqs = page.messages.map((it) => it.seq);
    expect([...seqs].sort((a, b) => a - b)).toEqual(seqs);
    const keyScope = `${scope}|key-race`;
    const key = {
      keyId: "a",
      wrappedKey: "dw==",
      wrapSalt: "cw==",
      keyCheck: "Yw==",
    };
    const keys = await Promise.all([
      store.putKey(keyScope, key, null),
      store.putKey(keyScope, { ...key, keyId: "b" }, null),
    ]);
    expect(keys.filter(Boolean)).toHaveLength(1);
  });

  it("remembers the first Actual server it was bound to", async () => {
    const bound = await store.bindServer(`https://${scope}.example`);
    expect(await store.bindServer("https://other.example")).toBe(bound);
  });

  it("rolls back a failed send", async () => {
    const failed = `${scope}|failed`;
    await expect(
      store.send(failed, [{ ...message(1, "a"), iv: "\u0000" }]),
    ).rejects.toThrow();
    expect(await store.messages(failed, 0, 10)).toMatchObject({
      messages: [],
      hash: 0,
    });
  });
});
