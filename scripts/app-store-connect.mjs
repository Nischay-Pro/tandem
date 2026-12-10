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
    let json = null;
    try {
      json = text ? JSON.parse(text) : null;
    } catch {
      if (response.status >= 200 && response.status < 300) {
        throw new Error(
          `${method} ${path} returned a response that isn't JSON.`,
        );
      }
    }
    return { status: response.status, json };
  };
}

export async function find(call, path) {
  return expect(await call("GET", path), [200], `GET ${path}`).data[0];
}

export function findApp(call) {
  return find(
    call,
    `/apps?filter[bundleId]=${encodeURIComponent(BUNDLE_ID)}&limit=1`,
  );
}

export const EDITABLE_STATES = [
  "PREPARE_FOR_SUBMISSION",
  "DEVELOPER_REJECTED",
  "REJECTED",
  "METADATA_REJECTED",
  "INVALID_BINARY",
];
export const WHATS_NEW_LIMIT = 4000;
export const DEFAULT_WHATS_NEW = "Bug fixes and improvements.";

export function versionState(appStoreVersion) {
  const { appVersionState, appStoreState } = appStoreVersion.attributes;
  return appVersionState ?? appStoreState;
}

export function apiErrors(result) {
  return (result.json?.errors ?? [])
    .map((error) => error.detail ?? error.title ?? error.code)
    .filter(Boolean)
    .join(" ");
}

export function expect(result, statuses, what) {
  if (!statuses.includes(result.status)) {
    const errors = apiErrors(result);
    throw new Error(
      `${what} failed with ${result.status}${errors ? `: ${errors}` : "."}`,
    );
  }
  return result.json;
}

export async function appStoreVersion(call, appId, version) {
  const versions = `/apps/${appId}/appStoreVersions?filter[platform]=IOS`;
  const existing = await find(
    call,
    `${versions}&filter[versionString]=${encodeURIComponent(version)}&limit=1`,
  );
  if (existing) {
    return existing;
  }
  const editable = await find(
    call,
    `${versions}&filter[appStoreState]=${EDITABLE_STATES.join(",")}&limit=1`,
  );
  if (editable) {
    const renamed = await call("PATCH", `/appStoreVersions/${editable.id}`, {
      data: {
        type: "appStoreVersions",
        id: editable.id,
        attributes: { versionString: version, releaseType: "MANUAL" },
      },
    });
    return expect(renamed, [200], `Renaming App Store version ${editable.id}`)
      .data;
  }
  const created = await call("POST", "/appStoreVersions", {
    data: {
      type: "appStoreVersions",
      attributes: {
        platform: "IOS",
        versionString: version,
        releaseType: "MANUAL",
      },
      relationships: { app: { data: { type: "apps", id: appId } } },
    },
  });
  return expect(created, [201], `Creating App Store version ${version}`).data;
}

export function fitLines(text, limit = WHATS_NEW_LIMIT) {
  let kept = "";
  for (const line of (text.trim() || DEFAULT_WHATS_NEW).split("\n")) {
    const next = kept ? `${kept}\n${line}` : line;
    if (next.length > limit) {
      break;
    }
    kept = next;
  }
  return kept;
}

export function rejectsWhatsNew(result) {
  return (
    result.status === 409 &&
    (result.json?.errors ?? []).some((error) =>
      error.source?.pointer?.includes("whatsNew"),
    )
  );
}

export async function fillWhatsNew(call, versionId, text, log) {
  const path = `/appStoreVersions/${versionId}/appStoreVersionLocalizations?limit=50`;
  const localizations = expect(
    await call("GET", path),
    [200],
    "Reading the App Store version text",
  ).data;
  for (const localization of localizations) {
    if (localization.attributes.whatsNew?.trim()) {
      continue;
    }
    const saved = await call(
      "PATCH",
      `/appStoreVersionLocalizations/${localization.id}`,
      {
        data: {
          type: "appStoreVersionLocalizations",
          id: localization.id,
          attributes: { whatsNew: fitLines(text) },
        },
      },
    );
    if (rejectsWhatsNew(saved)) {
      log("This is the first App Store version, which has no What's New.");
      return;
    }
    expect(
      saved,
      [200],
      `Setting What's New for ${localization.attributes.locale}`,
    );
  }
}
