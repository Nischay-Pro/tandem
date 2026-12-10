import {
  PostgresExtensionStore,
  TOMBSTONE_RETENTION_DAYS,
  WRITES_KEPT_PER_RECORD,
} from "../src/store.js";
import pg from "pg";
import { afterAll, beforeAll, describe, expect, it } from "vitest";

const url = process.env.DATABASE_URL;
const record = {
  recordType: "planning.debt_terms",
  schemaVersion: 1,
  revision: 1,
  baseRevision: null,
  deleted: false,
  iv: "aXY=",
  ciphertext: "Yw==",
};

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

  it("keeps revisions linear and pages by sequence", async () => {
    await store.ping();
    const first = await store.write(scope, "r1", record);
    expect(first.status).toBe("stored");
    expect(await store.write(scope, "r1", record)).toMatchObject({
      status: "conflict",
      current: { revision: 1 },
    });
    expect(
      await store.write(scope, "r2", {
        ...record,
        revision: 3,
        baseRevision: 2,
      }),
    ).toEqual({ status: "conflict", current: undefined });
    await store.write(scope, "r1", {
      ...record,
      revision: 2,
      baseRevision: 1,
      deleted: true,
    });
    await store.write(scope, "r2", record);
    const page = await store.changes(scope, 0, 1);
    expect(page.hasMore).toBe(true);
    expect(page.records[0]).toMatchObject({
      recordId: "r1",
      revision: 2,
      deleted: true,
      iv: "aXY=",
      ciphertext: "Yw==",
    });
    const rest = await store.changes(scope, page.cursor, 10);
    expect(rest).toMatchObject({
      hasMore: false,
      records: [{ recordId: "r2" }],
    });
    expect(await store.changes(scope, rest.cursor, 10)).toEqual({
      records: [],
      cursor: rest.cursor,
      hasMore: false,
      restored: false,
      pruned: false,
    });
    expect((await store.changes(scope, rest.cursor, 1, "r2")).restored).toBe(
      false,
    );
    expect((await store.changes(scope, rest.cursor, 1, "r1")).restored).toBe(
      true,
    );
    expect((await store.changes(scope, rest.cursor + 99, 1)).restored).toBe(
      true,
    );
  });

  it("guards the wrapped key with the expected key id", async () => {
    const key = {
      keyId: "k1",
      wrappedKey: "dw==",
      wrapSalt: "cw==",
      keyCheck: "Yw==",
    };
    expect(await store.key(scope)).toBeUndefined();
    expect(await store.putKey(scope, key, null)).toBe(true);
    expect(await store.putKey(scope, { ...key, keyId: "k2" }, null)).toBe(
      false,
    );
    expect(await store.putKey(scope, { ...key, keyId: "k2" }, "k1")).toBe(true);
    expect(await store.key(scope)).toEqual({ ...key, keyId: "k2" });
  });

  it("lets only one of two simultaneous first writes win", async () => {
    const first = `race-${Date.now()}`;
    const results = await Promise.all([
      store.write(scope, first, record),
      store.write(scope, first, { ...record, ciphertext: "ZA==" }),
    ]);
    expect(results.map((it) => it.status).sort()).toEqual([
      "conflict",
      "stored",
    ]);
    const keyScope = `${scope}|race`;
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

  it("keeps only a record's recent writes as anchors", async () => {
    const seqs: number[] = [];
    for (let revision = 1; revision <= WRITES_KEPT_PER_RECORD + 1; revision++) {
      const written = await store.write(scope, "busy", {
        ...record,
        revision,
        baseRevision: revision === 1 ? null : revision - 1,
      });
      if (written.status === "stored") seqs.push(written.seq);
    }
    expect(seqs).toHaveLength(WRITES_KEPT_PER_RECORD + 1);
    expect((await store.changes(scope, seqs[0]!, 1, "busy")).restored).toBe(
      true,
    );
    expect((await store.changes(scope, seqs[1]!, 1, "busy")).restored).toBe(
      false,
    );
  }, 60_000);

  it("keeps each budget within its quota", async () => {
    const limited = new PostgresExtensionStore(
      new pg.Pool({ connectionString: url }),
      { records: 1, bytes: 1_000 },
    );
    const quotaScope = `${scope}|quota`;
    expect((await limited.write(quotaScope, "a", record)).status).toBe(
      "stored",
    );
    expect((await limited.write(quotaScope, "b", record)).status).toBe(
      "quota_exceeded",
    );
    expect(
      (
        await limited.write(quotaScope, "a", {
          ...record,
          revision: 2,
          baseRevision: 1,
          ciphertext: "A".repeat(2_000),
        })
      ).status,
    ).toBe("quota_exceeded");
    expect(
      (
        await limited.write(quotaScope, "a", {
          ...record,
          revision: 2,
          baseRevision: 1,
        })
      ).status,
    ).toBe("stored");
    expect(
      (
        await limited.write(quotaScope, "a", {
          ...record,
          revision: 3,
          baseRevision: 2,
          deleted: true,
          ciphertext: "A".repeat(2_000),
        })
      ).status,
    ).toBe("stored");
    expect((await limited.write(quotaScope, "b", record)).status).toBe(
      "stored",
    );
    expect(
      (
        await limited.write(quotaScope, "a", {
          ...record,
          revision: 4,
          baseRevision: 3,
        })
      ).status,
    ).toBe("quota_exceeded");
    await limited.close();
  });

  it("prunes old deletions and sends devices behind them back to a full download", async () => {
    const pool = new pg.Pool({ connectionString: url });
    const pruneScope = `${scope}|prune`;
    const seq = (it: Awaited<ReturnType<typeof store.write>>) =>
      it.status === "stored" ? it.seq : 0;
    const kept = seq(await store.write(pruneScope, "live", record));
    await store.write(pruneScope, "gone", record);
    const deleted = seq(
      await store.write(pruneScope, "gone", {
        ...record,
        revision: 2,
        baseRevision: 1,
        deleted: true,
      }),
    );
    await store.write(pruneScope, "recent", record);
    const recent = seq(
      await store.write(pruneScope, "recent", {
        ...record,
        revision: 2,
        baseRevision: 1,
        deleted: true,
      }),
    );
    await pool.query(
      `UPDATE planning_records SET updated_at = now() - make_interval(days => $2 + 1)
       WHERE scope = $1 AND record_id IN ('gone', 'live')`,
      [pruneScope, TOMBSTONE_RETENTION_DAYS],
    );
    expect((await store.changes(pruneScope, kept, 10, "live")).pruned).toBe(
      false,
    );
    const touched = seq(await store.write(pruneScope, "touch", record));
    expect(
      (await store.changes(pruneScope, 0, 10)).records.map((it) => it.recordId),
    ).toEqual(["live", "recent", "touch"]);
    const anchors = await pool.query(
      "SELECT 1 FROM planning_writes WHERE scope = $1 AND record_id = 'gone'",
      [pruneScope],
    );
    expect(anchors.rows).toHaveLength(0);
    expect(await store.changes(pruneScope, kept, 10, "live")).toMatchObject({
      restored: true,
      pruned: true,
    });
    expect(await store.changes(pruneScope, deleted, 10, "gone")).toMatchObject({
      restored: true,
      pruned: true,
    });
    expect(await store.changes(pruneScope, recent, 10, "recent")).toMatchObject(
      { restored: false, pruned: false },
    );
    expect(await store.changes(pruneScope, touched, 10, "touch")).toMatchObject(
      { restored: false, pruned: false },
    );
    await pool.end();
  });

  it("stores nothing for a deletion of a record it doesn't hold", async () => {
    const absentScope = `${scope}|absent`;
    expect(
      await store.write(absentScope, "a", { ...record, deleted: true }),
    ).toEqual({ status: "stored", seq: 0 });
    expect((await store.changes(absentScope, 0, 10)).records).toEqual([]);
    expect((await store.write(absentScope, "a", record)).status).toBe("stored");
  });

  it("keeps at most the record quota of deletions and prunes the oldest", async () => {
    const limited = new PostgresExtensionStore(
      new pg.Pool({ connectionString: url }),
      { records: 2, bytes: 1_000 },
    );
    const capScope = `${scope}|cap`;
    const deletions: number[] = [];
    for (const id of ["a", "b", "c"]) {
      await limited.write(capScope, id, record);
      const deleted = await limited.write(capScope, id, {
        ...record,
        revision: 2,
        baseRevision: 1,
        deleted: true,
      });
      if (deleted.status === "stored") deletions.push(deleted.seq);
    }
    expect(
      (await limited.changes(capScope, 0, 10)).records.map((it) => it.recordId),
    ).toEqual(["b", "c"]);
    expect(
      await limited.changes(capScope, deletions[0]!, 10, "a"),
    ).toMatchObject({ restored: true, pruned: true });
    expect(
      (await limited.changes(capScope, deletions[1]!, 10, "b")).pruned,
    ).toBe(false);
    await limited.close();
  });

  it("rolls back a failed write", async () => {
    await expect(
      store.write(scope, "r9", { ...record, schemaVersion: Number.NaN }),
    ).rejects.toThrow();
    expect(
      (await store.changes(scope, 0, 50)).records.some(
        (r) => r.recordId === "r9",
      ),
    ).toBe(false);
  });
});
