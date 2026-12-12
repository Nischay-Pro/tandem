import type { BudgetAccess } from "./actual-access.js";
import { type BuildInfo, localBuild } from "./config.js";
import type { ExtensionStore, SealedMessage, WrappedKey } from "./store.js";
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

export const API_VERSION = 1;
const MAX_CIPHERTEXT = 65_536;
const MAX_MESSAGES = 500;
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
const sealedMessage = {
  type: "object",
  properties: {
    timestamp: {
      type: "string",
      description:
        "The hybrid logical clock timestamp the device stamped the change with, in Actual's format.",
      pattern:
        "^\\d{4}-\\d{2}-\\d{2}T\\d{2}:\\d{2}:\\d{2}\\.\\d{3}Z-[0-9A-F]{4}-[0-9a-f]{16}$",
    },
    cell: {
      type: "string",
      description:
        "An opaque id for the record field the change is for, derived with the planning key.",
      pattern: "^[0-9a-f]{32}$",
    },
    iv: shortBase64,
    ciphertext: { ...base64(MAX_CIPHERTEXT), minLength: 1 },
  },
  required: ["timestamp", "cell", "iv", "ciphertext"],
  additionalProperties: false,
} as const;
const storedMessage = {
  type: "object",
  properties: {
    timestamp: { type: "string" },
    cell: { type: "string" },
    iv: { type: "string" },
    ciphertext: { type: "string" },
    seq: { type: "integer" },
  },
  required: ["timestamp", "cell", "iv", "ciphertext", "seq"],
} as const;
const merkleHash = {
  type: "integer",
  description:
    "The XOR of the MurmurHash3 of every stored message's timestamp, the root of Actual's Merkle trie over them. A device that holds the same messages has the same hash.",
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
const keyChange = {
  ...wrappedKey,
  properties: {
    ...wrappedKey.properties,
    expectedKeyId: { ...keyId, type: ["string", "null"] },
  },
  required: [...wrappedKey.required, "expectedKeyId"],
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
const keyConflict = error(
  "key_conflict",
  "The planning key changed on another device.",
);
const keyConflictSchema = {
  type: "object",
  properties: {
    ...errorSchema.properties,
    currentKeyId: { type: ["string", "null"] },
  },
  required: ["error", "currentKeyId"],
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
 * Tandem's optional extension sync: it stores planning changes the device has already sealed, so a budget's planning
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
          "Optional encrypted sync for Tandem planning data, as per-field messages stamped with a hybrid logical clock like Actual's own sync. Budget data syncs with Actual directly.",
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
                  "How much extension sync stores for each budget. Sends past it are refused with 413 quota_exceeded.",
                properties: {
                  messages: { type: "integer" },
                  bytes: {
                    type: "integer",
                    description:
                      "Total length of every stored message's iv and ciphertext, as sent in base64.",
                  },
                },
                required: ["messages", "bytes"],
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
      features: ["planning-messages", "planning-key", "planning-key-reset"],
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
        description:
          "Shares the budget's wrapped planning key. Replacing it with a different key drops every stored message, which the old key sealed; the device that replaced it sends them again under the new one.",
        security: [{ actualToken: [] }],
        params: budgetParams,
        body: keyChange,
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
        : reply.code(409).send(keyConflict);
    },
  );

  app.post<{
    Params: { budgetId: string };
    Body: WrappedKey & { expectedKeyId: string | null };
  }>(
    "/extension/v1/budgets/:budgetId/key/reset",
    {
      schema: {
        operationId: "resetPlanningKey",
        description:
          "Starts the budget's planning sync over when no device can unwrap its planning key any more: replaces the wrapped key and drops every stored message. Like putPlanningKey it needs an Actual session that can open the budget and the current key id, which getPlanningKey returns, so two devices starting over at once can't both win. A refusal names the key id the service holds instead. Devices still holding the old key can no longer unwrap the shared one and ask for the new recovery key.",
        security: [{ actualToken: [] }],
        params: budgetParams,
        body: keyChange,
        response: {
          200: statusReply,
          400: errorSchema,
          401: errorSchema,
          403: errorSchema,
          409: keyConflictSchema,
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
      const change = await options.store.resetKey(
        scope(request.params.budgetId),
        key,
        expectedKeyId,
      );
      if (!change.done)
        return reply
          .code(409)
          .send({ ...keyConflict, currentKeyId: change.currentKeyId });
      request.log.info("Planning key reset");
      return { status: "reset" };
    },
  );

  app.get<{
    Params: { budgetId: string };
    Querystring: { after?: number; limit?: number };
  }>(
    "/extension/v1/budgets/:budgetId/messages",
    {
      schema: {
        operationId: "getPlanningMessages",
        description:
          "Pages through the budget's planning messages in the order the service stored them. Only each cell's newest message is kept, so a device that starts from 0 gets the current state without the edits it replaced.",
        security: [{ actualToken: [] }],
        params: budgetParams,
        querystring: {
          type: "object",
          properties: {
            after: { type: "integer", minimum: 0, maximum: MAX_SAFE },
            limit: { type: "integer", minimum: 1, maximum: MAX_MESSAGES },
          },
        },
        response: {
          200: {
            type: "object",
            properties: {
              messages: { type: "array", items: storedMessage },
              cursor: { type: "integer" },
              hasMore: { type: "boolean" },
              hash: merkleHash,
            },
            required: ["messages", "cursor", "hasMore", "hash"],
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
      return options.store.messages(
        scope(request.params.budgetId),
        request.query.after ?? 0,
        request.query.limit ?? 200,
      );
    },
  );

  app.post<{
    Params: { budgetId: string };
    Body: { messages: SealedMessage[] };
  }>(
    "/extension/v1/budgets/:budgetId/messages",
    {
      schema: {
        operationId: "sendPlanningMessages",
        description:
          "Stores sealed planning messages. A message older than the one held for its cell, or one already stored, is dropped, so sending the same messages again is safe. The whole request is refused when it would take the budget past its quota.",
        security: [{ actualToken: [] }],
        params: budgetParams,
        body: {
          type: "object",
          properties: {
            messages: {
              type: "array",
              minItems: 1,
              maxItems: MAX_MESSAGES,
              items: sealedMessage,
            },
          },
          required: ["messages"],
        },
        response: {
          200: {
            type: "object",
            properties: {
              stored: {
                type: "integer",
                description: "How many messages won their cell.",
              },
              hash: merkleHash,
            },
            required: ["stored", "hash"],
          },
          400: errorSchema,
          401: errorSchema,
          403: errorSchema,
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
      const result = await options.store.send(
        scope(request.params.budgetId),
        request.body.messages,
      );
      if (result.status === "stored")
        return { stored: result.stored, hash: result.hash };
      return reply
        .code(413)
        .send(
          error(
            "quota_exceeded",
            "This budget has reached its planning storage limit.",
          ),
        );
    },
  );

  return app;
}
