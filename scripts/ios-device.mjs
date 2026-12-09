#!/usr/bin/env node

import { client, tokenFromEnv } from "./app-store-connect.mjs";
import console from "node:console";
import process from "node:process";
import { fileURLToPath } from "node:url";

export const DEVICE_NAME = "Tandem test iPad";
export const API_CERTIFICATE_NAME = "Created via API";

export async function registerDevice(call, udid, log = console.log) {
  if (!/^[0-9A-Fa-f-]{25,40}$/.test(udid)) {
    throw new Error("IOS_DEVICE_UDID isn't a device identifier.");
  }
  const found = await call(
    "GET",
    `/devices?filter[udid]=${encodeURIComponent(udid)}&limit=1`,
  );
  if (found.status !== 200) {
    throw new Error(`Listing devices failed with ${found.status}.`);
  }
  const device = found.json.data[0];
  if (device) {
    if (device.attributes.status !== "ENABLED") {
      throw new Error("The test device is registered but disabled.");
    }
    log("The test device is already registered.");
    return false;
  }
  const created = await call("POST", "/devices", {
    data: {
      type: "devices",
      attributes: { name: DEVICE_NAME, platform: "IOS", udid },
    },
  });
  if (created.status !== 201) {
    throw new Error(
      `Registering the test device failed with ${created.status}.`,
    );
  }
  log("Registered the test device.");
  return true;
}

export async function revokeStaleDevelopmentCertificates(
  call,
  log = console.log,
) {
  const listed = await call(
    "GET",
    "/certificates?filter[certificateType]=DEVELOPMENT&limit=200",
  );
  if (listed.status !== 200) {
    throw new Error(`Listing certificates failed with ${listed.status}.`);
  }
  const stale = listed.json.data.filter(
    (certificate) =>
      certificate.attributes.displayName === API_CERTIFICATE_NAME,
  );
  for (const certificate of stale) {
    const revoked = await call("DELETE", `/certificates/${certificate.id}`);
    if (revoked.status !== 204) {
      throw new Error(`Revoking a certificate failed with ${revoked.status}.`);
    }
  }
  log(
    `Revoked ${stale.length} development certificate(s) left by earlier builds.`,
  );
  return stale.length;
}

if (process.argv[1] === fileURLToPath(import.meta.url)) {
  const call = client(globalThis.fetch, tokenFromEnv());
  await registerDevice(call, process.env.IOS_DEVICE_UDID ?? "");
  await revokeStaleDevelopmentCertificates(call);
}
