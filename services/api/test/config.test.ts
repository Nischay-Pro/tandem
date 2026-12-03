import { ConfigError, parseConfig } from "../src/config.js";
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
      build: { version: "dev", commit: null, buildDate: null },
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
    ).toEqual({ version: "dev", commit: null, buildDate: null });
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
