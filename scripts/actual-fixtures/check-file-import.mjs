// Imports bank rows with their own ids over the transactions ActualEditsRoundTripTest added, with Actual's own client,
// and fails unless Actual matches each one instead of adding a second copy.
import * as api from "../../services/api/node_modules/@actual-app/api/dist/index.js";
import assert from "node:assert/strict";
import console from "node:console";
import fs from "node:fs";
import process from "node:process";

const url = process.env.ACTUAL_URL ?? "http://localhost:5006";
const password = process.env.ACTUAL_PASSWORD ?? "demo-password";
const budgetName = process.env.ACTUAL_TEST_BUDGET ?? "Parity envelope";
const notes = "file import check";

await api.init({
  serverURL: url,
  password,
  dataDir: fs.mkdtempSync("/tmp/file-import-check-"),
});
const budget = (await api.getBudgets()).find(
  (b) => b.name === budgetName && b.groupId,
);
await api.downloadBudget(budget.groupId);

const accounts = await api.getAccounts();
const account = (name) => accounts.find((a) => a.name === name).id;
const added = async (accountId) =>
  (await api.getTransactions(accountId, "2000-01-01", "2100-01-01")).filter(
    (t) => t.notes === notes,
  );

const checks = [
  ["an add", account("Checking"), -71001],
  ["a transfer", account("Checking"), -72002],
  ["a transfer's other side", account("Savings"), 72002],
  ["a split", account("Checking"), -73003],
  ["an OFX row Tandem imported", account("Checking"), -74004, "bank--74004"],
  ["a CSV row Tandem imported", account("Checking"), -75005],
];
for (const [name, accountId, amount, savedId = null] of checks) {
  const matching = async () =>
    (await added(accountId)).filter((t) => t.amount === amount);
  const before = await matching();
  assert.equal(before.length, 1, `${name} should reach Actual once`);
  const written = [before[0], ...(before[0].subtransactions ?? [])];
  assert.deepEqual(
    written.map((t) => t.imported_id ?? null),
    written.map(() => savedId),
    `${name} should have ${savedId ?? "no"} imported id`,
  );
  const bankId = `bank-${amount}`;
  const row = {
    account: accountId,
    date: before[0].date,
    amount,
    payee_name: "Bank row",
    imported_id: bankId,
  };
  const result = await api.importTransactions(accountId, [row]);
  assert.deepEqual(result.errors ?? [], [], `${name} should import`);
  assert.deepEqual(result.added, [], `Actual added ${name} a second time`);
  const after = await matching();
  assert.deepEqual(
    after.map((t) => [t.id, t.imported_id]),
    [[before[0].id, bankId]],
  );
  console.log(`Actual matched ${name} to its bank row`);
}
await api.shutdown();
