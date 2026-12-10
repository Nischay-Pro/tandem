import { ActualBudgetAccess } from "./actual-access.js";
import { buildApp } from "./app.js";
import { ConfigError, type Environment, parseConfig } from "./config.js";
import { PostgresExtensionStore } from "./store.js";
import pg from "pg";

export type SignalRegistrar = (
  signal: "SIGINT" | "SIGTERM",
  handler: () => void,
) => void;

/** Starts the extension service and closes it cleanly on SIGINT or SIGTERM. */
export const createPool = (url: string) => {
  const pool = new pg.Pool({
    connectionString: url,
    connectionTimeoutMillis: 3_000,
    statement_timeout: 5_000,
  });
  pool.on("error", (error) =>
    process.stderr.write(`Idle database connection failed: ${error.message}\n`),
  );
  return pool;
};

export async function run(
  environment: Environment,
  onSignal: SignalRegistrar,
  poolFor = createPool,
) {
  const config = parseConfig(environment);
  const store = new PostgresExtensionStore(
    poolFor(config.databaseUrl),
    config.quota,
  );
  await store.ensureSchema();
  const boundServerUrl = await store.bindServer(config.actualServerUrl);
  if (boundServerUrl !== config.actualServerUrl) {
    await store.close();
    throw new ConfigError(
      `This database belongs to the Actual server at ${boundServerUrl}, but ACTUAL_SERVER_URL is ${config.actualServerUrl}. Set ACTUAL_SERVER_URL back, or use a new database.`,
    );
  }
  const app = await buildApp({
    store,
    access: new ActualBudgetAccess(config.actualServerUrl),
    actualServerUrl: config.actualServerUrl,
    trustProxy: config.trustProxy,
    build: config.build,
    logger: true,
  });
  try {
    await app.listen({ host: config.host, port: config.port });
  } catch (error) {
    await app.close().finally(() => store.close());
    throw error;
  }
  const stop = () => {
    void app
      .close()
      .finally(() => store.close())
      .catch((error: Error) =>
        process.stderr.write(`Shutdown failed: ${error.message}\n`),
      );
  };
  onSignal("SIGINT", stop);
  onSignal("SIGTERM", stop);
  return app;
}
