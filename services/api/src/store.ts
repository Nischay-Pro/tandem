import type { Pool, PoolClient } from "pg";

/** A planning record exactly as the device sealed it; the service never sees its contents. */
export interface SealedRecord {
  recordId: string;
  recordType: string;
  schemaVersion: number;
  revision: number;
  deleted: boolean;
  iv: string;
  ciphertext: string;
  seq: number;
}

export interface RecordWrite {
  recordType: string;
  schemaVersion: number;
  revision: number;
  baseRevision: number | null;
  deleted: boolean;
  iv: string;
  ciphertext: string;
}

export type WriteResult =
  | { status: "stored"; seq: number }
  | { status: "conflict"; current: SealedRecord | undefined }
  | { status: "quota_exceeded" };

/** How much one budget may store, so one member can't fill the server's disk. */
export interface StorageQuota {
  records: number;
  bytes: number;
}

/** Room for 1 GiB of receipt photos, which take about 1.8 times their size once sealed and encoded, plus other planning data. */
export const DEFAULT_QUOTA: StorageQuota = {
  records: 100_000,
  bytes: 2 * 1024 ** 3,
};

/** The budget's planning key, wrapped by a key only the budget's members can derive. */
export interface WrappedKey {
  keyId: string;
  wrappedKey: string;
  wrapSalt: string;
  keyCheck: string;
}

export interface ChangePage {
  records: SealedRecord[];
  cursor: number;
  hasMore: boolean;
  /** True when this budget no longer holds the write the device's cursor points at, as after restoring a backup. */
  restored: boolean;
  /** True when deletions newer than the device's cursor were pruned, so records it holds but the feed lacks are deleted. */
  pruned: boolean;
}

export interface ExtensionStore {
  readonly quota: StorageQuota;
  ping(): Promise<void>;
  changes(
    scope: string,
    after: number,
    limit: number,
    anchor?: string,
  ): Promise<ChangePage>;
  write(
    scope: string,
    recordId: string,
    write: RecordWrite,
  ): Promise<WriteResult>;
  key(scope: string): Promise<WrappedKey | undefined>;
  putKey(
    scope: string,
    key: WrappedKey,
    expectedKeyId: string | null,
  ): Promise<boolean>;
  close(): Promise<void>;
}

export const WRITES_KEPT_PER_RECORD = 500;

/** How long a deletion stays in the change feed before it is pruned; past the record quota the oldest go first. */
export const TOMBSTONE_RETENTION_DAYS = 90;
const DAY_MS = 86_400_000;

/** A deletion of a record the service doesn't hold stores nothing, so no tombstone is made for it. */
const NOTHING_TO_DELETE = { status: "stored" as const, seq: 0 };

/** Accepts a write only as the next revision of what the server holds, so concurrent edits surface as conflicts. */
function acceptable(current: SealedRecord | undefined, write: RecordWrite) {
  const base = current?.revision ?? null;
  return write.baseRevision === base && write.revision === (base ?? 0) + 1;
}

const size = (record: { iv: string; ciphertext: string }) =>
  record.iv.length + record.ciphertext.length;

/**
 * Refuses a write that would take the budget past its quota. Only live records count, and a deletion or a write that
 * doesn't grow a live record always passes, so a budget already over a lowered quota can still shrink.
 */
function overQuota(
  quota: StorageQuota,
  current: SealedRecord | undefined,
  write: RecordWrite,
  others: { records: number; bytes: number },
) {
  if (write.deleted) return false;
  if (current && !current.deleted && size(write) <= size(current)) return false;
  return (
    others.records + 1 > quota.records ||
    others.bytes + size(write) > quota.bytes
  );
}

export class InMemoryExtensionStore implements ExtensionStore {
  private readonly records = new Map<string, Map<string, SealedRecord>>();
  private readonly keys = new Map<string, WrappedKey>();
  private readonly writes = new Map<string, Map<number, string>>();
  private readonly deletedAt = new Map<string, Map<string, number>>();
  private readonly prunedThrough = new Map<string, number>();
  private seq = 0;

  constructor(
    readonly quota: StorageQuota = DEFAULT_QUOTA,
    private readonly now: () => number = Date.now,
  ) {}

  async ping() {}

  async changes(scope: string, after: number, limit: number, anchor?: string) {
    const scoped = [...(this.records.get(scope)?.values() ?? [])];
    const all = scoped
      .filter((record) => record.seq > after)
      .sort((a, b) => a.seq - b.seq);
    const records = all.slice(0, limit);
    const pruned = after > 0 && after <= (this.prunedThrough.get(scope) ?? 0);
    const restored =
      pruned ||
      (after > 0 &&
        (anchor === undefined
          ? !scoped.some((record) => record.seq >= after)
          : this.writes.get(scope)?.get(after) !== anchor));
    return {
      records,
      cursor: records.at(-1)?.seq ?? after,
      hasMore: all.length > limit,
      restored,
      pruned,
    };
  }

  async write(scope: string, recordId: string, write: RecordWrite) {
    const scoped = this.records.get(scope) ?? new Map<string, SealedRecord>();
    this.records.set(scope, scoped);
    const current = scoped.get(recordId);
    if (!acceptable(current, write))
      return { status: "conflict" as const, current };
    if (write.deleted && !current) return NOTHING_TO_DELETE;
    const others = [...scoped.values()].filter(
      (r) => r.recordId !== recordId && !r.deleted,
    );
    if (
      overQuota(this.quota, current, write, {
        records: others.length,
        bytes: others.reduce((total, r) => total + size(r), 0),
      })
    )
      return { status: "quota_exceeded" as const };
    const stored = { recordId, ...withoutBase(write), seq: ++this.seq };
    scoped.set(recordId, stored);
    const log = this.writes.get(scope) ?? new Map<number, string>();
    this.writes.set(scope, log.set(stored.seq, recordId));
    const history = [...log].filter(([, id]) => id === recordId);
    for (const [seq] of history.slice(0, -WRITES_KEPT_PER_RECORD))
      log.delete(seq);
    const deletions = this.deletedAt.get(scope) ?? new Map<string, number>();
    this.deletedAt.set(scope, deletions);
    if (write.deleted) deletions.set(recordId, this.now());
    else deletions.delete(recordId);
    this.prune(scope, scoped, log, deletions);
    return { status: "stored" as const, seq: stored.seq };
  }

  private prune(
    scope: string,
    scoped: Map<string, SealedRecord>,
    log: Map<number, string>,
    deletions: Map<string, number>,
  ) {
    const cutoff = this.now() - TOMBSTONE_RETENTION_DAYS * DAY_MS;
    const newestFirst = [...deletions].sort(
      ([a], [b]) => scoped.get(b)!.seq - scoped.get(a)!.seq,
    );
    for (const [index, [recordId, at]] of newestFirst.entries()) {
      if (at >= cutoff && index < this.quota.records) continue;
      const seq = scoped.get(recordId)!.seq;
      scoped.delete(recordId);
      deletions.delete(recordId);
      for (const [written, id] of log) if (id === recordId) log.delete(written);
      this.prunedThrough.set(
        scope,
        Math.max(this.prunedThrough.get(scope) ?? 0, seq),
      );
    }
  }

  async key(scope: string) {
    return this.keys.get(scope);
  }

  async putKey(scope: string, key: WrappedKey, expectedKeyId: string | null) {
    if ((this.keys.get(scope)?.keyId ?? null) !== expectedKeyId) return false;
    this.keys.set(scope, key);
    return true;
  }

  async close() {}
}

function withoutBase(write: RecordWrite) {
  return {
    recordType: write.recordType,
    schemaVersion: write.schemaVersion,
    revision: write.revision,
    deleted: write.deleted,
    iv: write.iv,
    ciphertext: write.ciphertext,
  };
}

const SCHEMA = `
CREATE SEQUENCE IF NOT EXISTS planning_record_seq;
CREATE TABLE IF NOT EXISTS planning_records (
  scope TEXT NOT NULL,
  record_id TEXT NOT NULL,
  record_type TEXT NOT NULL,
  schema_version INTEGER NOT NULL,
  revision BIGINT NOT NULL,
  deleted BOOLEAN NOT NULL,
  iv TEXT NOT NULL,
  ciphertext TEXT NOT NULL,
  seq BIGINT NOT NULL,
  updated_at TIMESTAMPTZ NOT NULL DEFAULT now(),
  PRIMARY KEY (scope, record_id)
);
CREATE INDEX IF NOT EXISTS planning_records_scope_seq ON planning_records (scope, seq);
CREATE INDEX IF NOT EXISTS planning_records_tombstones ON planning_records (scope, updated_at) WHERE deleted;
CREATE INDEX IF NOT EXISTS planning_records_tombstone_seq ON planning_records (scope, seq) WHERE deleted;
CREATE INDEX IF NOT EXISTS planning_records_live ON planning_records (scope) WHERE NOT deleted;
CREATE TABLE IF NOT EXISTS planning_prunes (
  scope TEXT PRIMARY KEY,
  pruned_through BIGINT NOT NULL
);
CREATE TABLE IF NOT EXISTS planning_writes (
  scope TEXT NOT NULL,
  seq BIGINT NOT NULL,
  record_id TEXT NOT NULL,
  PRIMARY KEY (scope, seq)
);
CREATE INDEX IF NOT EXISTS planning_writes_record ON planning_writes (scope, record_id, seq);
INSERT INTO planning_writes (scope, seq, record_id)
  SELECT scope, seq, record_id FROM planning_records ON CONFLICT DO NOTHING;
CREATE TABLE IF NOT EXISTS planning_keys (
  scope TEXT PRIMARY KEY,
  key_id TEXT NOT NULL,
  wrapped_key TEXT NOT NULL,
  wrap_salt TEXT NOT NULL,
  key_check TEXT NOT NULL,
  updated_at TIMESTAMPTZ NOT NULL DEFAULT now()
);
CREATE TABLE IF NOT EXISTS extension_server (
  singleton BOOLEAN PRIMARY KEY DEFAULT TRUE CHECK (singleton),
  actual_server_url TEXT NOT NULL
);`;

interface RecordRow {
  record_id: string;
  record_type: string;
  schema_version: number;
  revision: string;
  deleted: boolean;
  iv: string;
  ciphertext: string;
  seq: string;
}

function toRecord(row: RecordRow): SealedRecord {
  return {
    recordId: row.record_id,
    recordType: row.record_type,
    schemaVersion: row.schema_version,
    revision: Number(row.revision),
    deleted: row.deleted,
    iv: row.iv,
    ciphertext: row.ciphertext,
    seq: Number(row.seq),
  };
}

export class PostgresExtensionStore implements ExtensionStore {
  constructor(
    private readonly pool: Pool,
    readonly quota: StorageQuota = DEFAULT_QUOTA,
  ) {}

  async ensureSchema() {
    await this.pool.query(SCHEMA);
  }

  async ping() {
    await this.pool.query("SELECT 1");
  }

  /** Records the Actual server on first start and returns the one this database belongs to. */
  async bindServer(actualServerUrl: string) {
    const result = await this.pool.query<{ actual_server_url: string }>(
      `INSERT INTO extension_server (actual_server_url) VALUES ($1)
       ON CONFLICT (singleton) DO UPDATE SET singleton = TRUE
       RETURNING actual_server_url`,
      [actualServerUrl],
    );
    return result.rows[0]!.actual_server_url;
  }

  /** Reads the page and the cursor check from one snapshot, so a write landing between them can't skew either. */
  async changes(scope: string, after: number, limit: number, anchor?: string) {
    return this.transaction(async (client) => {
      const result = await client.query<RecordRow>(
        "SELECT * FROM planning_records WHERE scope = $1 AND seq > $2 ORDER BY seq LIMIT $3",
        [scope, after, limit + 1],
      );
      const records = result.rows.slice(0, limit).map(toRecord);
      const prunes = await client.query<{ pruned_through: string }>(
        "SELECT pruned_through FROM planning_prunes WHERE scope = $1",
        [scope],
      );
      const pruned =
        after > 0 && after <= Number(prunes.rows[0]?.pruned_through ?? 0);
      const known =
        after === 0 ||
        (
          await (anchor === undefined
            ? client.query(
                "SELECT 1 FROM planning_records WHERE scope = $1 AND seq >= $2 LIMIT 1",
                [scope, after],
              )
            : client.query(
                "SELECT 1 FROM planning_writes WHERE scope = $1 AND seq = $2 AND record_id = $3",
                [scope, after, anchor],
              ))
        ).rows.length > 0;
      return {
        records,
        cursor: records.at(-1)?.seq ?? after,
        hasMore: result.rows.length > limit,
        restored: pruned || !known,
        pruned,
      };
    }, "BEGIN ISOLATION LEVEL REPEATABLE READ READ ONLY");
  }

  async write(scope: string, recordId: string, write: RecordWrite) {
    return this.transaction(async (client) => {
      await lockScope(client, `records|${scope}`);
      const existing = await client.query<RecordRow>(
        "SELECT * FROM planning_records WHERE scope = $1 AND record_id = $2 FOR UPDATE",
        [scope, recordId],
      );
      const current = existing.rows[0] && toRecord(existing.rows[0]);
      if (!acceptable(current, write))
        return { status: "conflict" as const, current };
      if (write.deleted && !current) return NOTHING_TO_DELETE;
      const usage = await client.query<{ records: string; bytes: string }>(
        `SELECT count(*) AS records, coalesce(sum(length(iv) + length(ciphertext)), 0) AS bytes
         FROM planning_records WHERE scope = $1 AND record_id <> $2 AND NOT deleted`,
        [scope, recordId],
      );
      const others = usage.rows[0]!;
      if (
        overQuota(this.quota, current, write, {
          records: Number(others.records),
          bytes: Number(others.bytes),
        })
      )
        return { status: "quota_exceeded" as const };
      const stored = await client.query<{ seq: string }>(
        `INSERT INTO planning_records (scope, record_id, record_type, schema_version, revision, deleted, iv, ciphertext, seq)
         VALUES ($1, $2, $3, $4, $5, $6, $7, $8, nextval('planning_record_seq'))
         ON CONFLICT (scope, record_id) DO UPDATE SET
           record_type = EXCLUDED.record_type, schema_version = EXCLUDED.schema_version, revision = EXCLUDED.revision,
           deleted = EXCLUDED.deleted, iv = EXCLUDED.iv, ciphertext = EXCLUDED.ciphertext, seq = EXCLUDED.seq, updated_at = now()
         RETURNING seq`,
        [
          scope,
          recordId,
          write.recordType,
          write.schemaVersion,
          write.revision,
          write.deleted,
          write.iv,
          write.ciphertext,
        ],
      );
      const seq = Number(stored.rows[0]!.seq);
      await client.query(
        `INSERT INTO planning_writes (scope, seq, record_id) VALUES ($1, $2, $3)
         ON CONFLICT (scope, seq) DO UPDATE SET record_id = EXCLUDED.record_id`,
        [scope, seq, recordId],
      );
      await client.query(
        `DELETE FROM planning_writes WHERE scope = $1 AND record_id = $2 AND seq < (
           SELECT seq FROM planning_writes WHERE scope = $1 AND record_id = $2
           ORDER BY seq DESC OFFSET $3 LIMIT 1)`,
        [scope, recordId, WRITES_KEPT_PER_RECORD - 1],
      );
      await client.query(
        `WITH pruned AS (
           DELETE FROM planning_records WHERE scope = $1 AND deleted AND (
             updated_at < now() - make_interval(days => $2) OR seq <= (
               SELECT seq FROM planning_records WHERE scope = $1 AND deleted ORDER BY seq DESC OFFSET $3 LIMIT 1))
           RETURNING record_id, seq
         ), anchors AS (
           DELETE FROM planning_writes w USING pruned p WHERE w.scope = $1 AND w.record_id = p.record_id
         )
         INSERT INTO planning_prunes (scope, pruned_through) SELECT $1, max(seq) FROM pruned HAVING count(*) > 0
         ON CONFLICT (scope) DO UPDATE SET pruned_through = GREATEST(planning_prunes.pruned_through, EXCLUDED.pruned_through)`,
        [scope, TOMBSTONE_RETENTION_DAYS, this.quota.records],
      );
      return { status: "stored" as const, seq };
    });
  }

  async key(scope: string) {
    const result = await this.pool.query<{
      key_id: string;
      wrapped_key: string;
      wrap_salt: string;
      key_check: string;
    }>(
      "SELECT key_id, wrapped_key, wrap_salt, key_check FROM planning_keys WHERE scope = $1",
      [scope],
    );
    const row = result.rows[0];
    return (
      row && {
        keyId: row.key_id,
        wrappedKey: row.wrapped_key,
        wrapSalt: row.wrap_salt,
        keyCheck: row.key_check,
      }
    );
  }

  async putKey(scope: string, key: WrappedKey, expectedKeyId: string | null) {
    return this.transaction(async (client) => {
      await lockScope(client, `keys|${scope}`);
      const existing = await client.query<{ key_id: string }>(
        "SELECT key_id FROM planning_keys WHERE scope = $1 FOR UPDATE",
        [scope],
      );
      if ((existing.rows[0]?.key_id ?? null) !== expectedKeyId) return false;
      await client.query(
        `INSERT INTO planning_keys (scope, key_id, wrapped_key, wrap_salt, key_check) VALUES ($1, $2, $3, $4, $5)
         ON CONFLICT (scope) DO UPDATE SET key_id = EXCLUDED.key_id, wrapped_key = EXCLUDED.wrapped_key,
           wrap_salt = EXCLUDED.wrap_salt, key_check = EXCLUDED.key_check, updated_at = now()`,
        [scope, key.keyId, key.wrappedKey, key.wrapSalt, key.keyCheck],
      );
      return true;
    });
  }

  async close() {
    await this.pool.end();
  }

  private async transaction<T>(
    work: (client: PoolClient) => Promise<T>,
    begin = "BEGIN",
  ): Promise<T> {
    const client = await this.pool.connect();
    let broken = false;
    try {
      await client.query(begin);
      const result = await work(client);
      await client.query("COMMIT");
      return result;
    } catch (error) {
      await client.query("ROLLBACK").catch(() => {
        broken = true;
      });
      throw error;
    } finally {
      client.release(broken);
    }
  }
}

/**
 * Serialises writes to one scope until the transaction ends. Row locks can't cover a record or key that doesn't
 * exist yet, and holding this while the sequence is drawn and committed keeps each scope's change feed in commit order.
 */
const lockScope = (client: PoolClient, key: string) =>
  client.query("SELECT pg_advisory_xact_lock(hashtext($1))", [key]);
