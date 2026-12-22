// The offline edits a twin run plays, and every cell that still ends up different from Actual.
//
// In each case the phone edits on Monday without a connection, another device changes the same thing on Tuesday, and the
// phone reconnects on Wednesday. `phone` is what Actual's own client does there. Tandem's side of each case is in
// ConvergenceWithActualTest.kt under the same name. `third` is a device that also edits on Tuesday without a
// connection, but reconnects after the phone. `longAgo` edits are 45 days old instead of two.
//
// `differs` lists each cell that ends up different today, as [Actual's value, Tandem's value]. A twin run fails on any
// other difference, and on a listed one that is gone, so take a cell out once Tandem agrees with Actual.

export const GROUPS = {
  "Twin cases": [
    "Amount",
    "Old amount",
    "Only the phone",
    "Note",
    "Renamed",
    "Third amount",
    "Move from",
    "Move to",
    "Undo from",
    "Undo to",
    "Copied source",
    "Copied target",
    "Template",
    "Deleted source",
    "Deleted source into",
    "Deleted target",
    "Deleted target into",
    "Deleted and renamed",
  ],
  "Twin order": ["First", "Second", "Third"],
  "Twin home": ["Regrouped", "Stays home"],
  "Twin group A": ["Stays in A"],
  "Twin group B": ["Stays in B"],
};

/** Transactions, by the note they start with. */
export const TRANSACTIONS = [
  "Same field",
  "Two fields",
  "Deleted",
  "Third transaction",
];

export const SCHEDULES = [
  "Edited schedule",
  "Deleted schedule",
  "Skipped schedule",
  "Posted schedule",
];

export async function seedAmounts({ api, id, month }) {
  const amounts = [
    [0, "Amount", 10_000],
    [0, "Old amount", 10_000],
    [0, "Only the phone", 10_000],
    [0, "Third amount", 10_000],
    [0, "Move from", 5_000],
    [0, "Move to", 1_000],
    [4, "Undo from", 5_000],
    [4, "Undo to", 1_000],
    [1, "Copied source", 3_000],
    [1, "Copied target", 2_000],
    [0, "Deleted source", 5_000],
    [0, "Deleted source into", 1_000],
    [0, "Deleted target", 5_000],
    [0, "Deleted target into", 1_000],
  ];
  for (const [offset, name, amount] of amounts) {
    await api.setBudgetAmount(month(offset), id(name), amount);
  }
  await api.updateNote(id("Note"), "Before");
  await api.updateNote(id("Template"), "#template 25");
}

const setAmount =
  (offset, name, amount) =>
  ({ api, id, month }) =>
    api.setBudgetAmount(month(offset), id(name), amount);

const amountCondition = (amount) => ({ amount, amountOp: "is" });

const MOVED_LINE =
  /^- Reassigned 5\.00 from Move from → Move to on [A-Z][a-z]+ \d{1,2}$/;

/** The edited schedule's conditions. Tandem also stores each field's type, which Actual ignores. */
const conditions = (amount, withTypes) => {
  const date = {
    endMode: "never",
    frequency: "monthly",
    interval: 1,
    patterns: [],
    skipWeekend: false,
    start: "month 2, day 10",
    weekendSolveMode: "after",
  };
  return JSON.stringify(
    [
      ["description", "is", "id", "Landlord"],
      ["acct", "is", "id", "Checking"],
      ["date", "isapprox", "date", date],
      ["amount", "is", "number", amount],
    ].map(([field, op, type, value]) =>
      withTypes ? { field, op, type, value } : { field, op, value },
    ),
  );
};

export const CASES = [
  {
    name: "a budget amount",
    phone: setAmount(0, "Amount", 20_000),
    laptop: setAmount(0, "Amount", 30_000),
    differs: {
      "zero_budgets.amount [Amount, month 0]": [30_000, 20_000],
    },
  },
  {
    name: "a budget amount changed 45 days ago",
    longAgo: true,
    phone: setAmount(0, "Old amount", 20_000),
    laptop: setAmount(0, "Old amount", 30_000),
    differs: {
      "zero_budgets.amount [Old amount, month 0]": [30_000, 20_000],
    },
  },
  {
    name: "a budget amount only the phone changed",
    phone: setAmount(0, "Only the phone", 20_000),
  },
  {
    name: "a budget amount a third device changed",
    phone: setAmount(0, "Third amount", 20_000),
    third: setAmount(0, "Third amount", 30_000),
    differs: {
      "zero_budgets.amount [Third amount, month 0]": [30_000, 20_000],
    },
  },
  {
    name: "a note",
    phone: ({ api, id }) => api.updateNote(id("Note"), "Phone"),
    laptop: ({ api, id }) => api.updateNote(id("Note"), "Laptop"),
    differs: {
      "notes.note [Note]": ["Laptop", "Phone"],
    },
  },
  {
    name: "a category name",
    phone: ({ api, id }) =>
      api.updateCategory(id("Renamed"), { name: "Renamed by phone" }),
    laptop: ({ api, id }) =>
      api.updateCategory(id("Renamed"), { name: "Renamed by laptop" }),
    differs: {
      "categories.name [Renamed]": ["Renamed by laptop", "Renamed by phone"],
    },
  },
  {
    name: "a money move",
    phone: ({ send, id, month }) =>
      send("budget/transfer-category", {
        month: month(0),
        amount: 500,
        from: id("Move from"),
        to: id("Move to"),
        currencyCode: "",
      }),
    laptop: setAmount(0, "Move from", 7_000),
    differs: {
      "zero_budgets.amount [Move from, month 0]": [7_000, 6_500],
      // The line ends with the day the move was applied.
      "notes.note [month 0]": [MOVED_LINE, MOVED_LINE],
    },
  },
  {
    name: "a money move undone before it was sent",
    phone: async ({ send, id, month }) => {
      await send("budget/transfer-category", {
        month: month(4),
        amount: 500,
        from: id("Undo from"),
        to: id("Undo to"),
        currencyCode: "",
      });
      await send("undo");
    },
    laptop: setAmount(4, "Undo from", 7_000),
    differs: {
      "zero_budgets.amount [Undo from, month 4]": [7_000, 5_000],
    },
  },
  {
    name: "a copied month",
    phone: ({ send, month }) =>
      send("budget/copy-previous-month", { month: month(2) }),
    laptop: async (device) => {
      await setAmount(1, "Copied source", 4_000)(device);
      await setAmount(2, "Copied target", 9_000)(device);
    },
    differs: {
      "zero_budgets.amount [Copied source, month 2]": [3_000, 4_000],
      "zero_budgets.amount [Copied target, month 2]": [9_000, 2_000],
    },
  },
  {
    name: "applied templates",
    phone: ({ send, month }) =>
      send("budget/apply-goal-template", { month: month(3) }),
    laptop: ({ api, id }) => api.updateNote(id("Template"), "#template 40"),
    differs: {
      "zero_budgets.amount [Template, month 3]": [2_500, 4_000],
      "zero_budgets.goal [Template, month 3]": [2_500, 4_000],
      // Actual also keeps what it read from the note.
      "categories.goal_def [Template]": [
        '[{"directive":"template","limit":null,"monthly":25,"priority":0,"type":"simple"}]',
        null,
      ],
    },
  },
  {
    name: "money held for next month",
    phone: ({ api, month }) => api.holdBudgetForNextMonth(month(0), 1_000),
    laptop: ({ api, month }) => api.holdBudgetForNextMonth(month(0), 500),
    differs: {
      "zero_budget_months.buffered [month 0]": [500, 1_500],
    },
  },
  {
    name: "a category deleted into another, re-budgeted since",
    phone: ({ api, id }) =>
      api.deleteCategory(id("Deleted source"), id("Deleted source into")),
    laptop: setAmount(0, "Deleted source", 8_000),
    differs: {
      "zero_budgets.amount [Deleted source into, month 0]": [6_000, 9_000],
    },
  },
  {
    name: "a category deleted into one re-budgeted since",
    phone: ({ api, id }) =>
      api.deleteCategory(id("Deleted target"), id("Deleted target into")),
    laptop: setAmount(0, "Deleted target into", 2_000),
    differs: {
      "zero_budgets.amount [Deleted target into, month 0]": [2_000, 7_000],
    },
  },
  {
    name: "a category deleted here and renamed there",
    phone: ({ api, id }) => api.deleteCategory(id("Deleted and renamed")),
    laptop: ({ api, id }) =>
      api.updateCategory(id("Deleted and renamed"), { name: "Renamed since" }),
  },
  {
    name: "a category moved to another group",
    phone: ({ send, id }) =>
      send("category-move", {
        id: id("Regrouped"),
        groupId: id("Twin group A"),
        targetId: null,
      }),
    laptop: ({ send, id }) =>
      send("category-move", {
        id: id("Regrouped"),
        groupId: id("Twin group B"),
        targetId: null,
      }),
    differs: {
      "categories.cat_group [Regrouped]": ["Twin group B", "Twin group A"],
    },
  },
  {
    name: "categories in a different order",
    phone: ({ send, id }) =>
      send("category-move", {
        id: id("Third"),
        groupId: id("Twin order"),
        targetId: id("First"),
      }),
    laptop: ({ send, id }) =>
      send("category-move", {
        id: id("Third"),
        groupId: id("Twin order"),
        targetId: id("Second"),
      }),
    differs: {
      "categories.sort_order [Third]": [6_144, 12_288],
    },
  },
  {
    name: "the same transaction field",
    phone: ({ api, id }) =>
      api.updateTransaction(id("Same field"), { amount: -2_000 }),
    laptop: ({ api, id }) =>
      api.updateTransaction(id("Same field"), { amount: -3_000 }),
  },
  {
    name: "different transaction fields",
    phone: ({ api, id }) =>
      api.updateTransaction(id("Two fields"), { amount: -2_000 }),
    laptop: ({ api, id }) =>
      api.updateTransaction(id("Two fields"), { cleared: false }),
  },
  {
    name: "a transaction deleted here and edited there",
    phone: ({ api, id }) => api.deleteTransaction(id("Deleted")),
    laptop: ({ api, id }) =>
      api.updateTransaction(id("Deleted"), { amount: -3_000 }),
    differs: {
      "transactions.tombstone [Deleted]": [1, 0],
    },
  },
  {
    name: "a transaction a third device changed",
    phone: ({ api, id }) =>
      api.updateTransaction(id("Third transaction"), { amount: -2_000 }),
    third: ({ api, id }) =>
      api.updateTransaction(id("Third transaction"), { amount: -3_000 }),
    differs: {
      "transactions.amount [Third transaction]": [-3_000, -2_000],
    },
  },
  {
    name: "a schedule",
    phone: ({ api, id }) =>
      api.updateSchedule(id("Edited schedule"), amountCondition(-2_000)),
    laptop: ({ api, id }) =>
      api.updateSchedule(id("Edited schedule"), amountCondition(-3_000)),
    differs: {
      "rules.conditions [Edited schedule]": [
        conditions(-3_000, false),
        conditions(-2_000, true),
      ],
      // Tandem writes the actions on every edit, with two keys Actual ignores, even when they didn't change.
      "rules.actions [Edited schedule]": [
        '[{"op":"link-schedule","value":"Edited schedule"}]',
        '[{"field":null,"op":"link-schedule","type":"id","value":"Edited schedule"}]',
      ],
    },
  },
  {
    name: "a schedule deleted here and renamed there",
    phone: ({ api, id }) => api.deleteSchedule(id("Deleted schedule")),
    laptop: ({ api, id }) =>
      api.updateSchedule(id("Deleted schedule"), { name: "Renamed since" }),
  },
  {
    name: "a skipped schedule",
    phone: ({ send, id }) =>
      send("schedule/skip-next-date", { id: id("Skipped schedule") }),
    laptop: ({ send, id }) =>
      send("schedule/skip-next-date", { id: id("Skipped schedule") }),
  },
  {
    name: "a posted schedule",
    phone: ({ send, id }) =>
      send("schedule/post-transaction", { id: id("Posted schedule") }),
    laptop: ({ send, id }) =>
      send("schedule/post-transaction", { id: id("Posted schedule") }),
    differs: {
      "transactions [Posted schedule, again]": [/"amount":-1000/, null],
    },
  },
];
