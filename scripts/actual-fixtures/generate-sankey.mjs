// Records the graphs and percentages that the desktop client's own Sankey code builds from made-up budgets. The code
// reads its data with database queries, which this script works out by hand from the same records Tandem is given.
// Run from the repository root.
import { Buffer } from "node:buffer";
import console from "node:console";
import crypto from "node:crypto";
import fs from "node:fs";
import { registerHooks, stripTypeScriptTypes } from "node:module";
import process from "node:process";
import { fileURLToPath, URL } from "node:url";

// The report's code isn't published to npm, so it is read from Actual's repository. It runs here, so each release names
// its commit and the file's SHA-256, and a file that differs stops the script before anything runs.
const releases = {
  "v27.1.0": {
    commit: "2892f3449f885afd4880ad5b6104c249ab0cdcda",
    sha256: "68e560a974bd165300835f79540d6ea605f7f2b15b78a3ee4a2e238145338a70",
  },
};
const version = process.env.ACTUAL_VERSION ?? "v27.1.0";
const release = releases[version];
if (!release) throw new Error(`Add ${version} and its file hash`);
const response = await globalThis.fetch(
  `https://raw.githubusercontent.com/actualbudget/actual/${release.commit}/packages/desktop-client/src/components/reports/spreadsheets/sankey-spreadsheet.ts`,
);
if (!response.ok) throw new Error(`HTTP ${response.status}`);
const bytes = Buffer.from(await response.arrayBuffer());
const found = crypto.createHash("sha256").update(bytes).digest("hex");
if (found !== release.sha256) {
  throw new Error(`SHA-256 is ${found}, expected ${release.sha256}`);
}

// The graph functions only need labels and month names from what the file imports.
const stubs = {
  "@actual-app/components/theme": "export const theme = {};",
  // The budget view asks for months through `send`, answered here from the records.
  "@actual-app/core/platform/client/connection":
    "export const send = (name, args) => globalThis.actualSend(name, args);",
  "@actual-app/core/shared/months": `
    const add = (month, count) => {
      const [year, number] = month.split("-").map(Number);
      return new Date(Date.UTC(year, number - 1 + count)).toISOString().slice(0, 7);
    };
    export const prevMonth = (month) => add(month, -1);
    export const nextMonth = (month) => add(month, 1);
    export const rangeInclusive = (start, end) => {
      const months = [start];
      while (months.at(-1) < end) months.push(add(months.at(-1), 1));
      return months;
    };
  `,
  "@actual-app/core/shared/query": "export const q = null;",
  i18next: "export const t = (text) => text;",
  "#components/reports/chart-theme":
    "export const getColorScale = () => ['#000'];",
  "#queries/aqlQuery": "export const aqlQuery = null;",
};
registerHooks({
  resolve(specifier, context, nextResolve) {
    const stubbed = specifier === "actual:sankey" || specifier in stubs;
    return stubbed
      ? {
          url: specifier.startsWith("actual:")
            ? specifier
            : `actual:${specifier}`,
          shortCircuit: true,
        }
      : nextResolve(specifier, context);
  },
  load(url, context, nextLoad) {
    if (!url.startsWith("actual:")) return nextLoad(url, context);
    const source =
      url === "actual:sankey"
        ? stripTypeScriptTypes(bytes.toString("utf8"))
        : stubs[url.slice("actual:".length)];
    return { format: "module", source, shortCircuit: true };
  },
});
const sankey = await import("actual:sankey");

const MONTH = "2026-03";
const after = (month) =>
  new Date(Date.UTC(Number(month.slice(0, 4)), Number(month.slice(5))))
    .toISOString()
    .slice(0, 7);

// A budget from short rows: transactions are [account, amount, category, payee, date] and transfers
// [from, to, amount, date, category]. Each of `months` gives what a category budgeted, or received when it is income,
// and the month's totals. The month after the last one only gives `nextFromLastMonth`.
function budget({
  accounts,
  groups,
  payees,
  transactions,
  transfers = [],
  months = [],
  nextFromLastMonth = 0,
  hidden = [],
}) {
  const categories = groups.flatMap(([group, , isIncome, list]) =>
    list.map(([id, name]) => ({
      id,
      name,
      group_id: group,
      is_income: isIncome,
      hidden: hidden.includes(id) || hidden.includes(group),
    })),
  );
  const rows = transactions.map(([account, amount, category, payee, date]) => ({
    account,
    amount,
    category: category ?? null,
    payee: payee ?? null,
    date: date ?? `${MONTH}-05`,
  }));
  for (const [i, transfer] of transfers.entries()) {
    const [from, to, amount, date = `${MONTH}-05`, category = null] = transfer;
    rows.push(
      {
        id: `o${i}`,
        account: from,
        amount: -amount,
        category,
        date,
        transferId: `i${i}`,
      },
      { id: `i${i}`, account: to, amount, date, transferId: `o${i}` },
    );
  }
  const amountsIn = (month, isIncome, [id, name]) => ({
    id,
    name,
    [isIncome ? "received" : "budgeted"]: month.amounts[id] ?? 0,
  });
  const records = months.map((month) => ({
    month: month.month ?? MONTH,
    toBudget: month.toBudget,
    fromLastMonth: month.fromLastMonth,
    lastMonthOverspent: month.lastMonthOverspent,
    categoryGroups: groups.map(([id, name, isIncome, list]) => ({
      id,
      name,
      is_income: isIncome,
      categories: list.map((each) => amountsIn(month, isIncome, each)),
    })),
  }));
  if (records.length > 0) {
    records.push({
      month: after(records.at(-1).month),
      fromLastMonth: nextFromLastMonth,
      toBudget: 0,
      lastMonthOverspent: 0,
      categoryGroups: [],
    });
  }
  return {
    accounts: accounts.map(([id, name, offbudget = false]) => ({
      id,
      name,
      offbudget,
    })),
    groups: groups.map(([id, name, isIncome]) => ({
      id,
      name,
      is_income: isIncome,
      hidden: hidden.includes(id),
    })),
    categories,
    payees: payees.map(([id, name]) => ({ id, name })),
    transactions: rows.map((row, i) => ({
      id: `t${String(i).padStart(3, "0")}`,
      sortOrder: rows.length - i,
      ...row,
    })),
    months: records,
  };
}

const inPeriod = (row, { start, end }) =>
  row.date.slice(0, 7) >= start && row.date.slice(0, 7) <= end;

const earlier = (a, b) =>
  a.date < b.date || (a.date === b.date && a.sortOrder < b.sortOrder);

// What `fetchCategoryData` returns: each on-budget account's and payee's total per category, in the categories' order.
// Rows come newest first by their earliest transaction.
function categoryData(data, period) {
  const accounts = new Map(data.accounts.map((each) => [each.id, each]));
  const payees = new Map(data.payees.map((each) => [each.id, each.name]));
  const groups = new Map(data.groups.map((each) => [each.id, each]));
  return data.categories.flatMap((category) => {
    const sums = new Map();
    for (const row of data.transactions) {
      if (row.category !== category.id || !inPeriod(row, period)) continue;
      if (accounts.get(row.account).offbudget) continue;
      const key = `${row.account}|${row.payee ?? ""}`;
      const sum = sums.get(key) ?? {
        account: row.account,
        payee: row.payee,
        amount: 0,
        first: row,
      };
      sum.amount += row.amount;
      if (earlier(row, sum.first)) sum.first = row;
      sums.set(key, sum);
    }
    const group = groups.get(category.group_id);
    const ordered = [...sums.values()].sort((a, b) =>
      earlier(a.first, b.first) ? 1 : -1,
    );
    return ordered.map((sum) => ({
      categoryGroup: group.name,
      categoryGroupId: group.id,
      category: category.name,
      categoryId: category.id,
      value: Math.abs(sum.amount),
      isIncome: group.is_income,
      isNegative: sum.amount < 0,
      accountName: accounts.get(sum.account).name,
      accountId: sum.account,
      payeeName: sum.payee ? payees.get(sum.payee) : "",
      payeeId: sum.payee ?? "",
    }));
  });
}

function transactionsGraph(data, { groupAccounts, showTransfers, timeFrame }) {
  const accounts = new Map(data.accounts.map((each) => [each.id, each]));
  const legs = data.transactions
    .filter((row) => row.transferId && inPeriod(row, timeFrame))
    .filter((row) => !accounts.get(row.account).offbudget)
    .map((row) => ({
      id: row.id,
      transfer_id: row.transferId,
      accountId: row.account,
      accountName: accounts.get(row.account).name,
      amount: row.amount,
    }));
  return sankey.createTransactionsGraph(
    sankey.aggregateCategoryData(categoryData(data, timeFrame), groupAccounts),
    showTransfers && !groupAccounts ? sankey.aggregateTransferPairs(legs) : [],
    groupAccounts,
  );
}

async function budgetedGraph(data, { timeFrame }) {
  const months = new Map(data.months.map((each) => [each.month, each]));
  globalThis.actualSend = async (name, { month }) =>
    globalThis.structuredClone(months.get(month));
  const { data: entries, aggregated } = await sankey.createBudgetSpreadsheet(
    timeFrame.start,
    timeFrame.end,
  )();
  return sankey.createBudgetGraph(entries, aggregated);
}

// The graph's keys, written as the ids Tandem gives the same nodes.
function nodeId(data, from, key) {
  const account = key.match(/^account-(\d+)__OTHER_BUCKET$/);
  if (account) return `account-${account[1]}__other`;
  for (const [suffix, ours] of [
    ["__OTHER_BUCKET", "__other"],
    ["__NEGATIVE", "__negative"],
    ["__NO_PAYEE", "__no_payee"],
  ]) {
    if (key.endsWith(suffix)) return key.slice(0, -suffix.length) + ours;
  }
  if (key === "all_income") return "all_accounts";
  if (key === "available_income") return "available";
  const category = data.categories.find((each) => each.id === key);
  if (category) {
    return `${from.has(key) ? "from" : "category"}:${key}`;
  }
  if (data.groups.some((each) => each.id === key)) return `group:${key}`;
  if (data.payees.some((each) => each.id === key)) return `payee:${key}`;
  if (data.accounts.some((each) => each.id === key)) return `account:${key}`;
  return key;
}

// The card's links and each linked node's percentage, as the report hands them to its chart.
async function draw(data, settings, maxNodes) {
  const budgeted = settings.mode === "budgeted";
  const base = budgeted
    ? await budgetedGraph(data, settings)
    : transactionsGraph(data, settings);
  // A budget view's categories that gave money back are drawn as where it came from.
  const from = new Set(
    [...base].filter(([, node]) => budgeted && node.isNegative).map(([k]) => k),
  );
  const graph = sankey.buildSankeyData(
    base,
    settings.categoryPercentage ?? 1,
    data.groups.map((group) => ({
      id: group.id,
      name: group.name,
      is_income: group.is_income,
      categories: data.categories.filter((each) => each.group_id === group.id),
    })),
    settings.categorySort ?? "per-group",
    settings.layerFrom ?? (budgeted ? "income_category" : "payee"),
    settings.layerTo ?? "category",
    maxNodes,
  );
  const id = (index) => nodeId(data, from, graph.nodes[index].key);
  const drawn = graph.links.filter((link) => link.value > 0);
  const links = drawn
    .map((link) => `${id(link.source)}>${id(link.target)}=${link.value}`)
    .sort();
  const linked = new Set(
    drawn.flatMap((link) => [link.source, link.target]).map((i) => id(i)),
  );
  const shares = graph.nodes
    .map((node, i) => [id(i), node.percentageLabel])
    .filter(([node]) => linked.has(node))
    .map((pair) => pair.join(" "))
    .sort();
  return { links, shares };
}

// Fixed budgets and cards. Anything below this line can be changed without touching how a budget is read.
const everyday = [
  [
    "g_home",
    "Home",
    false,
    [
      ["c_rent", "Rent"],
      ["c_power", "Utilities"],
    ],
  ],
  [
    "g_every",
    "Everyday",
    false,
    [
      ["c_food", "Groceries"],
      ["c_dining", "Dining out"],
      ["c_coffee", "Coffee"],
      ["c_snacks", "Snacks"],
    ],
  ],
  [
    "g_rare",
    "Now and then",
    false,
    [
      ["c_stamps", "Stamps"],
      ["c_parking", "Parking"],
    ],
  ],
];
// Actual lists the income group last.
const earnings = [
  "g_inc",
  "Income",
  true,
  [
    ["c_salary", "Salary"],
    ["c_interest", "Interest"],
    ["c_gifts", "Gifts"],
  ],
];
const household = [...everyday, earnings];
const payees = [
  ["p_work", "Northwind Payroll"],
  ["p_bank", "City Bank"],
  ["p_gran", "Grandma"],
  ["p_land", "Landlord"],
  ["p_power", "City Power"],
  ["p_water", "Water Works"],
  ["p_market", "Corner Market"],
  ["p_noodle", "Noodle House"],
  ["p_bean", "Bean Bar"],
  ["p_kiosk", "Station Kiosk"],
  ["p_post", "Post Office"],
  ["p_park", "City Parking"],
  ["p_hard", "Hardware Store"],
];

const budgets = {
  household: budget({
    accounts: [
      ["a1", "Checking"],
      ["a2", "Savings"],
      ["a3", "Credit card"],
      ["a4", "Brokerage", true],
    ],
    groups: household,
    payees,
    transactions: [
      ["a1", 500000, "c_salary", "p_work"],
      ["a2", 1200, "c_interest", "p_bank"],
      ["a2", 300, "c_interest"],
      ["a1", 2000, "c_gifts", "p_gran"],
      ["a1", 900, "c_gifts"],
      ["a1", -1000, "c_salary", "p_bank"],
      ["a3", -500, "c_salary", "p_gran"],
      ["a1", -200000, "c_rent", "p_land"],
      ["a1", -12000, "c_power", "p_power"],
      ["a1", -4000, "c_power", "p_water"],
      ["a3", -60000, "c_food", "p_market"],
      ["a1", -8000, "c_food", "p_market"],
      ["a3", -15000, "c_dining", "p_noodle"],
      ["a3", -2500, "c_coffee", "p_bean"],
      ["a3", -900, "c_snacks", "p_kiosk"],
      ["a1", -400, "c_stamps", "p_post"],
      ["a1", -700, "c_parking", "p_park"],
      ["a3", 1500, "c_food", "p_market"],
      ["a1", 600, "c_power", "p_hard"],
      ["a3", 200, "c_coffee"],
      ["a4", -99999, "c_food", "p_market"],
    ],
    transfers: [
      ["a1", "a3", 90000],
      ["a1", "a2", 50000],
      ["a2", "a3", 300],
    ],
    months: [
      {
        toBudget: 5000,
        fromLastMonth: 800,
        lastMonthOverspent: -100,
        amounts: {
          c_salary: 500000,
          c_interest: 1500,
          c_gifts: 2900,
          c_rent: 200000,
          c_power: 16000,
          c_food: 60000,
          c_dining: 15000,
          c_coffee: -2500,
          c_snacks: 900,
          c_stamps: 400,
          c_parking: 700,
        },
      },
    ],
    nextFromLastMonth: 9000,
  }),
  // More accounts than fit, three of which only spend, so both the account and the income columns are too tall.
  crowded: budget({
    accounts: [
      ["a1", "Checking"],
      ["a2", "Savings"],
      ["a3", "Credit card"],
      ["a4", "Travel card"],
      ["a5", "Cash"],
    ],
    groups: household,
    payees,
    transactions: [
      ["a3", -60000, "c_food", "p_market"],
      ["a4", -900, "c_snacks", "p_kiosk"],
      ["a5", -700, "c_parking", "p_park"],
      ["a1", 500000, "c_salary", "p_work"],
      ["a2", 1500, "c_interest", "p_bank"],
      ["a1", 2900, "c_gifts", "p_gran"],
      ["a1", -200000, "c_rent", "p_land"],
    ],
  }),
  // More taken back from categories than was budgeted.
  overdrawn: budget({
    accounts: [["a1", "Checking"]],
    groups: household,
    payees,
    transactions: [],
    months: [
      {
        toBudget: 137000,
        fromLastMonth: 0,
        lastMonthOverspent: 0,
        amounts: { c_salary: 100000, c_food: 3000, c_coffee: -40000 },
      },
    ],
    nextFromLastMonth: 137000,
  }),
  // More taken back from income than it received, so a column's sum is below zero.
  reversed: budget({
    accounts: [["a1", "Checking"]],
    groups: household,
    payees,
    transactions: [],
    months: [
      {
        toBudget: -500,
        fromLastMonth: 0,
        lastMonthOverspent: 0,
        amounts: {
          c_salary: -90000,
          c_food: 3000,
          c_rent: 100,
          c_coffee: -2000,
          c_dining: -700,
        },
      },
    ],
    nextFromLastMonth: -50000,
  }),
  // Two months with money taken back from income categories and brought forward, a category that budgeted nothing,
  // hidden ones and a group without categories.
  takenBack: budget({
    accounts: [["a1", "Checking"]],
    groups: [
      ...everyday,
      ["g_empty", "Empty", false, []],
      [
        "g_inc",
        "Income",
        true,
        [...earnings[3], ["c_bonus", "Bonus"], ["c_rebate", "Rebates"]],
      ],
    ],
    payees,
    hidden: ["g_rare", "c_interest"],
    transactions: [
      ["a1", 100, "c_salary", "p_work", "2026-02-05"],
      ["a1", 100, "c_salary", "p_work"],
    ],
    months: [
      {
        month: "2026-02",
        toBudget: 100,
        fromLastMonth: -700,
        lastMonthOverspent: -50,
        amounts: {
          c_salary: 90000,
          c_interest: -400,
          c_gifts: 600,
          c_bonus: 900,
          c_rent: 50000,
          c_food: 20000,
          c_dining: 500,
          c_stamps: 300,
        },
      },
      {
        toBudget: -2000,
        fromLastMonth: 100,
        lastMonthOverspent: 0,
        amounts: {
          c_salary: 80000,
          c_interest: -600,
          c_gifts: -900,
          c_rebate: 700,
          c_rent: 50000,
          c_power: 0,
          c_food: 20000,
          c_parking: 200,
        },
      },
    ],
    nextFromLastMonth: -5000,
  }),
};

const cards = [
  { name: "defaults" },
  {
    name: "fivePercent",
    settings: { categoryPercentage: 5, categorySort: "global" },
  },
  { name: "height", settings: { categoryPercentage: 100 }, maxNodes: 6 },
  {
    name: "grouped",
    settings: { groupAccounts: true, categoryPercentage: 2.5 },
  },
  {
    name: "transfers",
    settings: {
      showTransfers: true,
      categoryPercentage: 100,
      categorySort: "budget-order",
    },
    maxNodes: 2,
  },
  {
    name: "accountsOnly",
    settings: {
      showTransfers: true,
      layerFrom: "account",
      layerTo: "category_group",
    },
    maxNodes: 3,
  },
  { name: "budgeted", settings: { mode: "budgeted" } },
  {
    name: "budgetedHeight",
    settings: { mode: "budgeted", categoryPercentage: 100 },
    maxNodes: 5,
  },
  { name: "twoTallColumns", budget: "crowded", maxNodes: 4 },
  { name: "overdrawn", budget: "overdrawn", settings: { mode: "budgeted" } },
  {
    name: "takenBackMore",
    budget: "reversed",
    settings: { mode: "budgeted", categoryPercentage: 5 },
  },
  ...[
    ["takenBack", 1, 100],
    ["takenBackHeight", 1, 3],
    ["takenBackShare", 20, 100],
  ].map(([name, categoryPercentage, maxNodes]) => ({
    name,
    budget: "takenBack",
    settings: {
      mode: "budgeted",
      categoryPercentage,
      timeFrame: { start: "2026-02", end: MONTH, mode: "static" },
    },
    maxNodes,
  })),
];

const cases = [];
for (const card of cards) {
  const { name, budget: used = "household", settings = {} } = card;
  const maxNodes = card.maxNodes ?? 100;
  const meta = {
    timeFrame: { start: MONTH, end: MONTH, mode: "static" },
    ...(settings.mode === "budgeted" && { layerFrom: "income_category" }),
    ...(settings.mode === "budgeted" && { layerTo: "category" }),
    ...settings,
  };
  const drawn = await draw(budgets[used], meta, maxNodes);
  cases.push({ name, budget: used, meta, maxNodes, ...drawn });
}
const fixture = {
  today: `${MONTH}-20`,
  budgets,
  cases,
};
const output = new URL(
  `../../mobile/data/src/jvmTest/resources/actual/sankey/${version}.json`,
  import.meta.url,
);
fs.mkdirSync(new URL(".", output), { recursive: true });
fs.writeFileSync(output, `${JSON.stringify(fixture)}\n`);
console.log(`Recorded ${fileURLToPath(output)}`);
