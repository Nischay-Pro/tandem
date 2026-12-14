import { hashAll } from "./murmur.js";
import type { Pool, PoolClient } from "pg";

/**
 * One planning change exactly as the device sealed it. [cell] is an opaque id the device derives with the planning key
 * from the record and field the change is for, so the service can keep only each cell's newest change without learning
 * what it is.
 */
export interface SealedMessage {
  timestamp: string;
  cell: string;
  iv: string;
  ciphertext: string;
}

export interface StoredMessage extends SealedMessage {
  seq: number;
}

export type SendResult =
  | { status: "stored"; stored: number; hash: number }
  | { status: "quota_exceeded" };

/** How much one budget may store, so one member can't fill the server's disk. */
export interface StorageQuota {
  messages: number;
  bytes: number;
}

/** Room for 1 GiB of receipt photos, which take about 1.8 times their size once sealed and encoded, plus other planning data. */
export const DEFAULT_QUOTA: StorageQuota = {
  messages: 500_000,
  bytes: 2 * 1024 ** 3,
};

/** The budget's planning key, wrapped by a key only the budget's members can derive. */
export interface WrappedKey {
  keyId: string;
  wrappedKey: string;
  wrapSalt: string;
  keyCheck: string;
}

export interface MessagePage {
  messages: StoredMessage[];
  cursor: number;
  hasMore: boolean;
  /** The Merkle root over every stored message's timestamp; a device holding the same messages has the same one. */
  hash: number;
}

export interface ExtensionStore {
  readonly quota: StorageQuota;
  ping(): Promise<void>;
  messages(scope: string, after: number, limit: number): Promise<MessagePage>;
  send(scope: string, messages: SealedMessage[]): Promise<SendResult>;
  key(scope: string): Promise<WrappedKey | undefined>;
  /** A new key replacing a different one makes every stored message unreadable, so they are dropped with it. */
  putKey(
    scope: string,
    key: WrappedKey,
    expectedKeyId: string | null,
  ): Promise<boolean>;
  /** Starts the budget's planning over: swaps in [key] like putKey and drops every stored message, whatever sealed it. */
  resetKey(
    scope: string,
    key: WrappedKey,
    expectedKeyId: string | null,
  ): Promise<KeyChange>;
  close(): Promise<void>;
}

/** Whether a key change went through, and the key id the service held when it was asked. */
export interface KeyChange {
  done: boolean;
  currentKeyId: string | null;
}

const size = (message: { iv: string; ciphertext: string }) =>
  message.iv.length + message.ciphertext.length;

/** Caps a single messages page so 500 max-size entries can't buffer ~33 MiB per response. */
export const MAX_PAGE_BYTES = 2 * 1024 * 1024;

function slicePage(
  rows: StoredMessage[],
  limit: number,
  maxBytes: number,
): { messages: StoredMessage[]; hasMore: boolean } {
  const messages: StoredMessage[] = [];
  let bytes = 0;
  for (const row of rows) {
    const rowBytes = size(row);
    if (
      messages.length >= limit ||
      (messages.length > 0 && bytes + rowBytes > maxBytes)
    ) {
      return { messages, hasMore: true };
    }
    messages.push(row);
    bytes += rowBytes;
  }
  return { messages, hasMore: false };
}

interface Held {
  timestamp: string;
  size: number;
}

/**
 * Picks the messages that win their cell: newer than what the service holds for it and not reusing a timestamp held for
 * another cell. Older and repeated messages are dropped, so sending the same changes twice stores nothing new.
 */
function winners(
  messages: SealedMessage[],
  held: Map<string, Held>,
  taken: Set<string>,
) {
  const newest = new Map<string, SealedMessage>();
  for (const message of messages) {
    const other = newest.get(message.cell);
    if (!other || other.timestamp < message.timestamp)
      newest.set(message.cell, message);
  }
  const seen = new Set<string>();
  return [...newest.values()]
    .sort(
      (a, b) =>
        (a.timestamp > b.timestamp ? 1 : 0) -
        (a.timestamp < b.timestamp ? 1 : 0),
    )
    .filter((message) => {
      const current = held.get(message.cell);
      const fresh =
        !seen.has(message.timestamp) &&
        !taken.has(message.timestamp) &&
        (!current || current.timestamp < message.timestamp);
      seen.add(message.timestamp);
      return fresh;
    });
}

/**
 * Refuses a send that grows the budget past its quota. Replacing a cell's message with a smaller one always passes, so a
 * budget already over a lowered quota can still shrink.
 */
function overQuota(
  quota: StorageQuota,
  fresh: SealedMessage[],
  held: Map<string, Held>,
  usage: { messages: number; bytes: number },
) {
  const added = fresh.filter((message) => !held.has(message.cell)).length;
  const bytes = fresh.reduce(
    (total, message) =>
      total + size(message) - (held.get(message.cell)?.size ?? 0),
    0,
  );
  return (
    (added > 0 && usage.messages + added > quota.messages) ||
    (bytes > 0 && usage.bytes + bytes > quota.bytes)
  );
}

/** The scope's hash once [fresh] replace what [held] holds for their cells. */
const nextHash = (
  hash: number,
  fresh: SealedMessage[],
  held: Map<string, Held>,
) =>
  hashAll(
    fresh.map((message) => message.timestamp),
    hashAll(
      fresh.flatMap((message) => {
        const replaced = held.get(message.cell);
        return replaced ? [replaced.timestamp] : [];
      }),
      hash,
    ),
  );

export class InMemoryExtensionStore implements ExtensionStore {
  private readonly cells = new Map<string, Map<string, StoredMessage>>();
  private readonly hashes = new Map<string, number>();
  private readonly keys = new Map<string, WrappedKey>();
  private seq = 0;

  constructor(
    readonly quota: StorageQuota = DEFAULT_QUOTA,
    private readonly maxPageBytes: number = MAX_PAGE_BYTES,
  ) {}

  async ping() {}

  async messages(scope: string, after: number, limit: number) {
    const all = [...(this.cells.get(scope)?.values() ?? [])]
      .filter((message) => message.seq > after)
      .sort((a, b) => a.seq - b.seq);
    const { messages, hasMore } = slicePage(all, limit, this.maxPageBytes);
    return {
      messages,
      cursor: messages.at(-1)?.seq ?? after,
      hasMore,
      hash: this.hashes.get(scope) ?? 0,
    };
  }

  async send(scope: string, messages: SealedMessage[]) {
    const scoped = this.cells.get(scope) ?? new Map<string, StoredMessage>();
    const held = new Map(
      [...scoped].map(([cell, message]) => [
        cell,
        { timestamp: message.timestamp, size: size(message) },
      ]),
    );
    const taken = new Set([...scoped.values()].map((it) => it.timestamp));
    const fresh = winners(messages, held, taken);
    const usage = {
      messages: scoped.size,
      bytes: [...scoped.values()].reduce((total, it) => total + size(it), 0),
    };
    if (overQuota(this.quota, fresh, held, usage))
      return { status: "quota_exceeded" as const };
    const hash = nextHash(this.hashes.get(scope) ?? 0, fresh, held);
    for (const message of fresh)
      scoped.set(message.cell, { ...sealed(message), seq: ++this.seq });
    this.cells.set(scope, scoped);
    this.hashes.set(scope, hash);
    return { status: "stored" as const, stored: fresh.length, hash };
  }

  async key(scope: string) {
    return this.keys.get(scope);
  }

  async putKey(scope: string, key: WrappedKey, expectedKeyId: string | null) {
    return (await this.replaceKey(scope, key, expectedKeyId, false)).done;
  }

  async resetKey(scope: string, key: WrappedKey, expectedKeyId: string | null) {
    return this.replaceKey(scope, key, expectedKeyId, true);
  }

  private async replaceKey(
    scope: string,
    key: WrappedKey,
    expectedKeyId: string | null,
    reset: boolean,
  ): Promise<KeyChange> {
    const current = this.keys.get(scope)?.keyId ?? null;
    if (current !== expectedKeyId)
      return { done: false, currentKeyId: current };
    this.keys.set(scope, key);
    if (reset || (current !== null && current !== key.keyId)) {
      this.cells.delete(scope);
      this.hashes.delete(scope);
    }
    return { done: true, currentKeyId: current };
  }

  async close() {}
}

const sealed = (message: SealedMessage): SealedMessage => ({
  timestamp: message.timestamp,
  cell: message.cell,
  iv: message.iv,
  ciphertext: message.ciphertext,
});

const SCHEMA = `
DROP TABLE IF EXISTS planning_records, planning_writes, planning_prunes;
DROP SEQUENCE IF EXISTS planning_record_seq;
CREATE SEQUENCE IF NOT EXISTS planning_message_seq;
CREATE TABLE IF NOT EXISTS planning_messages (
  scope TEXT NOT NULL,
  cell TEXT NOT NULL,
  timestamp TEXT NOT NULL,
  iv TEXT NOT NULL,
  ciphertext TEXT NOT NULL,
  seq BIGINT NOT NULL,
  PRIMARY KEY (scope, cell)
);
CREATE UNIQUE INDEX IF NOT EXISTS planning_messages_timestamp ON planning_messages (scope, timestamp);
CREATE INDEX IF NOT EXISTS planning_messages_seq ON planning_messages (scope, seq);
CREATE TABLE IF NOT EXISTS planning_hashes (
  scope TEXT PRIMARY KEY,
  hash INTEGER NOT NULL,
  message_count BIGINT,
  total_bytes BIGINT
);
ALTER TABLE planning_hashes ADD COLUMN IF NOT EXISTS message_count BIGINT;
ALTER TABLE planning_hashes ADD COLUMN IF NOT EXISTS total_bytes BIGINT;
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

interface MessageRow {
  cell: string;
  timestamp: string;
  iv: string;
  ciphertext: string;
  seq: string;
}

const toMessage = (row: MessageRow): StoredMessage => ({
  timestamp: row.timestamp,
  cell: row.cell,
  iv: row.iv,
  ciphertext: row.ciphertext,
  seq: Number(row.seq),
});

async function storedHash(client: PoolClient, scope: string) {
  const result = await client.query<{ hash: number }>(
    "SELECT hash FROM planning_hashes WHERE scope = $1",
    [scope],
  );
  return result.rows[0]?.hash ?? 0;
}

export class PostgresExtensionStore implements ExtensionStore {
  constructor(
    private readonly pool: Pool,
    readonly quota: StorageQuota = DEFAULT_QUOTA,
    private readonly maxPageBytes: number = MAX_PAGE_BYTES,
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

  /** Reads the page and the hash from one snapshot, so a send landing between them can't skew either. */
  async messages(scope: string, after: number, limit: number) {
    return this.transaction(async (client) => {
      const result = await client.query<MessageRow>(
        "SELECT cell, timestamp, iv, ciphertext, seq FROM planning_messages WHERE scope = $1 AND seq > $2 ORDER BY seq LIMIT $3",
        [scope, after, limit + 1],
      );
      const { messages, hasMore } = slicePage(
        result.rows.map(toMessage),
        limit,
        this.maxPageBytes,
      );
      return {
        messages,
        cursor: messages.at(-1)?.seq ?? after,
        hasMore,
        hash: await storedHash(client, scope),
      };
    }, "BEGIN ISOLATION LEVEL REPEATABLE READ READ ONLY");
  }

  async send(scope: string, messages: SealedMessage[]) {
    return this.transaction(async (client) => {
      await lockScope(client, scope);
      const cells = messages.map((message) => message.cell);
      const timestamps = messages.map((message) => message.timestamp);
      const existing = await client.query<{
        cell: string;
        timestamp: string;
        size: number;
      }>(
        `SELECT cell, timestamp, length(iv) + length(ciphertext) AS size FROM planning_messages
         WHERE scope = $1 AND (cell = ANY($2) OR timestamp = ANY($3))`,
        [scope, cells, timestamps],
      );
      const held = new Map(
        existing.rows
          .filter((row) => cells.includes(row.cell))
          .map((row) => [
            row.cell,
            { timestamp: row.timestamp, size: Number(row.size) },
          ]),
      );
      const taken = new Set(existing.rows.map((row) => row.timestamp));
      const fresh = winners(messages, held, taken);
      const statsRow = await client.query<{
        hash: number;
        message_count: string | null;
        total_bytes: string | null;
      }>(
        "SELECT hash, message_count, total_bytes FROM planning_hashes WHERE scope = $1",
        [scope],
      );
      const row = statsRow.rows[0];
      let currentMessages: number;
      let currentBytes: number;
      if (row && row.message_count !== null && row.total_bytes !== null) {
        currentMessages = Number(row.message_count);
        currentBytes = Number(row.total_bytes);
      } else {
        const usage = await client.query<{ messages: string; bytes: string }>(
          `SELECT count(*) AS messages, coalesce(sum(length(iv) + length(ciphertext)), 0) AS bytes
           FROM planning_messages WHERE scope = $1`,
          [scope],
        );
        currentMessages = Number(usage.rows[0]!.messages);
        currentBytes = Number(usage.rows[0]!.bytes);
      }
      if (
        overQuota(this.quota, fresh, held, {
          messages: currentMessages,
          bytes: currentBytes,
        })
      )
        return { status: "quota_exceeded" as const };
      const addedMessages = fresh.filter((m) => !held.has(m.cell)).length;
      const deltaBytes = fresh.reduce(
        (sum, m) => sum + size(m) - (held.get(m.cell)?.size ?? 0),
        0,
      );
      const nextMessages = currentMessages + addedMessages;
      const nextBytes = currentBytes + deltaBytes;
      const hash = nextHash(row?.hash ?? 0, fresh, held);
      await client.query(
        "DELETE FROM planning_messages WHERE scope = $1 AND cell = ANY($2)",
        [scope, fresh.map((message) => message.cell)],
      );
      await client.query(
        `INSERT INTO planning_messages (scope, cell, timestamp, iv, ciphertext, seq)
         SELECT $1, m.cell, m.timestamp, m.iv, m.ciphertext, nextval('planning_message_seq')
         FROM unnest($2::text[], $3::text[], $4::text[], $5::text[]) WITH ORDINALITY AS m(cell, timestamp, iv, ciphertext, position)
         ORDER BY m.position`,
        [
          scope,
          fresh.map((message) => message.cell),
          fresh.map((message) => message.timestamp),
          fresh.map((message) => message.iv),
          fresh.map((message) => message.ciphertext),
        ],
      );
      await client.query(
        `INSERT INTO planning_hashes (scope, hash, message_count, total_bytes) VALUES ($1, $2, $3, $4)
         ON CONFLICT (scope) DO UPDATE SET hash = EXCLUDED.hash, message_count = EXCLUDED.message_count, total_bytes = EXCLUDED.total_bytes`,
        [scope, hash, nextMessages, nextBytes],
      );
      return { status: "stored" as const, stored: fresh.length, hash };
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
    return (await this.replaceKey(scope, key, expectedKeyId, false)).done;
  }

  async resetKey(scope: string, key: WrappedKey, expectedKeyId: string | null) {
    return this.replaceKey(scope, key, expectedKeyId, true);
  }

  private async replaceKey(
    scope: string,
    key: WrappedKey,
    expectedKeyId: string | null,
    reset: boolean,
  ): Promise<KeyChange> {
    return this.transaction(async (client) => {
      await lockScope(client, scope);
      const existing = await client.query<{ key_id: string }>(
        "SELECT key_id FROM planning_keys WHERE scope = $1 FOR UPDATE",
        [scope],
      );
      const current = existing.rows[0]?.key_id ?? null;
      if (current !== expectedKeyId)
        return { done: false, currentKeyId: current };
      await client.query(
        `INSERT INTO planning_keys (scope, key_id, wrapped_key, wrap_salt, key_check) VALUES ($1, $2, $3, $4, $5)
         ON CONFLICT (scope) DO UPDATE SET key_id = EXCLUDED.key_id, wrapped_key = EXCLUDED.wrapped_key,
           wrap_salt = EXCLUDED.wrap_salt, key_check = EXCLUDED.key_check, updated_at = now()`,
        [scope, key.keyId, key.wrappedKey, key.wrapSalt, key.keyCheck],
      );
      if (reset || (current !== null && current !== key.keyId)) {
        await client.query("DELETE FROM planning_messages WHERE scope = $1", [
          scope,
        ]);
        await client.query("DELETE FROM planning_hashes WHERE scope = $1", [
          scope,
        ]);
      }
      return { done: true, currentKeyId: current };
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
 * Serialises a scope's sends and key changes until the transaction ends. Row locks can't cover a cell that doesn't exist
 * yet, and holding this while the sequence is drawn and committed keeps each scope's feed in commit order, so a device's
 * cursor never skips a message that committed late.
 */
const lockScope = (client: PoolClient, scope: string) =>
  client.query("SELECT pg_advisory_xact_lock(hashtext($1))", [scope]);
