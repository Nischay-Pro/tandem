import { DEFAULT_QUOTA, type StorageQuota } from "./store.js";

export type Environment = Record<string, string | undefined>;

export interface ExtensionConfig {
  host: string;
  port: number;
  databaseUrl: string;
  actualServerUrl: string;
  trustProxy: boolean | string;
  build: BuildInfo;
  quota: StorageQuota;
}

/** The release this build came from; a local build has no commit or date. */
export interface BuildInfo {
  version: string;
  commit: string | null;
  buildDate: string | null;
}

/** A build without TANDEM_VERSION: a local build of this month's first release, such as 2026.12.0-local. */
export function localBuild(now = new Date()): BuildInfo {
  return {
    version: `${now.getUTCFullYear()}.${now.getUTCMonth() + 1}.0-local`,
    commit: null,
    buildDate: null,
  };
}

export class ConfigError extends Error {}

/** Reads the extension service's settings; it needs only Postgres and the Actual server it vouches for. */
export function parseConfig(environment: Environment): ExtensionConfig {
  const databaseUrl = environment.DATABASE_URL?.trim();
  if (!databaseUrl) throw new ConfigError("DATABASE_URL is required.");
  const actualServerUrl = environment.ACTUAL_SERVER_URL?.trim();
  if (!actualServerUrl) throw new ConfigError("ACTUAL_SERVER_URL is required.");
  let origin: URL;
  try {
    origin = new URL(actualServerUrl);
  } catch {
    throw new ConfigError("ACTUAL_SERVER_URL must be a URL.");
  }
  if (origin.protocol !== "https:" && origin.protocol !== "http:") {
    throw new ConfigError("ACTUAL_SERVER_URL must use http or https.");
  }
  if (origin.search || origin.hash) {
    throw new ConfigError(
      "ACTUAL_SERVER_URL must not include a query or fragment.",
    );
  }
  const port = Number(environment.PORT ?? "19753");
  if (!Number.isInteger(port) || port < 1 || port > 65_535) {
    throw new ConfigError("PORT must be a whole number from 1 to 65535.");
  }
  return {
    host: environment.HOST?.trim() || "0.0.0.0",
    port,
    databaseUrl,
    actualServerUrl: `${origin.origin}${origin.pathname.replace(/\/+$/, "")}`,
    trustProxy: parseTrustProxy(environment.TRUST_PROXY),
    quota: {
      messages: parseLimit(
        environment,
        "TANDEM_BUDGET_MAX_MESSAGES",
        DEFAULT_QUOTA.messages,
      ),
      bytes: parseLimit(
        environment,
        "TANDEM_BUDGET_MAX_BYTES",
        DEFAULT_QUOTA.bytes,
      ),
    },
    build: {
      version: environment.TANDEM_VERSION?.trim() || localBuild().version,
      commit: environment.TANDEM_COMMIT?.trim() || null,
      buildDate: environment.TANDEM_BUILD_DATE?.trim() || null,
    },
  };
}

/** "true" trusts every proxy; anything else is a Fastify trust list such as "loopback" or "10.0.0.0/8". */
function parseTrustProxy(value: string | undefined): boolean | string {
  const trimmed = value?.trim();
  if (!trimmed || trimmed === "false") return false;
  return trimmed === "true" ? true : trimmed;
}

function parseLimit(
  environment: Environment,
  name: string,
  fallback: number,
): number {
  const value = environment[name]?.trim();
  if (!value) return fallback;
  const limit = /^\d+$/.test(value) ? Number(value) : NaN;
  if (!Number.isSafeInteger(limit) || limit < 1) {
    throw new ConfigError(`${name} must be a whole number above 0.`);
  }
  return limit;
}
