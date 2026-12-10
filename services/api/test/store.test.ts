import {
  type ExtensionStore,
  InMemoryExtensionStore,
  PostgresExtensionStore,
  TOMBSTONE_RETENTION_DAYS,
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
    expect((await store.write("s", "c", first)).status).toBe("stored");
    expect((await store.write("s", "d", first)).status).toBe("quota_exceeded");
    expect(
      (
        await store.write("s", "a", {
          ...first,
          revision: 3,
          baseRevision: 2,
          ciphertext: "",
        })
      ).status,
    ).toBe("quota_exceeded");
    expect(
      (
        await store.write("s", "b", {
          ...first,
          revision: 2,
          baseRevision: 1,
          deleted: true,
          ciphertext: "A".repeat(40),
        })
      ).status,
    ).toBe("stored");
  });

  it("stores nothing for a deletion of a record it doesn't hold", async () => {
    const store = new InMemoryExtensionStore({ records: 1, bytes: 100 });
    const first = { ...record, revision: 1, baseRevision: null };
    expect(await store.write("s", "a", { ...first, deleted: true })).toEqual({
      status: "stored",
      seq: 0,
    });
    expect((await store.changes("s", 0, 10)).records).toEqual([]);
    expect((await store.write("s", "a", first)).status).toBe("stored");
  });

  it("keeps at most the record quota of deletions and prunes the oldest", async () => {
    const store = new InMemoryExtensionStore({ records: 2, bytes: 100 });
    const first = { ...record, revision: 1, baseRevision: null };
    const deletions: number[] = [];
    for (const id of ["a", "b", "c"]) {
      await store.write("s", id, first);
      const deleted = await store.write("s", id, {
        ...first,
        revision: 2,
        baseRevision: 1,
        deleted: true,
      });
      if (deleted.status === "stored") deletions.push(deleted.seq);
    }
    expect(
      (await store.changes("s", 0, 10)).records.map((it) => it.recordId),
    ).toEqual(["b", "c"]);
    expect(await store.changes("s", deletions[0]!, 10, "a")).toMatchObject({
      restored: true,
      pruned: true,
    });
    expect((await store.changes("s", deletions[1]!, 10, "b")).pruned).toBe(
      false,
    );
  });

  it("prunes old deletions and sends devices behind them back to a full download", async () => {
    let now = 0;
    const store = new InMemoryExtensionStore(undefined, () => now);
    const first = { ...record, revision: 1, baseRevision: null };
    const kept = await store.write("s", "live", first);
    await store.write("s", "gone", first);
    const deleted = await store.write("s", "gone", {
      ...first,
      revision: 2,
      baseRevision: 1,
      deleted: true,
    });
    await store.write("s", "back", first);
    await store.write("s", "back", {
      ...first,
      revision: 2,
      baseRevision: 1,
      deleted: true,
    });
    const revived = await store.write("s", "back", {
      ...first,
      revision: 3,
      baseRevision: 2,
    });
    now = TOMBSTONE_RETENTION_DAYS * 86_400_000;
    const recent = await store.write("s", "recent", first);
    await store.write("s", "recent", {
      ...first,
      revision: 2,
      baseRevision: 1,
      deleted: true,
    });
    expect((await store.changes("s", 0, 10)).records).toHaveLength(4);
    now += 1;
    await store.write("other", "x", first);
    await store.write("s", "touch", first);
    const page = await store.changes("s", 0, 10);
    expect(page.records.map((it) => it.recordId)).toEqual([
      "live",
      "back",
      "recent",
      "touch",
    ]);
    expect(page).toMatchObject({ restored: false, pruned: false });
    const seq = (it: Awaited<ReturnType<typeof store.write>>) =>
      it.status === "stored" ? it.seq : 0;
    expect(await store.changes("s", seq(kept), 10, "live")).toMatchObject({
      restored: true,
      pruned: true,
    });
    expect(await store.changes("s", seq(deleted), 10, "gone")).toMatchObject({
      restored: true,
      pruned: true,
    });
    expect(await store.changes("s", seq(revived), 10, "back")).toMatchObject({
      restored: false,
      pruned: false,
    });
    expect(await store.changes("s", seq(recent), 10, "recent")).toMatchObject({
      restored: false,
      pruned: false,
    });
    expect((await store.changes("other", 1, 10)).pruned).toBe(false);
  });
});
