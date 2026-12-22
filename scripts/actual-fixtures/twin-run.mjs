// Plays the same offline edits on two copies of one budget, with Actual's own client as the offline phone on one and
// Tandem on the other, then checks both ended up the same. See docs/develop/actual-compatibility-tests.md.
//
//   node twin-run.mjs before <state directory>   seeds the twins and makes every edit except Tandem's
//   node twin-run.mjs after <state directory>    lets the last device sync and compares the twins
import {
  CASES,
  GROUPS,
  SCHEDULES,
  seedAmounts,
  TRANSACTIONS,
} from "./twin-cases.mjs";
import assert from "node:assert/strict";
import console from "node:console";
import fs from "node:fs";
import path from "node:path";
import process from "node:process";
import { DatabaseSync } from "node:sqlite";
import { format } from "node:util";

const [command, stateRoot] = process.argv.slice(2);
const password = process.env.ACTUAL_PASSWORD ?? "demo-password";
const budgetPassword = process.env.BUDGET_PASSWORD ?? "budget-secret";
const servers = (process.env.ACTUAL_TWIN_URLS ?? "http://localhost:5006").split(
  " ",
);

const DAY = 24 * 60 * 60 * 1000;
const WEDNESDAY = 0;
const TUESDAY = -1 * DAY;
const MONDAY = -2 * DAY;
const LONG_AGO_THERE = -40 * DAY;
const LONG_AGO = -45 * DAY;
const SEEDED = -50 * DAY;

const RealDate = Date;
let clockOffset = 0;
globalThis.Date = class extends RealDate {
  constructor(...args) {
    if (args.length === 0) super(Date.now());
    else super(...args);
  }
  static now() {
    return RealDate.now() + clockOffset;
  }
};

const realFetch = globalThis.fetch;
let online = true;
globalThis.fetch = (...args) =>
  online ? realFetch(...args) : Promise.reject(new TypeError("fetch failed"));

// Actual's client logs every sync, and an offline one as an error, so its lines only show when a run breaks off.
const say = console.log.bind(console);
const clientLog = [];
for (const level of ["log", "info", "warn", "error"]) {
  console[level] = (...args) => clientLog.push(format(...args));
}
process.on("exit", (code) => {
  if (code !== 0 && !finished) say(clientLog.slice(-200).join("\n"));
});
let finished = false;

// Actual's client keeps the fetch it finds when it loads, so it loads after the one above is in place.
const api =
  await import("../../services/api/node_modules/@actual-app/api/dist/index.js");

// Both runs and Tandem's test have to count from the same month, even when it turns over between them.
const [thisYear, thisMonth] = (
  process.env.ACTUAL_TWIN_MONTH ?? new RealDate().toISOString().slice(0, 7)
)
  .split("-")
  .map(Number);
const monthStart = (offset) =>
  new RealDate(RealDate.UTC(thisYear, thisMonth - 1 + offset, 1));
const month = (offset) => monthStart(offset).toISOString().slice(0, 7);
const twinName = (player, encrypted) =>
  `Twin played by ${player}${encrypted ? ", encrypted" : ""}`;

/** Runs `use` as one device: its own folder, its own time, and always closed again. */
async function device(server, dataDir, offset, use) {
  clockOffset = offset;
  online = true;
  fs.mkdirSync(dataDir, { recursive: true });
  const lib = await api.init({ serverURL: server, password, dataDir });
  const send = async (name, args) => {
    const result = await lib.send(name, args);
    if (result?.error) {
      throw new Error(`${name}: ${JSON.stringify(result.error)}`);
    }
    return result;
  };
  try {
    return await use(send);
  } finally {
    await api.shutdown();
    online = true;
  }
}

async function openTwin(twin) {
  const found = (await api.getBudgets()).find(
    (b) => b.name === twin.name && b.groupId,
  );
  await api.downloadBudget(
    found.groupId,
    twin.encrypted ? { password: budgetPassword } : undefined,
  );
}

async function seed(server, state) {
  const ids = {};
  const id = (name) => ids[name];
  const twins = [false, true]
    .slice(0, server === servers[0] ? 2 : 1)
    .map((encrypted) => ({
      encrypted,
      actual: { name: twinName("Actual", encrypted), encrypted },
      tandem: { name: twinName("Tandem", encrypted), encrypted },
    }));
  await device(server, path.join(state, "seed"), SEEDED, async (send) => {
    for (const { name, cloudFileId } of await api.getBudgets()) {
      if (/^Twin /.test(name)) await send("delete-budget", { cloudFileId });
    }
    await api.runImport("Twin seed", async () => {
      ids.Checking = await api.createAccount({ name: "Checking" }, 500_000);
      for (const [group, categories] of Object.entries(GROUPS)) {
        ids[group] = await api.createCategoryGroup({ name: group });
        for (const name of categories) {
          ids[name] = await api.createCategory({ name, group_id: ids[group] });
        }
      }
      await api.addTransactions(
        ids.Checking,
        TRANSACTIONS.map((notes, i) => ({
          date: `${month(0)}-0${i + 1}`,
          amount: -1_000,
          category: ids["Only the phone"],
          notes,
        })),
      );
    });
    const seeded = (await api.getBudgets()).find((b) => b.name === "Twin seed");
    await api.downloadBudget(seeded.groupId);
    for (const t of await api.getTransactions(
      ids.Checking,
      "2000-01-01",
      "2100-01-01",
    )) {
      if (TRANSACTIONS.includes(t.notes)) ids[t.notes] = t.id;
    }
    ids.Landlord = await api.createPayee({ name: "Landlord" });
    for (const [i, name] of SCHEDULES.entries()) {
      ids[name] = await api.createSchedule({
        name,
        account: ids.Checking,
        payee: ids.Landlord,
        amount: -1_000,
        amountOp: "is",
        date: {
          frequency: "monthly",
          start: `${month(2)}-1${i}`,
          interval: 1,
          patterns: [],
          skipWeekend: false,
          weekendSolveMode: "after",
          endMode: "never",
        },
      });
    }
    await seedAmounts({ api, id, month });
    const local = (await api.getBudgets()).find(
      (b) => b.name === "Twin seed" && b.id,
    );
    for (const { encrypted, actual, tandem } of twins) {
      for (const { name } of [actual, tandem]) {
        await send("duplicate-budget", {
          id: local.id,
          newName: name,
          cloudSync: true,
          open: "copy",
        });
        if (encrypted) await send("key-make", { password: budgetPassword });
      }
    }
  });
  fs.writeFileSync(path.join(state, "ids.json"), JSON.stringify(ids));
  return { ids, twins };
}

const folder = (state, twin, name) => path.join(state, `${twin.name} ${name}`);

async function play(who, cases, send, ids) {
  for (const { name, [who]: edit } of cases) {
    try {
      await edit?.({ api, send, month, id: (key) => ids[key] });
    } catch (error) {
      throw new Error(`${who} could not make its edit for "${name}"`, {
        cause: error,
      });
    }
  }
}

const recent = CASES.filter((c) => !c.longAgo);
const longAgo = CASES.filter((c) => c.longAgo);

/** Downloads the twin, then edits it without a connection, so nothing is sent until the device comes back. */
async function editOffline(server, state, twin, who, ids) {
  const start = LONG_AGO - DAY;
  await device(server, folder(state, twin, who), start, async (send) => {
    await openTwin(twin);
    online = false;
    clockOffset = LONG_AGO;
    await play(who, longAgo, send, ids);
    clockOffset = who === "phone" ? MONDAY : TUESDAY;
    await play(who, recent, send, ids);
  });
}

async function editOnline(server, state, twin, ids) {
  const start = LONG_AGO_THERE;
  await device(server, folder(state, twin, "laptop"), start, async (send) => {
    await openTwin(twin);
    await play("laptop", longAgo, send, ids);
    await api.sync();
    clockOffset = TUESDAY;
    await play("laptop", recent, send, ids);
    await api.sync();
  });
}

const reconnect = (server, state, twin, who) =>
  device(server, folder(state, twin, who), WEDNESDAY, async () => {
    await openTwin(twin);
    await api.sync();
  });

async function before(server, state) {
  const { ids, twins } = await seed(server, state);
  for (const { actual, tandem } of twins) {
    await editOffline(server, state, actual, "phone", ids);
    for (const twin of [actual, tandem]) {
      await editOffline(server, state, twin, "third", ids);
      await editOnline(server, state, twin, ids);
    }
    await reconnect(server, state, actual, "phone");
  }
  fs.writeFileSync(path.join(state, "twins.json"), JSON.stringify(twins));
}

const IGNORED_TABLES = /^(sqlite_|messages_|kvcache|__|schedules_json_paths)/;
const IGNORED_COLUMNS = new Set([
  // Already in the label.
  "notes.id",
  "zero_budgets.id",
  "zero_budgets.month",
  "zero_budgets.category",
  "schedules_next_date.local_next_date_ts",
  "schedules_next_date.base_next_date_ts",
]);
/** Columns Actual reads as JSON, where only the contents matter. */
const JSON_COLUMNS = new Set([
  "rules.conditions",
  "rules.actions",
  "categories.goal_def",
  "categories.template_settings",
]);

/** A row with nothing in it reads the same as no row at all. */
const EMPTY_ROWS = {
  notes: (row) => !row.note,
  zero_budgets: (row) =>
    !row.amount && !row.carryover && row.goal == null && !row.long_goal,
};

const sorted = (value) => {
  if (Array.isArray(value)) return value.map(sorted);
  if (value === null || typeof value !== "object") return value;
  return Object.fromEntries(
    Object.keys(value)
      .sort()
      .map((key) => [key, sorted(value[key])]),
  );
};

/** What a row is called in the results: its name from the seed, with the month counted from this one. */
function labeller(db, ids) {
  const names = new Map(Object.entries(ids).map(([name, id]) => [id, name]));
  for (const s of db.prepare("SELECT id, rule FROM schedules").all()) {
    names.set(s.rule, names.get(s.id));
  }
  for (const n of db
    .prepare("SELECT id, schedule_id FROM schedules_next_date")
    .all()) {
    names.set(n.id, names.get(n.schedule_id));
  }
  const months = new Map();
  for (let offset = -15; offset <= 15; offset++) {
    months.set(month(offset), `month ${offset}`);
    months.set(month(offset).replace("-", ""), `month ${offset}`);
  }
  const label = (table, row) => {
    const name = names.get(row.id);
    if (name !== undefined) return name;
    if (table === "zero_budgets") {
      const category = names.get(row.category) ?? row.category;
      return `${category}, ${months.get(String(row.month)) ?? row.month}`;
    }
    const id = String(row.id);
    return months.get(id.replace(/^budget-/, "")) ?? id;
  };
  const text = (value) => {
    const day = months.get(value.slice(0, 7));
    if (day && /^\d{4}-\d{2}-\d{2}$/.test(value)) {
      return `${day}, day ${value.slice(8)}`;
    }
    return names.get(value) ?? value;
  };
  return { names, label, text };
}

/** A transaction made during the run has an id and a sort order of its own on each twin, so only the rest counts. */
const newTransaction = (row) =>
  JSON.stringify(sorted({ ...row, id: null, sort_order: null }));

const comparable = (field, value, text) => {
  if (value == null || (value === 0 && field.startsWith("zero_budgets."))) {
    return null;
  }
  if (JSON_COLUMNS.has(field)) {
    const named = (_, part) => (typeof part === "string" ? text(part) : part);
    return JSON.stringify(sorted(JSON.parse(value, named)));
  }
  return typeof value === "string" ? text(value) : value;
};

/** Every cell of the budget as a fresh device reads it, by table, column and row. */
async function readTwin(server, state, twin, ids) {
  const dataDir = folder(state, twin, "reader");
  await device(server, dataDir, WEDNESDAY, () => openTwin(twin));
  const [local] = fs
    .readdirSync(dataDir, { withFileTypes: true })
    .filter((entry) => entry.isDirectory());
  const db = new DatabaseSync(path.join(dataDir, local.name, "db.sqlite"), {
    readOnly: true,
  });
  const { names, label, text } = labeller(db, ids);
  const cells = new Map();
  const add = (cell, value) => {
    let name = cell;
    while (cells.has(name)) name = name.replace(/\]$/, ", again]");
    cells.set(name, value);
  };
  const tables = db
    .prepare("SELECT name FROM sqlite_master WHERE type = 'table'")
    .all()
    .map((table) => table.name)
    .filter((table) => !IGNORED_TABLES.test(table));
  for (const table of tables) {
    for (const row of db.prepare(`SELECT * FROM ${table}`).all()) {
      if (EMPTY_ROWS[table]?.(row)) continue;
      if (table === "transactions" && row.schedule && !names.has(row.id)) {
        add(`${table} [${names.get(row.schedule)}]`, newTransaction(row));
        continue;
      }
      for (const [column, value] of Object.entries(row)) {
        const field = `${table}.${column}`;
        if (IGNORED_COLUMNS.has(field)) continue;
        const cell = `${field} [${label(table, row)}]`;
        add(cell, comparable(field, value, text));
      }
    }
  }
  db.close();
  return cells;
}

const matches = (expected, value) =>
  expected instanceof RegExp
    ? expected.test(String(value))
    : expected === value;

function compare(where, actual, tandem) {
  const known = new Map(CASES.flatMap((c) => Object.entries(c.differs ?? {})));
  const pair = (cell) => [actual.get(cell) ?? null, tandem.get(cell) ?? null];
  const different = [...new Set([...actual.keys(), ...tandem.keys()])]
    .filter((cell) => pair(cell)[0] !== pair(cell)[1])
    .sort();
  const unexpected = different.filter(
    (cell) =>
      !known.has(cell) ||
      !known.get(cell).every((value, i) => matches(value, pair(cell)[i])),
  );
  const gone = [...known.keys()].filter((cell) => !different.includes(cell));
  const show = (title, cells) =>
    cells.forEach((cell) =>
      say(
        `${title}  ${cell}\n  Actual: ${pair(cell)[0]}\n  Tandem: ${pair(cell)[1]}`,
      ),
    );
  say(
    `${where}: compared ${actual.size} cells. ${different.length} differ, ${unexpected.length} of them unexpectedly.`,
  );
  show("NEW DIFFERENCE", unexpected);
  show("NO LONGER DIFFERENT, remove it from twin-cases.mjs", gone);
  return unexpected.length + gone.length === 0;
}

async function after(server, state) {
  const ids = JSON.parse(fs.readFileSync(path.join(state, "ids.json"), "utf8"));
  const twins = JSON.parse(
    fs.readFileSync(path.join(state, "twins.json"), "utf8"),
  );
  let same = true;
  for (const { encrypted, actual, tandem } of twins) {
    const cells = [];
    for (const twin of [actual, tandem]) {
      await reconnect(server, state, twin, "third");
      cells.push(await readTwin(server, state, twin, ids));
    }
    const where = `${server}${encrypted ? ", encrypted" : ""}`;
    same = compare(where, ...cells) && same;
  }
  return same;
}

const steps = { before, after };
assert.ok(steps[command] && stateRoot, "Usage: twin-run.mjs before|after DIR");
let passed = true;
for (const [i, server] of servers.entries()) {
  const state = path.join(stateRoot, `server-${i}`);
  passed = (await steps[command](server, state)) !== false && passed;
}
finished = true;
process.exit(passed ? 0 : 1);
