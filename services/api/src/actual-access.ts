import { createHash } from "node:crypto";

const CACHE_MS = 15_000;
const DENIED_MS = 5_000;
const MISS_RECHECK_MS = 2_000;
const MAX_CACHED = 10_000;
const MAX_REJECTED = 1_000;
const HEADER_SAFE = /^[\x21-\x7e]+$/;
const MAX_RESPONSE_BYTES = 2 * 1024 * 1024;

export type Access = "allowed" | "denied" | "unauthenticated" | "unavailable";

export interface BudgetAccess {
  check(token: string, budgetId: string): Promise<Access>;
  /** True once Actual has accepted this token recently. */
  isKnown?(token: string): boolean;
}

type Fetch = (
  input: string,
  init: {
    headers: Record<string, string>;
    signal: AbortSignal;
    redirect: "error";
  },
) => Promise<{
  ok: boolean;
  status: number;
  body: ReadableStream<Uint8Array> | null;
}>;

type Entry = { budgets: Set<string>; fetchedAt: number; until: number };
type Lookup =
  | { access: "allowed"; budgets: Set<string> }
  | { access: Exclude<Access, "allowed"> };

/**
 * Asks the Actual server whether a session can see a budget. The service never trusts a budget id on its own: the
 * caller's Actual token has to list it. Token answers are cached briefly; a budget missing from the cached list is
 * rechecked so a newly created budget isn't refused until the cache expires. Rejected tokens live in their own smaller
 * cache, so a flood of made-up tokens can't push accepted sessions out.
 */
export class ActualBudgetAccess implements BudgetAccess {
  private readonly cache = new Map<string, Entry>();
  private readonly rejected = new Map<string, number>();
  private readonly pending = new Map<string, Promise<Lookup>>();

  constructor(
    private readonly actualServerUrl: string,
    private readonly fetcher: Fetch = fetch as unknown as Fetch,
    private readonly now: () => number = Date.now,
  ) {}

  async check(token: string, budgetId: string): Promise<Access> {
    const cacheKey = hash(token);
    const now = this.now();
    if (!HEADER_SAFE.test(token)) return "unauthenticated";
    if ((this.rejected.get(cacheKey) ?? 0) > now) return "unauthenticated";
    const cached = this.cache.get(cacheKey);
    if (cached && cached.until > now) {
      if (cached.budgets.has(budgetId)) return "allowed";
      if (now - cached.fetchedAt < MISS_RECHECK_MS) return "denied";
    }
    let budgets = this.pending.get(cacheKey);
    if (!budgets) {
      budgets = this.fetchBudgets(token, cacheKey);
      this.pending.set(cacheKey, budgets);
    }
    return budgets.then((lookup) =>
      lookup.access !== "allowed"
        ? lookup.access
        : lookup.budgets.has(budgetId)
          ? "allowed"
          : "denied",
    );
  }

  private async fetchBudgets(token: string, cacheKey: string): Promise<Lookup> {
    try {
      let response: Awaited<ReturnType<Fetch>>;
      try {
        response = await this.fetcher(
          `${this.actualServerUrl}/sync/list-user-files`,
          {
            headers: { "x-actual-token": token },
            signal: AbortSignal.timeout(5_000),
            redirect: "error",
          },
        );
      } catch {
        return { access: "unavailable" };
      }
      if (response.status === 401 || response.status === 403) {
        await response.body?.cancel();
        this.cache.delete(cacheKey);
        remember(this.rejected, MAX_REJECTED, cacheKey, this.now() + DENIED_MS);
        return { access: "unauthenticated" };
      }
      if (!response.ok) {
        await response.body?.cancel();
        return { access: "unavailable" };
      }
      const body = (await readJson(response.body).catch(() => undefined)) as
        { data?: Array<{ groupId?: unknown; deleted?: unknown }> } | undefined;
      if (!Array.isArray(body?.data)) return { access: "unavailable" };
      const budgets = new Set(
        body.data
          .filter(
            (file) =>
              file !== null &&
              typeof file === "object" &&
              !file.deleted &&
              typeof file.groupId === "string",
          )
          .map((file) => file.groupId as string),
      );
      const now = this.now();
      this.rejected.delete(cacheKey);
      remember(this.cache, MAX_CACHED, cacheKey, {
        budgets,
        fetchedAt: now,
        until: now + CACHE_MS,
      });
      return { access: "allowed", budgets };
    } finally {
      this.pending.delete(cacheKey);
    }
  }

  isKnown(token: string): boolean {
    const cached = this.cache.get(hash(token));
    return !!cached && cached.until > this.now();
  }
}

/** Parses a JSON body, refusing one larger than any budget list Actual would send. */
async function readJson(body: ReadableStream<Uint8Array> | null) {
  const chunks: Uint8Array[] = [];
  let size = 0;
  for await (const chunk of body ?? []) {
    size += chunk.byteLength;
    if (size > MAX_RESPONSE_BYTES) throw new Error("Response too large");
    chunks.push(chunk);
  }
  return JSON.parse(Buffer.concat(chunks).toString("utf8")) as unknown;
}

function remember<T>(map: Map<string, T>, max: number, key: string, value: T) {
  map.delete(key);
  while (map.size >= max) map.delete(map.keys().next().value!);
  map.set(key, value);
}

const hash = (token: string) =>
  createHash("sha256").update(token).digest("hex");
