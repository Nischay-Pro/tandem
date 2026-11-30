// Writes the demo household as the JSON the app builds its sample budget from. Run it again after changing generate.mjs.
import { BUDGETS, generateDemo } from "./generate.mjs";
import fs from "node:fs";
import path from "node:path";
import process from "node:process";
import { fileURLToPath } from "node:url";

const root = path.resolve(
  path.dirname(fileURLToPath(import.meta.url)),
  "../..",
);
const output = path.join(
  root,
  "mobile/composeApp/src/commonMain/composeResources/files/demo-budget.json",
);

const KEEP = [
  "name",
  "budgetType",
  "today",
  "openingDate",
  "accounts",
  "categoryGroups",
  "transactions",
  "budget",
  "holds",
  "carryover",
  "schedules",
  "rules",
];

const demos = Object.fromEntries(
  Object.keys(BUDGETS).map((variant) => {
    const demo = generateDemo({ variant });
    return [variant, Object.fromEntries(KEEP.map((key) => [key, demo[key]]))];
  }),
);
fs.writeFileSync(output, `${JSON.stringify(demos)}\n`);
process.stdout.write(`Wrote ${path.relative(root, output)}\n`);
