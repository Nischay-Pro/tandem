import {
  API_CERTIFICATE_NAME,
  DEVICE_NAME,
  registerDevice,
  revokeStaleDevelopmentCertificates,
} from "./ios-device.mjs";
import assert from "node:assert/strict";
import test from "node:test";

const UDID = "00000000-0000000000000000";

function fake(routes) {
  const calls = [];
  const call = async (method, path, body) => {
    calls.push({ method, path, body });
    const reply = routes[`${method} ${path.split("?")[0]}`];
    if (!reply) {
      throw new Error(`Unexpected ${method} ${path}`);
    }
    return typeof reply === "function" ? reply(path) : reply;
  };
  return { call, calls };
}

const quiet = () => {};

test("registers the device when it isn't known", async () => {
  const { call, calls } = fake({
    "GET /devices": { status: 200, json: { data: [] } },
    "POST /devices": { status: 201, json: {} },
  });
  assert.equal(await registerDevice(call, UDID, quiet), true);
  assert.deepEqual(calls[1].body.data.attributes, {
    name: DEVICE_NAME,
    platform: "IOS",
    udid: UDID,
  });
});

test("leaves a registered device alone", async () => {
  const { call, calls } = fake({
    "GET /devices": {
      status: 200,
      json: { data: [{ id: "d", attributes: { status: "ENABLED" } }] },
    },
  });
  assert.equal(await registerDevice(call, UDID, quiet), false);
  assert.equal(calls.length, 1);
});

test("refuses a disabled device, a bad identifier and API errors", async () => {
  const disabled = fake({
    "GET /devices": {
      status: 200,
      json: { data: [{ id: "d", attributes: { status: "DISABLED" } }] },
    },
  });
  await assert.rejects(registerDevice(disabled.call, UDID, quiet), /disabled/);
  await assert.rejects(
    registerDevice(disabled.call, "nope", quiet),
    /identifier/,
  );
  const listFails = fake({ "GET /devices": { status: 403 } });
  await assert.rejects(registerDevice(listFails.call, UDID, quiet), /403/);
  const addFails = fake({
    "GET /devices": { status: 200, json: { data: [] } },
    "POST /devices": { status: 409 },
  });
  await assert.rejects(registerDevice(addFails.call, UDID, quiet), /409/);
});

test("revokes only development certificates made through the API", async () => {
  const { call, calls } = fake({
    "GET /certificates": {
      status: 200,
      json: {
        data: [
          { id: "a", attributes: { displayName: API_CERTIFICATE_NAME } },
          { id: "b", attributes: { displayName: "Someone's Mac" } },
        ],
      },
    },
    "DELETE /certificates/a": { status: 204 },
  });
  assert.equal(await revokeStaleDevelopmentCertificates(call, quiet), 1);
  assert.deepEqual(
    calls.map((c) => `${c.method} ${c.path.split("?")[0]}`),
    ["GET /certificates", "DELETE /certificates/a"],
  );
});

test("certificate API errors stop the build", async () => {
  const listFails = fake({ "GET /certificates": { status: 500 } });
  await assert.rejects(
    revokeStaleDevelopmentCertificates(listFails.call, quiet),
    /500/,
  );
  const revokeFails = fake({
    "GET /certificates": {
      status: 200,
      json: {
        data: [{ id: "a", attributes: { displayName: API_CERTIFICATE_NAME } }],
      },
    },
    "DELETE /certificates/a": { status: 403 },
  });
  await assert.rejects(
    revokeStaleDevelopmentCertificates(revokeFails.call, quiet),
    /403/,
  );
});
