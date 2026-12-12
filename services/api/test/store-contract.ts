import { hashAll } from "../src/murmur.js";
import type { ExtensionStore, SealedMessage } from "../src/store.js";
import { expect } from "vitest";

export const at = (second: number, node = "0123456789abcdef") =>
  `2026-12-10T10:00:${String(second).padStart(2, "0")}.000Z-0000-${node}`;

export const cellOf = (name: string) => name.padEnd(32, "0");

export const message = (
  second: number,
  cell: string,
  ciphertext = "Yw==",
): SealedMessage => ({
  timestamp: at(second),
  cell: cellOf(cell),
  iv: "aXY=",
  ciphertext,
});

/** Runs the same expectations against any store, so the Postgres one is held to what the in-memory one does. */
export async function keepsTheNewestMessagePerCell(
  store: ExtensionStore,
  scope: string,
) {
  expect(await store.messages(scope, 0, 10)).toEqual({
    messages: [],
    cursor: 0,
    hasMore: false,
    hash: 0,
  });
  const first = await store.send(scope, [message(2, "a"), message(1, "b")]);
  expect(first).toEqual({
    status: "stored",
    stored: 2,
    hash: hashAll([at(1), at(2)]),
  });
  const page = await store.messages(scope, 0, 1);
  expect(page.hasMore).toBe(true);
  expect(page.messages).toEqual([{ ...message(1, "b"), seq: page.cursor }]);
  const rest = await store.messages(scope, page.cursor, 10);
  expect(rest.messages.map((it) => it.cell)).toEqual([cellOf("a")]);
  expect(rest.hasMore).toBe(false);
  expect(rest.hash).toBe(hashAll([at(1), at(2)]));

  expect(
    await store.send(scope, [
      message(2, "a"),
      message(1, "a", "b2xk"),
      message(2, "c"),
    ]),
  ).toMatchObject({ stored: 0, hash: hashAll([at(1), at(2)]) });

  const replaced = await store.send(scope, [
    message(3, "a", "bmV3"),
    message(4, "a", "bmV3ZXI="),
    message(5, "d"),
    message(5, "e"),
  ]);
  expect(replaced).toEqual({
    status: "stored",
    stored: 2,
    hash: hashAll([at(1), at(4), at(5)]),
  });
  const after = await store.messages(scope, rest.cursor, 10);
  expect(after.messages.map((it) => [it.cell, it.ciphertext])).toEqual([
    [cellOf("a"), "bmV3ZXI="],
    [cellOf("d"), "Yw=="],
  ]);
  const all = await store.messages(scope, 0, 10);
  expect(all.messages.map((it) => it.timestamp)).toEqual([at(1), at(4), at(5)]);
  expect(all.hash).toBe(hashAll([at(1), at(4), at(5)]));
  expect((await store.messages(`${scope}|other`, 0, 10)).messages).toEqual([]);
}

/** A new key drops what the old one sealed; the same key shared again keeps it. */
export async function dropsMessagesWithTheKeyThatSealedThem(
  store: ExtensionStore,
  scope: string,
) {
  const key = {
    keyId: "k1",
    wrappedKey: "dw==",
    wrapSalt: "cw==",
    keyCheck: "Yw==",
  };
  expect(await store.key(scope)).toBeUndefined();
  expect(await store.putKey(scope, key, null)).toBe(true);
  await store.send(scope, [message(1, "a")]);
  expect(await store.putKey(scope, { ...key, keyId: "k2" }, null)).toBe(false);
  expect(await store.putKey(scope, { ...key, wrapSalt: "c2E=" }, "k1")).toBe(
    true,
  );
  expect((await store.messages(scope, 0, 10)).messages).toHaveLength(1);
  expect(await store.putKey(scope, { ...key, keyId: "k2" }, "k1")).toBe(true);
  expect(await store.key(scope)).toEqual({ ...key, keyId: "k2" });
  expect(await store.messages(scope, 0, 10)).toMatchObject({
    messages: [],
    hash: 0,
  });
}

/** Starting over needs the current key id, swaps the key and drops every message, even under the same key id. */
export async function resetsTheKeyAndDropsEveryMessage(
  store: ExtensionStore,
  scope: string,
) {
  const key = {
    keyId: "k1",
    wrappedKey: "dw==",
    wrapSalt: "cw==",
    keyCheck: "Yw==",
  };
  expect(await store.resetKey(scope, key, null)).toEqual({
    done: true,
    currentKeyId: null,
  });
  await store.send(scope, [message(1, "a")]);
  expect(await store.resetKey(scope, { ...key, keyId: "k2" }, null)).toEqual({
    done: false,
    currentKeyId: "k1",
  });
  expect(await store.resetKey(scope, { ...key, keyId: "k2" }, "k3")).toEqual({
    done: false,
    currentKeyId: "k1",
  });
  expect((await store.messages(scope, 0, 10)).messages).toHaveLength(1);
  expect(
    (await store.resetKey(scope, { ...key, wrapSalt: "c2E=" }, "k1")).done,
  ).toBe(true);
  expect(await store.key(scope)).toEqual({ ...key, wrapSalt: "c2E=" });
  expect(await store.messages(scope, 0, 10)).toMatchObject({
    messages: [],
    hash: 0,
  });
  await store.send(scope, [message(2, "b")]);
  expect(
    (await store.resetKey(scope, { ...key, keyId: "k2" }, "k1")).done,
  ).toBe(true);
  expect(await store.key(scope)).toEqual({ ...key, keyId: "k2" });
  expect((await store.messages(scope, 0, 10)).messages).toEqual([]);
}

/** Growth past either limit is refused whole; replacing a cell's message with a smaller one always passes. */
export async function keepsEachBudgetWithinItsQuota(
  store: ExtensionStore,
  scope: string,
) {
  expect(store.quota).toEqual({ messages: 2, bytes: 20 });
  expect(
    (await store.send(scope, [message(1, "a"), message(2, "b")])).status,
  ).toBe("stored");
  expect(await store.send(scope, [message(3, "c")])).toEqual({
    status: "quota_exceeded",
  });
  expect(
    await store.send(scope, [message(3, "a", "YWJjZGVmZ2hpams=")]),
  ).toEqual({ status: "quota_exceeded" });
  expect(await store.send(scope, [message(4, "a", "")])).toMatchObject({
    status: "stored",
    stored: 1,
  });
  expect(
    await store.send(scope, [message(5, "b", "YWJjZGVmZ2g=")]),
  ).toMatchObject({ status: "stored", stored: 1 });
  expect((await store.messages(scope, 0, 10)).messages).toHaveLength(2);
}
