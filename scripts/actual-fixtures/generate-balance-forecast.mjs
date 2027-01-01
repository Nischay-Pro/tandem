// Loads a made-up budget into Actual and records what its balance forecast cards draw: the forecast from the pinned
// @actual-app/api, and the card's date range and chart from the desktop client's own source. Run with TZ=UTC from the
// repository root.
import { Buffer } from "node:buffer";
import console from "node:console";
import crypto from "node:crypto";
import fs from "node:fs";
import { registerHooks, stripTypeScriptTypes } from "node:module";
import os from "node:os";
import path from "node:path";
import process from "node:process";
import { fileURLToPath, pathToFileURL, URL } from "node:url";

if (process.env.TZ !== "UTC") throw new Error("Run with TZ=UTC");

const TODAY = "2026-12-17";
const RealDate = Date;
const started = RealDate.now();
const fixed = RealDate.parse(`${TODAY}T12:00:00Z`);
globalThis.Date = class extends RealDate {
  constructor(...args) {
    if (args.length === 0) super(fixed + (RealDate.now() - started));
    else super(...args);
  }

  static now() {
    return fixed + (RealDate.now() - started);
  }
};

const apiDir = fs.realpathSync(
  new URL("../../services/api/node_modules/@actual-app/api", import.meta.url),
);
const { version } = JSON.parse(
  fs.readFileSync(path.join(apiDir, "package.json"), "utf8"),
);
const coreDir = path.join(apiDir, "..", "core");

// The card's code isn't published to npm, so it is read from Actual's repository. It runs here, so each release names
// its commit and the SHA-256 of every file, and a file that differs stops the script before anything runs.
const releases = {
  "26.12.0": {
    commit: "50f3cd0c43cf728ea6d3902bc0b71db97b7cd237",
    files: {
      "reports/balanceForecastChartData.ts":
        "1f0d141c9cf665ac5d07d7bd9b64407fef3c93cdff93b52fa6dc637bf800e8e3",
      "reports/balanceForecastRange.ts":
        "14e6b15dbfd04164561082aef6d74e88d90bfbc6f99777ef9167affec05fd320",
      "reportRanges.ts":
        "9e5ffefedcb486c6d165a29d745df8f6299c33582718c591c5cdf5b6347b1ee7",
    },
  },
  "27.1.0": {
    commit: "c48ca7a8de21d94e6e23f36ea536993189a5132f",
    files: {
      "reports/balanceForecastChartData.ts":
        "1f0d141c9cf665ac5d07d7bd9b64407fef3c93cdff93b52fa6dc637bf800e8e3",
      "reports/balanceForecastRange.ts":
        "14e6b15dbfd04164561082aef6d74e88d90bfbc6f99777ef9167affec05fd320",
      "reportRanges.ts":
        "a324058f220b6cfb20b636f74a27d245d8a3c4ca122a826e87922280f7422a2f",
    },
  },
};
const release = releases[version];
if (!release) throw new Error(`Add Actual ${version} and its file hashes`);
const reports = "packages/desktop-client/src/components/reports";
const sources = new Map();
for (const [file, sha256] of Object.entries(release.files)) {
  const response = await globalThis.fetch(
    `https://raw.githubusercontent.com/actualbudget/actual/${release.commit}/${reports}/${file}`,
  );
  if (!response.ok) throw new Error(`${file}: HTTP ${response.status}`);
  const bytes = Buffer.from(await response.arrayBuffer());
  const found = crypto.createHash("sha256").update(bytes).digest("hex");
  if (found !== sha256) {
    throw new Error(`${file}: SHA-256 is ${found}, expected ${sha256}`);
  }
  sources.set(`actual:${file}`, bytes.toString("utf8"));
}

const core = pathToFileURL(`${coreDir}/`).href;
const shared = (name) => `${core}src/shared/${name}.ts`;
registerHooks({
  resolve(specifier, context, nextResolve) {
    const parent = context.parentURL ?? "";
    const found = (url) => ({ url, shortCircuit: true });
    if (specifier.startsWith("actual:")) return found(specifier);
    if (!parent.startsWith("actual:") && !parent.startsWith(core)) {
      return nextResolve(specifier, context);
    }
    if (specifier === "#components/reports/reportRanges") {
      return found("actual:reportRanges.ts");
    }
    const [, name] =
      specifier.match(/^(?:@actual-app\/core\/|#)shared\/(.+)$/) ?? [];
    if (name) return found(shared(name));
    if (parent.startsWith(core) && specifier.startsWith(".")) {
      return found(new URL(`${specifier}.ts`, parent).href);
    }
    return nextResolve(specifier, {
      ...context,
      parentURL: `${core}package.json`,
    });
  },
  load(url, context, nextLoad) {
    const source = sources.get(url);
    if (
      source === undefined &&
      !(url.startsWith(core) && url.endsWith(".ts"))
    ) {
      return nextLoad(url, context);
    }
    return {
      format: "module",
      source: stripTypeScriptTypes(
        source ?? fs.readFileSync(fileURLToPath(url), "utf8"),
      ),
      shortCircuit: true,
    };
  },
});

const { buildBalanceForecastChartData, countForecastScheduledOccurrences } =
  await import("actual:reports/balanceForecastChartData.ts");
const { resolveBalanceForecastRange } =
  await import("actual:reports/balanceForecastRange.ts");
const api =
  await import("../../services/api/node_modules/@actual-app/api/dist/index.js");
const send = (name, args) => api.default.internal.send(name, args);
const db = () => api.default.internal.db;

// Ids are fixed so that a rerun writes the same file. Each list is in the order it is recorded.
const checking = "d4b8987a-8184-4da7-a5c1-0800e354f69b";
const savings = "7307b8db-ee0e-41af-aabc-5fca9ab103c6";
const carLoan = "ce9b6bb9-3ad7-4456-8397-d7a7704fb28c";
const food = "12787519-b0fd-43bb-8210-0863f28134d0";
const startingBalances = "506e8d9d-7ed0-4397-84e4-07a9185dc6b2";
const employer = "07c585d5-aac1-442d-9a90-2c5090069355";
const landlord = "f91d8579-1a8f-4fb4-805d-01c662abdc06";
const grocer = "ee8ea5a6-c6bb-47d2-bf6e-13621ec7c922";
const startingBalance = "ac56fc76-b91b-472c-90cd-6c496f2f7524";
const toSavings = "55dd5101-3d65-4c20-914b-2817065e5b79";
const toCarLoan = "090d6049-d4ea-454c-aa4e-2224fe1eb613";
const bonus = "25528d55-7578-4640-a0ca-c59561625c85";
const rent = "62affb02-2218-4423-a842-c644f3afad19";
const salary = "6c236670-4410-47e7-8864-bbaed1eefe82";

const monthly = (start, extra) => ({
  start,
  frequency: "monthly",
  interval: 1,
  patterns: [],
  skipWeekend: false,
  weekendSolveMode: "after",
  endMode: "never",
  ...extra,
});

// [id, name, rule id, next date, posts, payee, account, amount operator, amount, date]
const schedules = [
  [
    salary,
    "Salary",
    "97756cf9-8eb2-4444-bebf-495dba32877f",
    "2027-01-15",
    false,
    employer,
    checking,
    "is",
    300000,
    monthly("2026-11-15"),
  ],
  [
    rent,
    "Rent",
    "b9523938-e2c4-4184-8a83-aa8f4f63402f",
    "2027-01-01",
    false,
    landlord,
    checking,
    "is",
    -150000,
    monthly("2026-11-01"),
  ],
  [
    "52b5eb6d-f142-4add-a799-ac35ea068cca",
    "Save",
    "fc20ba0a-0ce6-4f8c-8d52-34b5e91015e6",
    "2026-12-20",
    false,
    toSavings,
    checking,
    "is",
    -20000,
    monthly("2026-11-20"),
  ],
  [
    "9dbafc22-9d3c-40a9-978e-c7aab0fa0643",
    "Loan payment",
    "5a062a0c-3559-4b9c-b6be-8aa12d2908c6",
    "2026-12-25",
    true,
    toCarLoan,
    checking,
    "is",
    -35000,
    monthly("2026-11-25", { skipWeekend: true, weekendSolveMode: "before" }),
  ],
  [
    "381f1e81-cb57-40d5-8381-8f8cecb4eff1",
    "Groceries",
    "657bc649-f947-4559-8588-b660888fd6c2",
    "2026-12-30",
    false,
    grocer,
    checking,
    "isbetween",
    { num1: -8000, num2: -12001 },
    monthly("2026-11-04", { frequency: "weekly", interval: 2 }),
  ],
  // An account and payee of "null", as a client that saved the word would leave them.
  [
    "52ce996b-6325-4bea-ac38-f06067c5f2de",
    "Gift",
    "3015466e-ea5b-477e-a38b-b4d60398efb4",
    "2027-03-10",
    false,
    "null",
    "null",
    "is",
    -50000,
    "2027-03-10",
  ],
  [
    "31ac49e0-fc10-40ff-aaf5-b98f408f2618",
    "Gift card",
    "6c49ecf2-b370-4c7d-9085-b94bf3d5e8d6",
    "2027-02-05",
    false,
    undefined,
    undefined,
    "is",
    -7500,
    "2027-02-05",
  ],
  [
    bonus,
    "Bonus",
    "3c49ba91-0f48-401b-87a3-dd50ece16175",
    "2026-12-18",
    false,
    employer,
    checking,
    "is",
    10000,
    "2026-12-18",
  ],
];

// [id, account, amount, date, sort order, extra columns]
const transactions = [
  [
    "11f57198-1b30-4ba2-94b8-48554566480f",
    savings,
    1250,
    "2026-11-20",
    1797501386629,
    { notes: "interest" },
  ],
  [
    "2024d3ae-51d9-421b-9f57-5041be239454",
    checking,
    -150000,
    "2026-12-01",
    1797501384577,
    { payee: landlord, schedule: rent },
  ],
  [
    "29fa3afa-479a-4da0-bb1e-a9b6c0fa4e56",
    checking,
    100000,
    "2026-12-17",
    1797501386581,
    {
      payee: startingBalance,
      category: startingBalances,
      starting_balance_flag: true,
    },
  ],
  [
    "2e722699-3d06-4639-939a-7af3bce42286",
    checking,
    -2399,
    "2026-12-02",
    1797501383553,
    { payee: grocer, category: food },
  ],
  [
    "8e5adf6f-f3cd-49d3-8aa0-0ccf955e64ce",
    checking,
    300000,
    "2026-11-15",
    1797501385601,
    { payee: employer, notes: "pay", schedule: salary },
  ],
  [
    "b94ba9cb-3903-40f2-91a2-6eef70534726",
    carLoan,
    -2000000,
    "2026-12-17",
    1797501386586,
    { payee: startingBalance, starting_balance_flag: true },
  ],
  [
    "d70a697b-be6f-4249-b678-333272c8bad6",
    checking,
    10000,
    "2026-12-17",
    1797501386682,
    { payee: employer, schedule: bonus },
  ],
  [
    "e9b4cc10-f01b-49fa-885f-03e1b87d477a",
    checking,
    -4512,
    "2026-11-03",
    1797501386625,
    { payee: grocer, category: food },
  ],
  [
    "f22d935d-f2e3-419f-a2a0-4cfdd10598d6",
    savings,
    500000,
    "2026-12-17",
    1797501386584,
    {
      payee: startingBalance,
      category: startingBalances,
      starting_balance_flag: true,
    },
  ],
];

const payees = [
  ["c0e8d2e4-a384-4b04-8689-0b1869b1c5ee", "Checking", checking],
  [startingBalance, "Starting Balance"],
  [toSavings, "Savings", savings],
  [toCarLoan, "Car loan", carLoan],
  [employer, "Employer"],
  [landlord, "Landlord"],
  [grocer, "Grocer"],
];

const everyday = "fdb2eb6e-8289-4b77-ac99-fbf5cdf0c416";
const income = "2E1F5BDB-209B-43F9-AF2C-3CE28E380C00";

const spendingBudget = {
  accounts: [
    [checking, "Checking"],
    [savings, "Savings"],
    [carLoan, "Car loan", { offbudget: 1 }],
  ],
  groups: [
    [everyday, "Everyday"],
    [income, "Income", { is_income: 1 }],
  ],
  categories: [
    [food, "Food", everyday],
    ["3c1699a5-522a-435e-86dc-93d900a14f0e", "Income", income],
    [startingBalances, "Starting Balances", income],
  ],
  payees,
  transactions,
};

const contains = (value) => ({ field: "notes", op: "contains", value });
const inSavings = { field: "account", op: "is", value: savings };
const winter = { start: "2026-12", end: "2027-01", mode: "static" };

const cases = [
  { name: "all" },
  { name: "checking", meta: { accounts: [checking] } },
  {
    name: "income",
    meta: { conditions: [{ field: "amount", op: "gt", value: 0 }] },
  },
  { name: "savingsOnly", meta: { conditions: [inSavings] } },
  {
    name: "notesOr",
    meta: { conditions: [contains("pay"), inSavings], conditionsOp: "or" },
  },
  {
    name: "food",
    meta: { conditions: [{ field: "category", op: "is", value: food }] },
  },
  {
    name: "pay",
    meta: { conditions: [contains("pay")] },
    granularity: "Daily",
    timeFrame: winter,
  },
  { name: "daily", meta: { monthsFromToday: 2 }, granularity: "Daily" },
  {
    name: "dailyMonths",
    meta: { accounts: [checking, savings] },
    granularity: "Daily",
    timeFrame: winter,
  },
];

const trackingChecking = "3435c626-116d-483b-99b6-d8125abb80a5";
const house = "ab6b4892-5ef9-49ae-9139-03b626870ea4";
const old = "1d0f2aaf-be43-4d86-9c91-b12343e1c8ee";
const rentCategory = "9b0c6f0a-2f0e-4c52-9a6a-6d1f4f0c7a11";
const gymCategory = "5e3a1d7c-8b42-4f19-bb0d-2a9c6e5f4b22";
const salaryCategory = "c7d2e9a4-1f63-4a8b-9e05-7b4c3d2a1f33";
const bills = "a1f4c2b8-6d3e-4b7a-8c91-0e5f2a7d9c44";
const hidden = "f8b3d1a6-4c29-4e0f-a7b5-9d2c6f1e8a55";

const trackingBudget = {
  accounts: [
    [trackingChecking, "Checking"],
    [house, "House", { offbudget: 1 }],
    [old, "Old", { closed: 1 }],
  ],
  groups: [
    [bills, "Bills", { sort_order: 1 }],
    [hidden, "Hidden", { sort_order: 2, hidden: 1 }],
    [income, "Income", { is_income: 1 }],
  ],
  categories: [
    [rentCategory, "Rent", bills],
    [gymCategory, "Old gym", hidden],
    [salaryCategory, "Salary", income],
  ],
  payees: [],
  transactions: [
    [
      "42c73b6b-b142-4ae5-aa2a-cf580d8eeaad",
      trackingChecking,
      250000,
      TODAY,
      3,
    ],
    ["5c73bf5b-d574-483c-abdf-36835cc65e45", old, 1234, TODAY, 2],
    ["d9ceb55e-ebd1-473a-b0fa-fa04440fb702", house, 40000000, TODAY, 1],
  ],
};
const trackingMonths = ["2026-11", "2026-12", "2027-01", "2027-02"];

async function load(budget) {
  // A new budget's own income categories give way to the ones below.
  db().runQuery("DELETE FROM categories");
  db().runQuery("DELETE FROM category_groups");
  db().runQuery("DELETE FROM category_mapping");
  for (const [id, name, extra] of budget.accounts) {
    await db().insertWithUUID("accounts", {
      id,
      name,
      offbudget: 0,
      closed: 0,
      ...extra,
    });
  }
  for (const [id, name, extra] of budget.groups) {
    await db().insertWithUUID("category_groups", {
      id,
      name,
      is_income: 0,
      ...extra,
    });
  }
  for (const [id, name, group] of budget.categories) {
    await db().insertWithUUID("categories", {
      id,
      name,
      cat_group: group,
      is_income: group === income ? 1 : 0,
    });
    await db().insert("category_mapping", { id, transferId: id });
  }
  for (const [id, name, account] of budget.payees) {
    await db().insertPayee({ id, name, transfer_acct: account ?? null });
  }
  for (const [id, account, amount, date, order, extra] of budget.transactions) {
    await db().insertWithSchema("transactions", {
      id,
      account,
      amount,
      date,
      sort_order: order,
      cleared: true,
      ...extra,
    });
  }
}

const condition = (op, field, value, type) => ({ op, field, value, type });
const set = (field, value, type) => ({ op: "set", field, value, type });
const rule = (id, conditions, actions) => ({
  id,
  stage: null,
  conditionsOp: "and",
  conditions,
  actions,
});

const rules = [
  rule(
    "b19bdb4e-a964-4ac8-b11c-93362b326100",
    [condition("is", "payee", grocer, "id")],
    [set("category", food, "id")],
  ),
  rule(
    "eacbbcdb-713c-4fec-8fa1-243c176e7ef3",
    [condition("is", "payee", employer, "id")],
    [set("notes", "pay", "string")],
  ),
  ...schedules.map(
    ([id, , ruleId, , , payee, account, amountOp, amount, date]) =>
      rule(
        ruleId,
        [
          ...(payee ? [condition("is", "payee", payee, "id")] : []),
          ...(account ? [condition("is", "account", account, "id")] : []),
          condition("isapprox", "date", date, "date"),
          condition(amountOp, "amount", amount, "number"),
        ],
        [{ op: "link-schedule", field: null, value: id, type: "id" }],
      ),
  ),
];

async function loadSchedules() {
  for (const each of rules) await send("rule-add", each);
  for (const [id, name, ruleId, next, posts] of schedules) {
    const day = Number(next.replaceAll("-", ""));
    await db().insertWithUUID("schedules_next_date", {
      schedule_id: id,
      local_next_date: day,
      local_next_date_ts: Date.now(),
      base_next_date: day,
      base_next_date_ts: Date.now(),
    });
    await db().insertWithSchema("schedules", {
      id,
      name,
      rule: ruleId,
      completed: false,
      posts_transaction: posts,
    });
  }
}

const pick = (row, keys) =>
  Object.fromEntries(keys.map((key) => [key, row[key] ?? null]));
const inOrderOf = (ids, rows) =>
  ids.map((id) => rows.find((row) => row.id === id));
const byId = (a, b) => a.id.localeCompare(b.id);
const byName = (a, b) => a.name.localeCompare(b.name);
const records = (type, rows) => rows.map((body) => ({ type, body }));

const accountRecords = async () =>
  records(
    "account",
    (await api.getAccounts())
      .sort(byName)
      .map((row) => pick(row, ["id", "name", "offbudget", "closed"])),
  );

async function transactionRows() {
  const { data } = await api.aqlQuery(api.q("transactions").select("*"));
  return data.sort(byId);
}

// The account is the rule's own value: Actual's queries join accounts, which drops one saved as "null".
async function scheduleRows() {
  const { data } = await api.aqlQuery(api.q("schedules").select("*"));
  const saved = await db().all("SELECT id, _account FROM v_schedules");
  return data.map((row) => ({
    id: row.id,
    name: row.name,
    rule: row.rule,
    next_date: row.next_date,
    completed: row.completed,
    posts_transaction: row.posts_transaction,
    payee: row._payee,
    account: saved.find(({ id }) => id === row.id)._account,
    amount: row._amount,
    amountOp: row._amountOp,
    date: row._date,
  }));
}

async function spendingRecords() {
  const groups = (await api.getCategoryGroups()).sort(byName);
  return [
    ...(await accountRecords()),
    ...records(
      "category-group",
      groups.map((row) => pick(row, ["id", "name", "is_income"])),
    ),
    ...records(
      "category",
      groups
        .flatMap((group) => group.categories)
        .sort(byName)
        .map((row) => pick(row, ["id", "name", "group_id", "is_income"])),
    ),
    ...records(
      "payee",
      inOrderOf(
        payees.map(([id]) => id),
        await api.getPayees(),
      ).map((row) => pick(row, ["id", "name", "transfer_acct"])),
    ),
    ...records(
      "schedule",
      inOrderOf(
        schedules.map(([id]) => id),
        await scheduleRows(),
      ),
    ),
    ...records(
      "rule",
      inOrderOf(
        rules.map(({ id }) => id),
        await api.getRules(),
      ),
    ),
    ...records(
      "transaction",
      (await transactionRows()).map((row) => ({
        id: row.id,
        account: row.account,
        amount: row.amount,
        date: row.date,
        payee: row.payee ?? null,
        category: row.category ?? null,
        notes: row.notes ?? null,
        cleared: row.cleared,
        reconciled: row.reconciled,
        importedId: row.imported_id ?? null,
        importedPayee: row.imported_payee ?? null,
        startingBalance: row.starting_balance_flag,
        schedule: row.schedule ?? null,
        transferId: row.transfer_id ?? null,
        isParent: row.is_parent,
        isChild: row.is_child,
        parentId: row.parent_id ?? null,
        sortOrder: row.sort_order,
        subtransactions: [],
      })),
    ),
  ];
}

// What `BalanceForecastCard` asks the forecast for, and what it draws from the answer.
async function card(meta, accountIds) {
  const source = meta.source ?? "schedules";
  const tracking = source === "tracking-budget";
  const { start, end, startDate, endDate } = resolveBalanceForecastRange(
    meta,
    source,
  );
  const request = {
    accountIds: tracking ? undefined : (meta.accounts ?? accountIds),
    conditions: meta.conditions,
    conditionsOp: meta.conditionsOp,
    startDate,
    endDate,
    includeAccountlessSchedules: tracking
      ? undefined
      : meta.accounts === undefined,
    source,
  };
  const forecastData = await send(
    "forecast/generate",
    Object.fromEntries(
      Object.entries(request).filter(([, value]) => value !== undefined),
    ),
  );
  const granularity = meta.granularity ?? "Monthly";
  const options = { forecastData, start, end, granularity };
  return {
    start,
    end,
    granularity,
    chart: buildBalanceForecastChartData(options).map((point) => [
      point.date,
      point.balance,
    ]),
    count: countForecastScheduledOccurrences(options),
  };
}

async function record() {
  await api.runImport("balance-forecast", async () => {
    await load(spendingBudget);
    await loadSchedules();
  });
  const accountIds = (await api.getAccounts()).map(({ id }) => id);
  const recorded = [];
  for (const { name, meta = {}, granularity, timeFrame } of cases) {
    const saved = { ...meta, granularity, timeFrame };
    const { start, end, chart, count, ...drawn } = await card(
      saved,
      accountIds,
    );
    recorded.push({
      name,
      meta,
      start,
      end,
      granularity: drawn.granularity,
      chart,
      count,
    });
  }
  return { records: await spendingRecords(), cases: recorded };
}

async function recordTracking() {
  await api.runImport("balance-forecast-tracking", async () => {
    await db().insert("preferences", { id: "budgetType", value: "tracking" });
    await load(trackingBudget);
  });
  for (const [i, month] of trackingMonths.entries()) {
    await api.setBudgetAmount(month, rentCategory, 150000);
    await api.setBudgetAmount(month, gymCategory, 9900);
    await api.setBudgetAmount(month, salaryCategory, 399000 + i * 1000);
  }
  const budgetMonths = [];
  for (const month of trackingMonths) {
    const { totalBudgeted, categoryGroups } = await api.getBudgetMonth(month);
    budgetMonths.push({
      month,
      totalBudgeted: Math.abs(totalBudgeted),
      categoryGroups: categoryGroups.map((group) =>
        pick(group, ["name", "is_income", "budgeted"]),
      ),
    });
  }
  const timeFrame = { start: "2026-12", end: "2027-05", mode: "static" };
  const { start, end, chart } = await card(
    { source: "tracking-budget", timeFrame },
    [],
  );
  return {
    records: [
      ...(await accountRecords()),
      ...records("budget-month", budgetMonths),
      ...records(
        "transaction",
        (await transactionRows()).map((row) =>
          pick(row, ["id", "account", "amount", "date"]),
        ),
      ),
    ],
    start,
    end,
    chart,
  };
}

const dataDir = fs.mkdtempSync(path.join(os.tmpdir(), "balance-forecast-"));
await api.init({ dataDir });
const fixture = {
  today: TODAY,
  ...(await record()),
  tracking: await recordTracking(),
};
await api.shutdown();
fs.rmSync(dataDir, { recursive: true, force: true });
const output = new URL(
  `../../mobile/data/src/jvmTest/resources/actual/balance-forecast/v${version}.json`,
  import.meta.url,
);
fs.writeFileSync(output, `${JSON.stringify(fixture)}\n`);
console.log(`Recorded ${fileURLToPath(output)}`);
