import { hashAll, murmur } from "../src/murmur.js";
import {
  InMemoryExtensionStore,
  PostgresExtensionStore,
} from "../src/store.js";
import {
  at,
  dropsMessagesWithTheKeyThatSealedThem,
  keepsEachBudgetWithinItsQuota,
  keepsTheNewestMessagePerCell,
  resetsTheKeyAndDropsEveryMessage,
} from "./store-contract.js";
import { describe, expect, it, vi } from "vitest";

describe("extension store", () => {
  it("hashes timestamps as the devices do", () => {
    expect(murmur("")).toBe(0);
    expect(murmur("a")).toBe(1009084850);
    expect(murmur("ab")).toBe(-1681926305);
    expect(murmur("abc")).toBe(-1277324294);
    expect(murmur("hello")).toBe(613153351);
    expect(murmur("The quick brown fox jumps over the lazy dog")).toBe(
      776992547,
    );
    expect(murmur("š")).toBe(murmur("a"));
    expect(murmur(at(0))).toBe(1739458872);
    expect(hashAll([at(0)])).toBe(murmur(at(0)));
    expect(hashAll([at(0), at(1), at(0)])).toBe(murmur(at(1)));
  });

  it("keeps the newest message for each cell", async () => {
    await keepsTheNewestMessagePerCell(new InMemoryExtensionStore(), "s");
  });

  it("drops messages with the key that sealed them", async () => {
    await dropsMessagesWithTheKeyThatSealedThem(
      new InMemoryExtensionStore(),
      "s",
    );
  });

  it("resets the key and drops every message", async () => {
    await resetsTheKeyAndDropsEveryMessage(new InMemoryExtensionStore(), "s");
  });

  it("keeps each budget within its quota", async () => {
    await keepsEachBudgetWithinItsQuota(
      new InMemoryExtensionStore({ messages: 2, bytes: 20 }),
      "s",
    );
  });

  it("caps a messages page by byte budget while always returning at least one message", async () => {
    const store = new InMemoryExtensionStore(undefined, 10);
    await store.send("s", [
      { cell: "a", timestamp: at(0), iv: "1234", ciphertext: "12345678" },
      { cell: "b", timestamp: at(1), iv: "1234", ciphertext: "1234" },
    ]);
    const first = await store.messages("s", 0, 10);
    expect(first.messages).toHaveLength(1);
    expect(first.messages[0]!.cell).toBe("a");
    expect(first.hasMore).toBe(true);
    const second = await store.messages("s", first.cursor, 10);
    expect(second.messages).toHaveLength(1);
    expect(second.messages[0]!.cell).toBe("b");
    expect(second.hasMore).toBe(false);
  });

  it("discards a connection whose rollback failed and keeps the original error", async () => {
    const release = vi.fn();
    const client = {
      query: vi.fn(async (sql: string) => {
        if (sql === "ROLLBACK") throw new Error("connection lost");
        if (sql.startsWith("SELECT pg_advisory"))
          throw new Error("write failed");
        return { rows: [] };
      }),
      release,
    };
    const store = new PostgresExtensionStore({
      connect: async () => client,
    } as never);
    await expect(
      store.putKey(
        "s",
        { keyId: "k", wrappedKey: "dw==", wrapSalt: "cw==", keyCheck: "Yw==" },
        null,
      ),
    ).rejects.toThrow("write failed");
    expect(release).toHaveBeenCalledWith(true);
  });
});
