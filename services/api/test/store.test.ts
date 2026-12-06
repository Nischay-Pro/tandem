import {
  type ExtensionStore,
  InMemoryExtensionStore,
  PostgresExtensionStore,
  WRITES_KEPT_PER_RECORD,
} from "../src/store.js";
import { describe, expect, it, vi } from "vitest";

const record = {
  recordType: "planning.debt_terms",
  schemaVersion: 1,
  deleted: false,
  iv: "aXY=",
  ciphertext: "Yw==",
};

describe("extension store", () => {
  it("keeps only a record's recent writes as anchors", async () => {
    const store = new InMemoryExtensionStore();
    await store.write("s", "other", {
      ...record,
      revision: 1,
      baseRevision: null,
    });
    const seqs: number[] = [];
    for (let revision = 1; revision <= WRITES_KEPT_PER_RECORD + 1; revision++) {
      const written = await store.write("s", "r", {
        ...record,
        revision,
        baseRevision: revision === 1 ? null : revision - 1,
      });
      if (written.status === "stored") seqs.push(written.seq);
    }
    expect((await store.changes("s", 1, 1, "other")).restored).toBe(false);
    expect((await store.changes("s", seqs[0]!, 1, "r")).restored).toBe(true);
    expect((await store.changes("s", seqs[1]!, 1, "r")).restored).toBe(false);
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

  it("keeps each budget within its record and byte quota", async () => {
    const store: ExtensionStore = new InMemoryExtensionStore({
      records: 2,
      bytes: 20,
    });
    const first = { ...record, revision: 1, baseRevision: null };
    expect((await store.write("s", "a", first)).status).toBe("stored");
    expect(
      (await store.write("s", "big", { ...first, ciphertext: "A".repeat(16) }))
        .status,
    ).toBe("quota_exceeded");
    expect((await store.write("s", "b", first)).status).toBe("stored");
    expect((await store.write("s", "c", first)).status).toBe("quota_exceeded");
    expect((await store.write("other", "c", first)).status).toBe("stored");
    expect(
      (
        await store.write("s", "a", {
          ...first,
          revision: 2,
          baseRevision: 1,
          ciphertext: "A".repeat(16),
        })
      ).status,
    ).toBe("quota_exceeded");
    expect(
      (
        await store.write("s", "a", {
          ...first,
          revision: 2,
          baseRevision: 1,
          deleted: true,
          ciphertext: "",
        })
      ).status,
    ).toBe("stored");
  });
});
