import { ConfigError, localBuild, parseConfig } from "../src/config.js";
import { describe, expect, it } from "vitest";

const base = {
  DATABASE_URL: "postgresql://db",
  ACTUAL_SERVER_URL: "https://actual.example/",
};

describe("config", () => {
  it("reads defaults and normalizes the Actual address", () => {
    expect(parseConfig(base)).toEqual({
      host: "0.0.0.0",
      port: 19753,
      databaseUrl: "postgresql://db",
      actualServerUrl: "https://actual.example",
      trustProxy: false,
      build: localBuild(),
      quota: { messages: 500_000, bytes: 2_147_483_648 },
    });
    expect(
      parseConfig({
        ...base,
        TANDEM_VERSION: " 2026.12.4 ",
        TANDEM_COMMIT: "0123456789ab",
        TANDEM_BUILD_DATE: "2026-12-06",
      }).build,
    ).toEqual({
      version: "2026.12.4",
      commit: "0123456789ab",
      buildDate: "2026-12-06",
    });
    expect(
      parseConfig({ ...base, TANDEM_VERSION: " ", TANDEM_COMMIT: "" }).build,
    ).toEqual(localBuild());
    expect(localBuild(new Date("2026-12-31T23:59:59Z"))).toEqual({
      version: "2026.12.0-local",
      commit: null,
      buildDate: null,
    });
    expect(localBuild(new Date("2027-01-01T00:00:00Z")).version).toBe(
      "2027.1.0-local",
    );
    expect(parseConfig({ ...base, TRUST_PROXY: " true " }).trustProxy).toBe(
      true,
    );
    expect(parseConfig({ ...base, TRUST_PROXY: "false" }).trustProxy).toBe(
      false,
    );
    expect(parseConfig({ ...base, TRUST_PROXY: "172.18.0.1" }).trustProxy).toBe(
      "172.18.0.1",
    );
    expect(
      parseConfig({ ...base, HOST: "127.0.0.1", PORT: "8080" }),
    ).toMatchObject({ host: "127.0.0.1", port: 8080 });
  });

  it("normalizes equivalent spellings of the Actual address to one value", () => {
    for (const spelling of [
      "https://actual.example",
      "HTTPS://Actual.Example/",
      "https://actual.example:443//",
    ]) {
      expect(
        parseConfig({ ...base, ACTUAL_SERVER_URL: spelling }).actualServerUrl,
      ).toBe("https://actual.example");
    }
    expect(
      parseConfig({ ...base, ACTUAL_SERVER_URL: "http://Host:80/actual/" })
        .actualServerUrl,
    ).toBe("http://host/actual");
    expect(
      parseConfig({ ...base, ACTUAL_SERVER_URL: "http://host:5006" })
        .actualServerUrl,
    ).toBe("http://host:5006");
  });

  it("reads each budget's storage quota", () => {
    expect(
      parseConfig({
        ...base,
        TANDEM_BUDGET_MAX_MESSAGES: " 50000 ",
        TANDEM_BUDGET_MAX_BYTES: "1342177280",
      }).quota,
    ).toEqual({ messages: 50_000, bytes: 1_342_177_280 });
    expect(
      parseConfig({
        ...base,
        TANDEM_BUDGET_MAX_MESSAGES: "",
        TANDEM_BUDGET_MAX_BYTES: " ",
      }).quota,
    ).toEqual({ messages: 500_000, bytes: 2_147_483_648 });
    for (const value of ["0", "-5", "1.5", "1e9", "lots", "9007199254740993"]) {
      expect(() =>
        parseConfig({ ...base, TANDEM_BUDGET_MAX_MESSAGES: value }),
      ).toThrow("TANDEM_BUDGET_MAX_MESSAGES must be a whole number above 0.");
      expect(() =>
        parseConfig({ ...base, TANDEM_BUDGET_MAX_BYTES: value }),
      ).toThrow("TANDEM_BUDGET_MAX_BYTES must be a whole number above 0.");
    }
  });

  it("explains what is missing or wrong", () => {
    expect(() => parseConfig({})).toThrow(ConfigError);
    expect(() => parseConfig({ DATABASE_URL: "x" })).toThrow(
      "ACTUAL_SERVER_URL is required.",
    );
    expect(() =>
      parseConfig({ ...base, ACTUAL_SERVER_URL: "not a url" }),
    ).toThrow("must be a URL");
    expect(() =>
      parseConfig({ ...base, ACTUAL_SERVER_URL: "ftp://actual" }),
    ).toThrow("http or https");
    expect(() =>
      parseConfig({ ...base, ACTUAL_SERVER_URL: "https://actual?x=1" }),
    ).toThrow("query or fragment");
    expect(() =>
      parseConfig({ ...base, ACTUAL_SERVER_URL: "https://actual#x" }),
    ).toThrow("query or fragment");
    expect(() => parseConfig({ ...base, PORT: "0" })).toThrow("PORT");
    expect(() => parseConfig({ ...base, PORT: "abc" })).toThrow("PORT");
  });
});
