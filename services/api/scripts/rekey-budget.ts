// Gives an encrypted budget the key an older or a newer Actual makes: a newer one uses more PBKDF2 rounds and saves them
// as `kdf` in the key's test message. A client only makes its own release's kind, so this repeats its `key-make` steps
// with Node's crypto, whichever kind the budget has now.
//
// `expect-older` and `expect-newer` change nothing and fail when the budget's key is of the other kind.
//
//   node scripts/rekey-budget.ts "<budget name>" older|newer|expect-older|expect-newer
import crypto from "node:crypto";
import process from "node:process";

const url = process.env.ACTUAL_URL ?? "http://localhost:5006";
const password = process.env.ACTUAL_PASSWORD ?? "demo-password";
const budgetPassword = process.env.BUDGET_PASSWORD ?? "budget-secret";
const name = process.argv[2] ?? "Encrypted household, newer key";
const kind = process.argv[3];
const kinds = ["older", "newer", "expect-older", "expect-newer"];
if (!kind || !kinds.includes(kind)) {
  throw new Error(`Say which key: ${kinds.join(", ")}`);
}
const olderIterations = 10_000;
const newerIterations = 220_000;

interface SealedMeta {
  keyId: string;
  algorithm: "aes-256-gcm";
  iv: string;
  authTag: string;
}

const derive = (salt: string, rounds: number) =>
  crypto.pbkdf2Sync(budgetPassword, salt, rounds, 32, "sha512");

function seal(key: Buffer, keyId: string, bytes: Buffer) {
  const iv = crypto.randomBytes(12);
  const cipher = crypto.createCipheriv("aes-256-gcm", key, iv);
  const value = Buffer.concat([cipher.update(bytes), cipher.final()]);
  const meta: SealedMeta = {
    keyId,
    algorithm: "aes-256-gcm",
    iv: iv.toString("base64"),
    authTag: cipher.getAuthTag().toString("base64"),
  };
  return { value, meta };
}

function open(key: Buffer, meta: SealedMeta, bytes: Buffer) {
  const decipher = crypto.createDecipheriv(
    "aes-256-gcm",
    key,
    Buffer.from(meta.iv, "base64"),
    { authTagLength: 16 },
  );
  decipher.setAuthTag(Buffer.from(meta.authTag, "base64"));
  return Buffer.concat([decipher.update(bytes), decipher.final()]);
}

async function request(path: string, init: RequestInit) {
  const response = await fetch(`${url}${path}`, init);
  if (!response.ok) throw new Error(`${path} answered ${response.status}`);
  return response;
}

async function data<T>(path: string, init: RequestInit): Promise<T> {
  return ((await (await request(path, init)).json()) as { data: T }).data;
}

const json = (body: unknown, headers = {}): RequestInit => ({
  method: "POST",
  headers: { "Content-Type": "application/json", ...headers },
  body: JSON.stringify(body),
});

const { token } = await data<{ token: string }>(
  "/account/login",
  json({ loginMethod: "password", password }),
);
const auth = { "x-actual-token": token };
const files = await data<
  { fileId: string; name: string; deleted: number; encryptKeyId?: string }[]
>("/sync/list-user-files", { headers: auth });
const file = files.find((f) => f.name === name && !f.deleted);
if (!file?.encryptKeyId) throw new Error(`No encrypted budget named ${name}`);
const fileId = file.fileId;
const fileHeaders = { ...auth, "x-actual-file-id": fileId };

const oldKey = await data<{ salt: string; test: string }>(
  "/sync/user-get-key",
  json({ fileId }, auth),
);
const { kdf } = JSON.parse(oldKey.test) as { kdf?: { iterations: number } };
if (kind.startsWith("expect-")) {
  const rounds = kind === "expect-newer" ? newerIterations : undefined;
  if (kdf?.iterations !== rounds) {
    throw new Error(`${name}: not the ${kind.slice("expect-".length)} kind`);
  }
  console.log(`${name}: ${kind.slice("expect-".length)} key`);
  process.exit();
}
const info = await data<{ encryptMeta: SealedMeta }>(
  "/sync/get-user-file-info",
  { headers: fileHeaders },
);
const sealed = await request("/sync/download-user-file", {
  headers: fileHeaders,
});
const archive = open(
  derive(oldKey.salt, kdf?.iterations ?? olderIterations),
  info.encryptMeta,
  Buffer.from(await sealed.arrayBuffer()),
);

const keyId = crypto.randomUUID();
const keySalt = crypto.randomBytes(32).toString("base64");
const iterations = kind === "newer" ? newerIterations : olderIterations;
const key = derive(keySalt, iterations);
const test = seal(key, keyId, crypto.randomBytes(48));
const testContent = JSON.stringify({
  ...test,
  value: test.value.toString("base64"),
  ...(kind === "newer" && { kdf: { algorithm: "pbkdf2-sha512", iterations } }),
});
await request(
  "/sync/user-create-key",
  json({ fileId, keyId, keySalt, testContent }, auth),
);
await request("/sync/reset-user-file", json({ fileId }, auth));
const upload = seal(key, keyId, archive);
await request("/sync/upload-user-file", {
  method: "POST",
  headers: {
    ...fileHeaders,
    "x-actual-name": encodeURIComponent(name),
    "x-actual-format": "2",
    "x-actual-encrypt-meta": JSON.stringify(upload.meta),
    "Content-Type": "application/encrypted-file",
  },
  body: new Uint8Array(upload.value),
});
console.log(`rekeyed ${name}: ${kind} key`);
