import { createPool, run } from "../src/main.js";
import { describe, expect, it, vi } from "vitest";

describe("startup", () => {
  it("bootstraps the schema, listens and stops on a signal", async () => {
    const query = vi.fn((sql: string, values?: string[]) =>
      Promise.resolve({
        rows: sql.includes("INSERT INTO extension_server")
          ? [{ actual_server_url: values![0] }]
          : [],
      }),
    );
    const end = vi.fn().mockResolvedValue(undefined);
    const handlers = new Map<string, () => void>();
    const app = await run(
      {
        DATABASE_URL: "postgresql://db",
        ACTUAL_SERVER_URL: "https://actual.example",
        HOST: "127.0.0.1",
        PORT: "39847",
        TANDEM_VERSION: "2026.12.5-nightly.412",
        TANDEM_BUDGET_MAX_BYTES: "4096",
      },
      (signal, handler) => handlers.set(signal, handler),
      () => ({ query, end }) as never,
    );
    expect(query).toHaveBeenCalledWith(
      expect.stringContaining("CREATE TABLE IF NOT EXISTS planning_messages"),
    );
    expect(query).toHaveBeenCalledWith(
      expect.stringContaining("INSERT INTO extension_server"),
      ["https://actual.example"],
    );
    expect([...handlers.keys()]).toEqual(["SIGINT", "SIGTERM"]);
    const capabilities = (
      await app.inject({ url: "/extension/v1/capabilities" })
    ).json();
    expect(capabilities.version).toBe("2026.12.5-nightly.412");
    expect(capabilities.budgetQuota).toEqual({
      messages: 500_000,
      bytes: 4096,
    });
    handlers.get("SIGTERM")!();
    await vi.waitFor(() => expect(end).toHaveBeenCalled());
    await expect(run({}, () => undefined)).rejects.toThrow("DATABASE_URL");
    const pool = createPool("postgresql://user@127.0.0.1:1/db");
    expect(pool.options).toMatchObject({
      connectionString: "postgresql://user@127.0.0.1:1/db",
      connectionTimeoutMillis: 3_000,
      statement_timeout: 5_000,
    });
    const stderr = vi
      .spyOn(process.stderr, "write")
      .mockImplementation(() => true);
    pool.emit("error", new Error("connection reset"));
    expect(stderr).toHaveBeenCalledWith(
      "Idle database connection failed: connection reset\n",
    );
    stderr.mockRestore();
    await pool.end();
  });

  it("refuses to start against a different Actual server than the database belongs to", async () => {
    const query = vi.fn((sql: string) =>
      Promise.resolve({
        rows: sql.includes("INSERT INTO extension_server")
          ? [{ actual_server_url: "https://old.example" }]
          : [],
      }),
    );
    const end = vi.fn().mockResolvedValue(undefined);
    await expect(
      run(
        {
          DATABASE_URL: "postgresql://db",
          ACTUAL_SERVER_URL: "https://new.example/",
        },
        () => undefined,
        () => ({ query, end }) as never,
      ),
    ).rejects.toThrow(
      "This database belongs to the Actual server at https://old.example, but ACTUAL_SERVER_URL is https://new.example.",
    );
    expect(end).toHaveBeenCalled();
  });

  it("closes the database when the server can't listen", async () => {
    const query = vi.fn((sql: string, values?: string[]) =>
      Promise.resolve({
        rows: sql.includes("INSERT INTO extension_server")
          ? [{ actual_server_url: values![0] }]
          : [],
      }),
    );
    const end = vi.fn().mockResolvedValue(undefined);
    await expect(
      run(
        {
          DATABASE_URL: "postgresql://db",
          ACTUAL_SERVER_URL: "https://actual.example",
          HOST: "256.0.0.1",
          PORT: "39849",
        },
        () => undefined,
        () => ({ query, end }) as never,
      ),
    ).rejects.toThrow();
    expect(end).toHaveBeenCalled();
  });

  it("closes the database and reports a failed shutdown", async () => {
    const query = vi.fn((sql: string, values?: string[]) =>
      Promise.resolve({
        rows: sql.includes("INSERT INTO extension_server")
          ? [{ actual_server_url: values![0] }]
          : [],
      }),
    );
    const end = vi.fn().mockRejectedValue(new Error("pool gone"));
    const handlers = new Map<string, () => void>();
    const app = await run(
      {
        DATABASE_URL: "postgresql://db",
        ACTUAL_SERVER_URL: "https://actual.example",
        HOST: "127.0.0.1",
        PORT: "39848",
      },
      (signal, handler) => handlers.set(signal, handler),
      () => ({ query, end }) as never,
    );
    vi.spyOn(app, "close").mockRejectedValue(new Error("still busy"));
    const stderr = vi
      .spyOn(process.stderr, "write")
      .mockImplementation(() => true);
    handlers.get("SIGINT")!();
    await vi.waitFor(() =>
      expect(stderr).toHaveBeenCalledWith("Shutdown failed: pool gone\n"),
    );
    expect(end).toHaveBeenCalled();
    stderr.mockRestore();
    vi.mocked(app.close).mockRestore();
    await app.close();
  });
});
