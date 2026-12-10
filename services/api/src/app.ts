import type { BudgetAccess } from "./actual-access.js";
import { type BuildInfo, localBuild } from "./config.js";
import type { ExtensionStore, RecordWrite, WrappedKey } from "./store.js";
import rateLimit from "@fastify/rate-limit";
import swagger from "@fastify/swagger";
import Fastify, {
  type FastifyError,
  type FastifyInstance,
  type FastifyReply,
  type FastifyServerOptions,
  LogController,
} from "fastify";
import { createHash } from "node:crypto";

// Planning record ids carry their kind, such as "currency:USD", "fx:USD:EUR" or "device:<id>".
const RECORD_ID = "^[A-Za-z0-9:._-]{1,100}$";

export const API_VERSION = 1;
const MAX_CIPHERTEXT = 65_536;
const MAX_DELETION_CIPHERTEXT = 256;
const MAX_INT = 2_147_483_647;
const MAX_SAFE = Number.MAX_SAFE_INTEGER;

const error = (code: string, message: string) => ({ error: { code, message } });
type ErrorEnvelope = ReturnType<typeof error>;
type ClientFailure = FastifyError & { error?: Partial<ErrorEnvelope["error"]> };
const errorSchema = {
  type: "object",
  properties: {
    error: {
      type: "object",
      properties: { code: { type: "string" }, message: { type: "string" } },
      required: ["code", "message"],
    },
  },
  required: ["error"],
} as const;
const base64 = (maxLength: number) =>
  ({
    type: "string",
    maxLength,
    pattern: "^[A-Za-z0-9+/]*={0,2}$",
  }) as const;
const shortBase64 = { ...base64(64), minLength: 1 } as const;
const keyId = { type: "string", pattern: "^[A-Za-z0-9:._-]{1,64}$" } as const;
const sealedRecord = {
  type: "object",
  properties: {
    recordId: { type: "string" },
    recordType: { type: "string" },
    schemaVersion: { type: "integer" },
    revision: { type: "integer" },
    deleted: { type: "boolean" },
    iv: { type: "string" },
    ciphertext: { type: "string" },
    seq: { type: "integer" },
  },
  required: [
    "recordId",
    "recordType",
    "schemaVersion",
    "revision",
    "deleted",
    "iv",
    "ciphertext",
    "seq",
  ],
} as const;
const wrappedKey = {
  type: "object",
  properties: {
    keyId,
    wrappedKey: { ...base64(1024), minLength: 1 },
    wrapSalt: shortBase64,
    keyCheck: shortBase64,
  },
  required: ["keyId", "wrappedKey", "wrapSalt", "keyCheck"],
} as const;
const statusReply = {
  type: "object",
  properties: { status: { type: "string" } },
  required: ["status"],
} as const;
/** Failures any route can answer with, besides its own. */
const sharedFailures = { 429: errorSchema, 500: errorSchema } as const;
const bodyFailures = {
  ...sharedFailures,
  413: errorSchema,
  415: errorSchema,
} as const;
const refusals = {
  unauthenticated: {
    status: 401,
    body: error("sign_in_required", "Sign in to Actual first."),
  },
  denied: {
    status: 403,
    body: error(
      "budget_forbidden",
      "This Actual session can't open this budget.",
    ),
  },
  unavailable: {
    status: 503,
    body: error(
      "actual_unavailable",
      "Tandem couldn't reach the Actual server.",
    ),
  },
} as const;
const budgetParams = {
  type: "object",
  properties: {
    budgetId: { type: "string", pattern: "^[A-Za-z0-9-]{1,100}$" },
  },
  required: ["budgetId"],
} as const;

export interface AppOptions {
  store: ExtensionStore;
  access: BudgetAccess;
  /** Identifies the Actual server, so budgets on different self-hosted servers never share a scope. */
  actualServerUrl: string;
  /** Requests each signed-in session may make per minute. */
  requestsPerMinute?: number;
  /** Requests per minute from one client address whose token Actual hasn't accepted yet. */
  unverifiedRequestsPerMinute?: number;
  /** Proxies whose X-Forwarded-For is trusted, so limits apply to the real client address. */
  trustProxy?: boolean | string;
  /** The release this build came from, reported so apps can tell an outdated gateway. */
  build?: BuildInfo;
  /** The clock readiness checks are cached against. */
  now?: () => number;
  logger?: FastifyServerOptions["logger"];
}

/**
 * Tandem's optional extension sync: it stores planning records the device has already sealed, so a budget's planning
 * details can follow its members across devices. Budget data itself never passes through here.
 */
export async function buildApp(options: AppOptions): Promise<FastifyInstance> {
  const app = Fastify({
    bodyLimit: 256 * 1024,
    logger: options.logger ?? false,
    logController: new LogController({ disableRequestLogging: true }),
    trustProxy: options.trustProxy ?? false,
  });
  await app.register(swagger, {
    openapi: {
      info: {
        title: "Tandem extension sync",
        version: `${API_VERSION}.0.0`,
        description:
          "Optional encrypted sync for Tandem planning records. Budget data syncs with Actual directly.",
      },
      components: {
        securitySchemes: {
          actualToken: { type: "apiKey", in: "header", name: "x-actual-token" },
        },
      },
    },
  });
  app.addHook("onSend", async (_request, reply) => {
    reply.headers({
      "cache-control": "no-store",
      "x-content-type-options": "nosniff",
      "x-frame-options": "DENY",
      "referrer-policy": "no-referrer",
      "content-security-policy": "default-src 'none'; frame-ancestors 'none'",
    });
  });
  const verifiedLimit = options.requestsPerMinute ?? 600;
  const unverifiedLimit = options.unverifiedRequestsPerMinute ?? 120;
  await app.register(rateLimit, {
    max: (_request, key) =>
      key.startsWith("t:") ? verifiedLimit : unverifiedLimit,
    timeWindow: 60_000,
    keyGenerator: (request) => {
      const token = request.headers["x-actual-token"];
      return typeof token === "string" &&
        token &&
        options.access.isKnown?.(token)
        ? `t:${createHash("sha256").update(token).digest("hex")}`
        : `ip:${request.ip}`;
    },
    errorResponseBuilder: (_request, context) => ({
      statusCode: context.statusCode,
      ...error("rate_limited", "Too many requests. Try again in a minute."),
    }),
  });
  app.setErrorHandler<ClientFailure>((failure, request, reply) => {
    if (typeof failure.statusCode === "number" && failure.statusCode < 500) {
      const wrapped = failure.error;
      const body =
        typeof wrapped?.code === "string" && typeof wrapped.message === "string"
          ? error(wrapped.code, wrapped.message)
          : error(failure.code || "bad_request", failure.message);
      return reply.code(failure.statusCode).send(body);
    }
    request.log.error({ err: failure }, "Request failed");
    return reply
      .code(500)
      .send(error("internal_error", "Something went wrong on the server."));
  });
  app.setNotFoundHandler((_request, reply) =>
    reply
      .code(404)
      .send(error("not_found", "There's nothing at this address.")),
  );
  const scope = (budgetId: string) => `${options.actualServerUrl}|${budgetId}`;

  async function authorize(
    token: string | undefined,
    budgetId: string,
    reply: FastifyReply,
  ) {
    const access = token
      ? await options.access.check(token, budgetId)
      : "unauthenticated";
    if (access === "allowed") return true;
    const { status, body } = refusals[access];
    await reply.code(status).send(body);
    return false;
  }

  app.get(
    "/extension/v1/health/live",
    {
      config: { rateLimit: false },
      schema: {
        operationId: "getLiveness",
        response: { 200: statusReply, 500: errorSchema },
      },
    },
    async () => ({ status: "ok" }),
  );

  const now = options.now ?? Date.now;
  let readiness: { checkedAt: number; ready: Promise<boolean> } | undefined;
  /** Reuses a check from the last second, so a flood of probes can't tie up the database pool. */
  const ready = () => {
    if (!readiness || now() - readiness.checkedAt >= 1_000) {
      readiness = {
        checkedAt: now(),
        ready: options.store.ping().then(
          () => true,
          () => false,
        ),
      };
    }
    return readiness.ready;
  };

  app.get(
    "/extension/v1/health/ready",
    {
      config: { rateLimit: false },
      schema: {
        operationId: "getReadiness",
        response: { 200: statusReply, 500: errorSchema, 503: errorSchema },
      },
    },
    async (_request, reply) =>
      (await ready())
        ? { status: "ok" }
        : reply
            .code(503)
            .send(
              error(
                "storage_unavailable",
                "Extension storage isn't reachable.",
              ),
            ),
  );

  app.get(
    "/extension/v1/capabilities",
    {
      schema: {
        operationId: "getCapabilities",
        response: {
          200: {
            type: "object",
            properties: {
              apiVersion: { type: "integer" },
              version: { type: "string" },
              commit: { type: ["string", "null"] },
              buildDate: { type: ["string", "null"] },
              features: { type: "array", items: { type: "string" } },
              budgetQuota: {
                type: "object",
                description:
                  "How much extension sync stores for each budget. Writes past it are refused with 413 quota_exceeded.",
                properties: {
                  records: { type: "integer" },
                  bytes: {
                    type: "integer",
                    description:
                      "Total length of every record's iv and ciphertext, as sent in base64.",
                  },
                },
                required: ["records", "bytes"],
              },
            },
            required: [
              "apiVersion",
              "version",
              "commit",
              "buildDate",
              "features",
              "budgetQuota",
            ],
          },
          ...sharedFailures,
        },
      },
    },
    async () => ({
      apiVersion: API_VERSION,
      ...(options.build ?? localBuild()),
      features: ["planning-records", "planning-key"],
      budgetQuota: options.store.quota,
    }),
  );

  app.get<{ Params: { budgetId: string } }>(
    "/extension/v1/budgets/:budgetId/key",
    {
      schema: {
        operationId: "getPlanningKey",
        security: [{ actualToken: [] }],
        params: budgetParams,
        response: {
          200: wrappedKey,
          400: errorSchema,
          401: errorSchema,
          403: errorSchema,
          404: errorSchema,
          ...sharedFailures,
          503: errorSchema,
        },
      },
    },
    async (request, reply) => {
      if (
        !(await authorize(
          request.headers["x-actual-token"] as string | undefined,
          request.params.budgetId,
          reply,
        ))
      )
        return reply;
      const key = await options.store.key(scope(request.params.budgetId));
      return (
        key ??
        reply
          .code(404)
          .send(
            error(
              "key_not_found",
              "No planning key has been shared for this budget.",
            ),
          )
      );
    },
  );

  app.put<{
    Params: { budgetId: string };
    Body: WrappedKey & { expectedKeyId: string | null };
  }>(
    "/extension/v1/budgets/:budgetId/key",
    {
      schema: {
        operationId: "putPlanningKey",
        security: [{ actualToken: [] }],
        params: budgetParams,
        body: {
          ...wrappedKey,
          properties: {
            ...wrappedKey.properties,
            expectedKeyId: { ...keyId, type: ["string", "null"] },
          },
          required: [...wrappedKey.required, "expectedKeyId"],
        },
        response: {
          200: statusReply,
          400: errorSchema,
          401: errorSchema,
          403: errorSchema,
          409: errorSchema,
          ...bodyFailures,
          503: errorSchema,
        },
      },
    },
    async (request, reply) => {
      if (
        !(await authorize(
          request.headers["x-actual-token"] as string | undefined,
          request.params.budgetId,
          reply,
        ))
      )
        return reply;
      const { expectedKeyId, ...key } = request.body;
      return (await options.store.putKey(
        scope(request.params.budgetId),
        key,
        expectedKeyId,
      ))
        ? { status: "stored" }
        : reply
            .code(409)
            .send(
              error(
                "key_conflict",
                "The planning key changed on another device.",
              ),
            );
    },
  );

  app.get<{
    Params: { budgetId: string };
    Querystring: { after?: number; limit?: number; anchor?: string };
  }>(
    "/extension/v1/budgets/:budgetId/changes",
    {
      schema: {
        operationId: "getPlanningChanges",
        security: [{ actualToken: [] }],
        params: budgetParams,
        querystring: {
          type: "object",
          properties: {
            after: { type: "integer", minimum: 0, maximum: MAX_SAFE },
            limit: { type: "integer", minimum: 1, maximum: 500 },
            anchor: { type: "string", pattern: RECORD_ID },
          },
        },
        response: {
          200: {
            type: "object",
            properties: {
              records: { type: "array", items: sealedRecord },
              cursor: { type: "integer" },
              hasMore: { type: "boolean" },
              restored: { type: "boolean" },
              pruned: {
                type: "boolean",
                description:
                  "Deletions newer than `after` were pruned. `restored` is true too; records the device holds but the full feed lacks were deleted.",
              },
            },
            required: ["records", "cursor", "hasMore", "restored", "pruned"],
          },
          400: errorSchema,
          401: errorSchema,
          403: errorSchema,
          ...sharedFailures,
          503: errorSchema,
        },
      },
    },
    async (request, reply) => {
      if (
        !(await authorize(
          request.headers["x-actual-token"] as string | undefined,
          request.params.budgetId,
          reply,
        ))
      )
        return reply;
      return options.store.changes(
        scope(request.params.budgetId),
        request.query.after ?? 0,
        request.query.limit ?? 200,
        request.query.anchor,
      );
    },
  );

  app.put<{
    Params: { budgetId: string; recordId: string };
    Body: RecordWrite;
  }>(
    "/extension/v1/budgets/:budgetId/records/:recordId",
    {
      schema: {
        operationId: "putPlanningRecord",
        security: [{ actualToken: [] }],
        params: {
          type: "object",
          properties: {
            ...budgetParams.properties,
            recordId: { type: "string", pattern: RECORD_ID },
          },
          required: ["budgetId", "recordId"],
        },
        body: {
          type: "object",
          properties: {
            recordType: { type: "string", pattern: "^[a-z_.]{1,64}$" },
            schemaVersion: { type: "integer", minimum: 1, maximum: MAX_INT },
            revision: { type: "integer", minimum: 1, maximum: MAX_SAFE },
            baseRevision: {
              type: ["integer", "null"],
              minimum: 1,
              maximum: MAX_SAFE,
            },
            deleted: {
              type: "boolean",
              description: `A deletion's ciphertext may be at most ${MAX_DELETION_CIPHERTEXT} characters. Deletions don't count toward the budget's quota, but a budget keeps at most its record quota of them and prunes the oldest. Deleting a record the service doesn't hold stores nothing and returns seq 0.`,
            },
            iv: shortBase64,
            ciphertext: base64(MAX_CIPHERTEXT),
          },
          required: [
            "recordType",
            "schemaVersion",
            "revision",
            "baseRevision",
            "deleted",
            "iv",
            "ciphertext",
          ],
        },
        response: {
          200: {
            type: "object",
            properties: { seq: { type: "integer" } },
            required: ["seq"],
          },
          400: errorSchema,
          401: errorSchema,
          403: errorSchema,
          409: {
            type: "object",
            properties: {
              error: errorSchema.properties.error,
              current: { anyOf: [sealedRecord, { type: "null" }] },
            },
            required: ["error", "current"],
          },
          ...bodyFailures,
          503: errorSchema,
        },
      },
    },
    async (request, reply) => {
      if (
        !(await authorize(
          request.headers["x-actual-token"] as string | undefined,
          request.params.budgetId,
          reply,
        ))
      )
        return reply;
      if (
        request.body.deleted &&
        request.body.ciphertext.length > MAX_DELETION_CIPHERTEXT
      )
        return reply
          .code(400)
          .send(
            error("invalid_deletion", "A deletion can't carry record data."),
          );
      const result = await options.store.write(
        scope(request.params.budgetId),
        request.params.recordId,
        request.body,
      );
      if (result.status === "stored") return { seq: result.seq };
      if (result.status === "quota_exceeded")
        return reply
          .code(413)
          .send(
            error(
              "quota_exceeded",
              "This budget has reached its planning storage limit.",
            ),
          );
      return reply.code(409).send({
        ...error("revision_conflict", "This record changed on another device."),
        current: result.current ?? null,
      });
    },
  );

  return app;
}
