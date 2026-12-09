import { Buffer } from "node:buffer";
import { createPrivateKey, sign } from "node:crypto";
import process from "node:process";

export const API = "https://api.appstoreconnect.apple.com/v1";
export const BUNDLE_ID = "app.tandemforactual.ios";
const TOKEN_LIFETIME_SECONDS = 15 * 60;
const TOKEN_REFRESH_SECONDS = 10 * 60;

function base64url(value) {
  return Buffer.from(value).toString("base64url");
}

function signToken({ keyId, issuerId, privateKey }, nowSeconds) {
  const header = base64url(
    JSON.stringify({ alg: "ES256", kid: keyId, typ: "JWT" }),
  );
  const claims = base64url(
    JSON.stringify({
      iss: issuerId,
      iat: nowSeconds,
      exp: nowSeconds + TOKEN_LIFETIME_SECONDS,
      aud: "appstoreconnect-v1",
    }),
  );
  const signature = sign("sha256", Buffer.from(`${header}.${claims}`), {
    key: createPrivateKey(privateKey),
    dsaEncoding: "ieee-p1363",
  });
  return `${header}.${claims}.${base64url(signature)}`;
}

export function tokenSource(makeToken, now = Date.now) {
  let token;
  let issuedAt = -Infinity;
  return () => {
    const seconds = Math.floor(now() / 1000);
    if (seconds - issuedAt >= TOKEN_REFRESH_SECONDS) {
      token = makeToken(seconds);
      issuedAt = seconds;
    }
    return token;
  };
}

export function tokenFromEnv(env = process.env) {
  const credentials = {
    keyId: env.ASC_KEY_ID,
    issuerId: env.ASC_ISSUER_ID,
    privateKey: Buffer.from(env.ASC_KEY_P8_BASE64, "base64"),
  };
  return tokenSource((seconds) => signToken(credentials, seconds));
}

export function client(fetch, getToken) {
  return async (method, path, body) => {
    const response = await fetch(`${API}${path}`, {
      method,
      headers: {
        authorization: `Bearer ${getToken()}`,
        ...(body ? { "content-type": "application/json" } : {}),
      },
      body: body ? JSON.stringify(body) : undefined,
    });
    const text = await response.text();
    return { status: response.status, json: text ? JSON.parse(text) : null };
  };
}

export async function find(call, path) {
  const { status, json } = await call("GET", path);
  if (status !== 200) {
    throw new Error(`GET ${path} failed with ${status}.`);
  }
  return json.data[0];
}

export function findApp(call) {
  return find(
    call,
    `/apps?filter[bundleId]=${encodeURIComponent(BUNDLE_ID)}&limit=1`,
  );
}
