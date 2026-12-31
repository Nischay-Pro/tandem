import Link from "@docusaurus/Link";
import { useColorMode } from "@docusaurus/theme-common";
import useBaseUrl from "@docusaurus/useBaseUrl";
import Layout from "@theme/Layout";
import clsx from "clsx";
import {
  type KeyboardEvent,
  type ReactNode,
  useEffect,
  useRef,
  useState,
} from "react";
import styles from "./index.module.css";

interface AccentOption {
  id: string;
  name: string;
  light: string;
  dark: string;
  lightShot: string;
  darkShot: string;
}

const ACCENTS: AccentOption[] = [
  {
    id: "actual",
    name: "Actual Purple",
    light: "#7047e8",
    dark: "#b9a8ff",
    lightShot: "screenshots/accents/actual_purple-light.webp",
    darkShot: "screenshots/accents/actual_purple-dark.webp",
  },
  {
    id: "clarity",
    name: "Clarity",
    light: "#176b4b",
    dark: "#76dda6",
    lightShot: "screenshots/accents/clarity-light.webp",
    darkShot: "screenshots/accents/clarity-dark.webp",
  },
  {
    id: "warm",
    name: "Warm",
    light: "#a84d2a",
    dark: "#ffb98b",
    lightShot: "screenshots/accents/warm-light.webp",
    darkShot: "screenshots/accents/warm-dark.webp",
  },
  {
    id: "teal",
    name: "Teal",
    light: "#006c70",
    dark: "#54d7ce",
    lightShot: "screenshots/accents/teal-light.webp",
    darkShot: "screenshots/accents/teal-dark.webp",
  },
  {
    id: "blue",
    name: "Blue",
    light: "#0055a4",
    dark: "#85c1ff",
    lightShot: "screenshots/accents/blue-light.webp",
    darkShot: "screenshots/accents/blue-dark.webp",
  },
  {
    id: "violet",
    name: "Violet",
    light: "#6941a5",
    dark: "#c6aaff",
    lightShot: "screenshots/accents/violet-light.webp",
    darkShot: "screenshots/accents/violet-dark.webp",
  },
  {
    id: "amber",
    name: "Amber",
    light: "#8a4c00",
    dark: "#ffd08a",
    lightShot: "screenshots/accents/amber-light.webp",
    darkShot: "screenshots/accents/amber-dark.webp",
  },
  {
    id: "rose",
    name: "Rose",
    light: "#b22650",
    dark: "#ffabc1",
    lightShot: "screenshots/accents/rose-light.webp",
    darkShot: "screenshots/accents/rose-dark.webp",
  },
];

interface FeatureItem {
  badge: string;
  title: string;
  description: string;
  to: string;
  linkLabel: string;
}

const FEATURES: FeatureItem[] = [
  {
    badge: "Offline-first",
    title: "Direct Sync with Actual Budget",
    description:
      "Downloads your budgets directly from your Actual server, runs all budget math on-device, queues edits offline, and syncs Actual messages when you reconnect.",
    to: "/docs/using/offline-sync-and-conflicts",
    linkLabel: "How offline sync works →",
  },
  {
    badge: "Optional Service",
    title: "Tandem Extension Sync",
    description:
      "Add the lightweight self-hosted extension service alongside Actual to sync encrypted planning records — goals, debt payoff, retirement, and shared bills — across devices.",
    to: "/docs/using/tandem-extension",
    linkLabel: "Explore Extension Sync →",
  },
  {
    badge: "Automations",
    title: "Shortcuts, Tasker and Gemini",
    description:
      "Log purchases automatically with iOS App Intents, the native Android Tasker plugin, Android 16+ AppFunctions for Gemini, Google Assistant, and custom bank alert regexes.",
    to: "/docs/using/automations",
    linkLabel: "Build automations →",
  },
  {
    badge: "Banking and OCR",
    title: "Bank Sync and On-Device Receipts",
    description:
      "Connect SimpleFIN, GoCardless, Enable Banking, Pluggy.ai, or Akahu. Import CSV, TSV, OFX, QFX, and QIF statements on-device and scan receipts with bundled local OCR.",
    to: "/docs/using/bank-sync",
    linkLabel: "Imports and bank sync →",
  },
  {
    badge: "Every Screen",
    title: "Widgets, Wear OS and Apple Watch",
    description:
      "Check left-to-spend, upcoming schedules, net worth, and account balances from Android, Samsung Cover, iOS Home and Lock Screen widgets, Wear OS tiles, and Apple Watch complications.",
    to: "/docs/using/widgets",
    linkLabel: "Widgets and watch apps →",
  },
  {
    badge: "Zero-Knowledge",
    title: "Encrypted Budgets and Privacy Mode",
    description:
      "Biometric unlock on Android and iOS, two-finger double tap to hide amounts, optional name masking, custom proxy headers, LAN fallback, and self-signed certificate trust.",
    to: "/docs/using/security",
    linkLabel: "Security and connectivity →",
  },
];

interface DeviceShot {
  id: string;
  label: string;
  title: string;
  description: string;
  bullets: string[];
  lightSrc: string;
  darkSrc?: string;
  alt: string;
}

const DEVICE_SHOTS: DeviceShot[] = [
  {
    id: "foldable",
    label: "Foldables",
    title: "Two-pane editing on unfolded foldables",
    description:
      "Unfold your device to inspect activity and edit transactions side by side without losing your place in the register.",
    bullets: [
      "Hinge-aware and tabletop layouts",
      "Full splits, transfers, and one-tap templates",
      "Reconciled transaction edit protection",
    ],
    lightSrc: "screenshots/foldable-two-pane-light.webp",
    darkSrc: "screenshots/foldable-two-pane-dark.webp",
    alt: "Activity list and transaction detail side by side on an unfolded foldable",
  },
  {
    id: "ipad-accounts",
    label: "iPad Accounts",
    title: "Desktop-class account registers on iPad",
    description:
      "Review on-budget, off-budget, loan, and term-deposit accounts with running balances, custom account symbols, and hardware keyboard shortcuts.",
    bullets: [
      "On-device CSV, TSV, OFX, QFX, and QIF statement import",
      "Direct bank sync via 5 supported providers",
      "Multi-currency accounts with live exchange rates",
    ],
    lightSrc: "screenshots/ipad-accounts-light.webp",
    darkSrc: "screenshots/ipad-accounts-dark.webp",
    alt: "Accounts on iPad showing balances, quick actions, and recent activity beside the account list",
  },
  {
    id: "tablet-budget",
    label: "Android Tablet",
    title: "Full-width budget grids on Android tablets",
    description:
      "Plan the month across a spacious landscape layout with Assigned, Activity, and Available balances alongside category details.",
    bullets: [
      "Bulk grid actions, Copy Last Month, and Hold for Next Month",
      "One-tap Move Money to cover overspending",
      "Goal Templates and Auto-Assign",
    ],
    lightSrc: "screenshots/tablet-budget-light.webp",
    darkSrc: "screenshots/tablet-budget-dark.webp",
    alt: "Android tablet showing the two-pane monthly budget grid and category details",
  },
  {
    id: "ipad-reports",
    label: "iPad Reports",
    title: "Reports, cash flow, and dashboards",
    description:
      "Track net worth, spending trends, cash flow, and custom saved reports — all calculated locally on your device.",
    bullets: [
      "Custom Reports builder and saved Dashboards",
      "Monthly review, spending forecast, and bill calendar",
      "Budget Checkup to spot uncategorized or mismatched items",
    ],
    lightSrc: "screenshots/ipad-reports-light.webp",
    darkSrc: "screenshots/ipad-reports-dark.webp",
    alt: "iPad showing Tandem spending and cash flow reports",
  },
  {
    id: "category",
    label: "Category Insights",
    title: "Pacing and month-over-month category insights",
    description:
      "See immediately when a category is pacing over budget, compare against last month, and adjust funds in a tap.",
    bullets: [
      "Envelope and Tracking budget modes",
      "Per-category rollover and target tracking",
      "Instant comparison with prior months",
    ],
    lightSrc: "screenshots/category-insights-light.webp",
    darkSrc: "screenshots/category-insights-dark.webp",
    alt: "Category insights showing over-budget pacing and comparison with last month",
  },
  {
    id: "apple-watch",
    label: "Apple Watch",
    title: "Apple Watch on your wrist",
    description:
      "Check your left-to-spend balance, see upcoming schedules, and log quick purchases right from Apple Watch — plus complications and Smart Stack bill-day relevance.",
    bullets: [
      "Glance view with per-day allowance and pinned categories",
      "Upcoming schedules screen and due-day Smart Stack widgets",
      "Fast keypad Quick Add synced back to your iPhone",
    ],
    lightSrc: "screenshots/apple-watch-showcase.webp",
    alt: "Apple Watch showing Tandem glance, upcoming schedules, and quick add screens",
  },
  {
    id: "wear-os",
    label: "Wear OS",
    title: "Wear OS app, Tiles, and Complications",
    description:
      "Glance at your budget tile, check upcoming schedules, or log an expense by keypad or voice on Wear OS watches.",
    bullets: [
      "Native Wear OS Tiles for Left to Spend and Next Bill",
      "Watch-face complications with category picker",
      "Keypad and voice Quick Add straight from your wrist",
    ],
    lightSrc: "screenshots/wear-os-showcase.webp",
    alt: "Wear OS showing Tandem glance, tile, upcoming schedules, and quick add screens",
  },
];

interface CapabilityItem {
  name: string;
  detail: string;
}

interface CapabilityGroup {
  id: string;
  label: string;
  heading: string;
  summary: string;
  lightSrc: string;
  darkSrc: string;
  alt: string;
  caption: string;
  items: CapabilityItem[];
}

const CAPABILITY_GROUPS: CapabilityGroup[] = [
  {
    id: "budgeting",
    label: "Budgeting and Control",
    heading: "Budget by the same rules as Actual",
    summary:
      "Envelope or tracking budgets, rules, schedules, and payee cleanup, all editable from your phone with the full change history a tap away.",
    lightSrc: "screenshots/features/rules-schedules-payees-light.webp",
    darkSrc: "screenshots/features/rules-schedules-payees-dark.webp",
    alt: "Tandem Budget Rules, Upcoming Schedules, Payees, and Bill Calendar screens",
    caption: "Budget Rules · Upcoming Schedules · Payees · Bill Calendar",
    items: [
      {
        name: "Envelope and Tracking Budgets",
        detail:
          "Assign every dollar or track spending with rollover, Move Money, and Hold for Next Month.",
      },
      {
        name: "Budget Rules and Diagnostics",
        detail: "Create, edit, and test Actual rules right from your device.",
      },
      {
        name: "Schedules and Bill Discovery",
        detail:
          "Create, post, and skip recurring bills — plus automatic schedule detection.",
      },
      {
        name: "Payees and Cleanup",
        detail:
          "Merge, rename, and remove unused payees to keep your ledger tidy.",
      },
      {
        name: "Budget Checkup",
        detail:
          "Find uncategorized transactions, overspent categories, and data issues in one place.",
      },
      {
        name: "Templates, Splits and OCR",
        detail:
          "One-tap transaction templates, multi-line splits, and on-device receipt scanning.",
      },
      {
        name: "Change History",
        detail:
          "Inspect recent edits and undo any change whenever you need to.",
      },
      {
        name: "Home Personalization",
        detail:
          "Reorder or hide Home sections, pin favorite tools, and switch Minimal or Advanced tabs.",
      },
      {
        name: "Multi-Currency",
        detail:
          "Track accounts in other currencies with automatic exchange rate lookups.",
      },
    ],
  },
  {
    id: "reports",
    label: "Reports and Insights",
    heading: "See where the money went",
    summary:
      "Reports, dashboards, forecasts, and monthly reviews are calculated on your device, so they work even when you are offline.",
    lightSrc: "screenshots/features/insights-reports-light.webp",
    darkSrc: "screenshots/features/insights-reports-dark.webp",
    alt: "Tandem Monthly Review, Spending Trends, Spending Forecast, and Cash Flow screens",
    caption: "Monthly Review · Spending Trends · Spending Forecast · Cash Flow",
    items: [
      {
        name: "Custom Reports Builder",
        detail:
          "Build and save custom charts filtered by accounts, categories, payees, and date ranges.",
      },
      {
        name: "Dashboards",
        detail:
          "Combine key metrics and saved reports into glanceable overview boards.",
      },
      {
        name: "Monthly Review",
        detail:
          "Walk through income, spending, savings rate, and biggest movers each month.",
      },
      {
        name: "Year in Review",
        detail:
          "Ride through your year on a tandem each December, then share a picture of it.",
      },
      {
        name: "Spending Trends",
        detail:
          "Spot rising or falling categories over time across months and years.",
      },
      {
        name: "Spending Forecast",
        detail:
          "Project upcoming spending and balances based on your pace and scheduled bills.",
      },
      {
        name: "Cash Flow",
        detail:
          "Compare money in versus money out across accounts and time periods.",
      },
      {
        name: "Subscriptions",
        detail:
          "See all recurring services and their monthly or annual cost at a glance.",
      },
      {
        name: "Bill Calendar",
        detail:
          "View upcoming scheduled payments and due dates on a calendar timeline.",
      },
      {
        name: "Transaction Review Queue",
        detail:
          "Approve, categorize, and clear imported or automated transactions quickly.",
      },
    ],
  },
  {
    id: "planning",
    label: "Financial Planning",
    heading: "Plan the years ahead",
    summary:
      "Model what-ifs, savings goals, debt payoff, and retirement against your real numbers, then share bills with the people you live with.",
    lightSrc: "screenshots/features/planning-goals-debt-light.webp",
    darkSrc: "screenshots/features/planning-goals-debt-dark.webp",
    alt: "Tandem What If, Extra Money, Goal Timeline, and Debt Payoff screens",
    caption: "What If · Extra Money · Goal Timeline · Debt Payoff",
    items: [
      {
        name: "What If Scenarios",
        detail:
          "Model income changes, big purchases, or life transitions against your real numbers.",
      },
      {
        name: "Extra Money",
        detail:
          "Compare putting a windfall toward employer match, debt, savings, or goals.",
      },
      {
        name: "Goal Timeline",
        detail:
          "Track savings targets, target dates, and monthly contribution pace.",
      },
      {
        name: "Debt Payoff",
        detail:
          "Compare snowball and avalanche strategies alongside loan and term-deposit tracking.",
      },
      {
        name: "Retirement and Savings",
        detail:
          "Plan 401(k), IRA, HSA, RRSP room, employer match, plan limits, and public pensions.",
      },
      {
        name: "Where You’ve Lived and Relocation",
        detail:
          "Track residence history and model moving between countries or cities.",
      },
      {
        name: "Reimbursements",
        detail:
          "Track work or shared expenses waiting to be paid back without distorting your budget.",
      },
      {
        name: "Shared Bills",
        detail:
          "Split recurring bills with partners or roommates and record partial payments.",
      },
      {
        name: "Household",
        detail:
          "Coordinate shared household planning across devices with optional encrypted sync.",
      },
    ],
  },
  {
    id: "platforms",
    label: "Sync, Privacy and Platforms",
    heading: "Private by default",
    summary:
      "Bank sync, statement imports, encrypted backups, and biometric lock, with sign-in that works behind your own proxy.",
    lightSrc: "screenshots/features/automations-banking-security-light.webp",
    darkSrc: "screenshots/features/automations-banking-security-dark.webp",
    alt: "Tandem Automation, Bank Connections, Privacy and Security, and Export and Backup screens",
    caption:
      "Automation · Bank Connections · Privacy and Security · Export and Backup",
    items: [
      {
        name: "5 Bank Sync Providers",
        detail:
          "Connect SimpleFIN, GoCardless, Enable Banking, Pluggy.ai, or Akahu.",
      },
      {
        name: "On-Device Statement Imports",
        detail:
          "Import CSV, TSV, OFX, QFX, and QIF files with local duplicate matching.",
      },
      {
        name: "Encrypted and WebDAV Backups",
        detail:
          "Manual or scheduled full backups with optional passphrase encryption and WebDAV upload.",
      },
      {
        name: "OpenID and Access Proxies",
        detail:
          "Password or OpenID sign-in, custom HTTP headers, LAN fallback, and self-signed TLS trust.",
      },
      {
        name: "Biometrics and Privacy Mode",
        detail:
          "Android and iOS biometric lock, two-finger double tap to hide amounts, and name masking.",
      },
      {
        name: "Widgets and Watch Apps",
        detail:
          "Android, Samsung Cover, and iOS widgets plus Wear OS and Apple Watch apps.",
      },
    ],
  },
];

interface AutomationRecipe {
  id: string;
  label: string;
  title: string;
  summary: string;
  snippet: string;
  to: string;
}

const AUTOMATION_RECIPES: AutomationRecipe[] = [
  {
    id: "shortcuts",
    label: "Apple Shortcuts",
    title: "Auto-log Apple Pay taps with iOS App Intents",
    summary:
      "Trigger Log transaction automatically when you tap Wallet, with 30-day duplicate protection and one-tap Undo notifications.",
    snippet: `Trigger: When I tap any Wallet card
Action:  Tandem → Log transaction
  Amount:      Shortcut Input (Amount)
  Type:        Money out
  Account:     Everyday checking
  Payee:       Shortcut Input (Merchant)
  External ID: applepay-<Transaction Time>`,
    to: "/docs/using/automations/apple-shortcuts",
  },
  {
    id: "tasker",
    label: "Android Tasker",
    title: "Native Tasker actions, events, and %tandem_* variables",
    summary:
      "Log expenses from bank notifications or trigger alerts when a category goes over budget or a schedule is due today.",
    snippet: `Profile: Event → Tandem → Category overspent
  Category filter: Groceries
Task:    Notify "Groceries overspent by %tandem_overspent_by"

Action:  Plugin → Tandem → Add transaction
  amount: -12.40 | payee: Corner Cafe | account: Everyday checking
  Output: %tandem_transaction_id`,
    to: "/docs/using/automations/tasker",
  },
  {
    id: "gemini",
    label: "Gemini and Assistant",
    title: "Android 16+ AppFunctions and voice queries",
    summary:
      "Ask Gemini to log expenses, transfer money, or check your left-to-spend balance directly through TandemAppFunctionService.",
    snippet: `"Log $18.50 at Corner Cafe on Everyday checking in Tandem"
  → logTransaction({ amount: "18.50", direction: "out",
                     account: "Everyday checking", payee: "Corner Cafe" })

"How much is left for Groceries in Tandem?"
  → leftToSpend({ category: "Groceries" })`,
    to: "/docs/using/automations/gemini",
  },
  {
    id: "regex",
    label: "Bank Alert Regex",
    title: "Share any bank SMS or alert with custom capture groups",
    summary:
      "Define custom named regex patterns in Settings → Automation to parse local bank alerts on Android Share or iOS Share Extension.",
    snippet: `Spent (?<amount>[0-9.,]+) at (?<payee>.+?) on (?<account>.+?)\\s+Ref (?<ref>\\w+)

// Also works when encrypted budgets are locked:
// Sealed locally with a P-384 + ML-KEM-768 hybrid until next unlock.`,
    to: "/docs/using/automations/payment-messages",
  },
];

type DownloadIcon = "play" | "package" | "phone" | "watch";

interface DownloadOption {
  label: string;
  detail: string;
  to: string;
  icon: DownloadIcon;
  primary?: boolean;
}

const DOWNLOAD_ICON_PATHS: Record<DownloadIcon, ReactNode> = {
  play: (
    <path
      fill="currentColor"
      d="M22.018 13.298l-3.919 2.218-3.515-3.493 3.543-3.521 3.891 2.202a1.49 1.49 0 0 1 0 2.594zM1.337.924a1.486 1.486 0 0 0-.112.568v21.017c0 .217.045.419.124.6l11.155-11.087L1.337.924zm12.207 10.065l3.258-3.238L3.45.195a1.466 1.466 0 0 0-.946-.179l11.04 10.973zm0 2.067l-11 10.933c.298.036.612-.016.906-.183l13.324-7.54-3.23-3.21z"
    />
  ),
  package: (
    <path
      fill="currentColor"
      d="M20.472,10.081H3.528c-0.877,0-1.589,0.711-1.589,1.589v10.59c0,0.877,0.711,1.589,1.589,1.589h16.944 c0.877,0,1.589-0.711,1.589-1.589V11.67C22.061,10.792,21.349,10.081,20.472,10.081z M12,22.525c-3.066,0-5.56-2.494-5.56-5.56 s2.494-5.56,5.56-5.56c3.066,0,5.56,2.494,5.56,5.56S15.066,22.525,12,22.525z M12,12.411c-2.511,0-4.554,2.043-4.554,4.554 S9.489,21.519,12,21.519s4.554-2.043,4.554-4.554S14.511,12.411,12,12.411z M12,20.274c-1.563,0-2.881-1.103-3.221-2.568h1.67 c0.275,0.581,0.859,0.979,1.551,0.979c0.96,0,1.721-0.761,1.721-1.721c0-0.96-0.761-1.721-1.721-1.721 c-0.649,0-1.2,0.352-1.493,0.874H8.805c0.378-1.412,1.669-2.462,3.195-2.462c1.818,0,3.309,1.491,3.309,3.309 C15.309,18.783,13.818,20.274,12,20.274z M23.849,0.396c-0.001,0.001-0.002,0.002-0.002,0.003 c-0.002-0.002-0.004-0.003-0.006-0.005c0.001-0.001,0.002-0.003,0.004-0.004c-0.116-0.137-0.279-0.231-0.519-0.238 c-0.202,0.005-0.391,0.097-0.512,0.259l-1.818,2.353c-0.164-0.058-0.339-0.095-0.523-0.095H3.528c-0.184,0-0.358,0.038-0.523,0.095 L1.187,0.41c-0.121-0.162-0.31-0.253-0.512-0.259c-0.24,0.006-0.403,0.1-0.519,0.238c0.001,0.001,0.002,0.003,0.004,0.004 C0.157,0.395,0.155,0.397,0.153,0.399C0.153,0.398,0.152,0.397,0.151,0.396C0.085,0.474-0.146,0.822,0.139,1.22l1.909,2.471 C1.981,3.867,1.94,4.057,1.94,4.257v3.707c0,0.877,0.711,1.589,1.589,1.589h16.944c0.877,0,1.589-0.711,1.589-1.589V4.257 c0-0.2-0.041-0.39-0.109-0.566l1.909-2.471C24.146,0.822,23.915,0.474,23.849,0.396z M6.904,8.228c-0.987,0-1.787-0.8-1.787-1.787 s0.8-1.787,1.787-1.787s1.787,0.8,1.787,1.787S7.891,8.228,6.904,8.228z M17.229,8.228c-0.987,0-1.787-0.8-1.787-1.787 s0.8-1.787,1.787-1.787c0.987,0,1.787,0.8,1.787,1.787S18.216,8.228,17.229,8.228z"
    />
  ),
  phone: (
    <path
      fill="currentColor"
      d="M12.152 6.896c-.948 0-2.415-1.078-3.96-1.04-2.04.027-3.91 1.183-4.961 3.014-2.117 3.675-.546 9.103 1.519 12.09 1.013 1.454 2.208 3.09 3.792 3.039 1.52-.065 2.09-.987 3.935-.987 1.831 0 2.35.987 3.96.948 1.637-.026 2.676-1.48 3.676-2.948 1.156-1.688 1.636-3.325 1.662-3.415-.039-.013-3.182-1.221-3.22-4.857-.026-3.04 2.48-4.494 2.597-4.559-1.429-2.09-3.623-2.324-4.39-2.376-2-.156-3.675 1.09-4.61 1.09zM15.53 3.83c.843-1.012 1.4-2.427 1.245-3.83-1.207.052-2.662.805-3.532 1.818-.78.896-1.454 2.338-1.273 3.714 1.338.104 2.715-.688 3.559-1.701"
    />
  ),
  watch: (
    <path
      fill="currentColor"
      d="M8.416 21.1346c-.9687 0-1.8938-.56-2.3135-1.5015L.2193 6.4198C-.3488 5.1432.2248 3.6472 1.5014 3.079c1.2767-.5681 2.7727.0055 3.3408 1.2821l5.8832 13.2133c.5681 1.2767-.0055 2.7727-1.2821 3.3408a2.5254 2.5254 0 01-1.0273.2194zm7.1952.0368c-.891 0-1.7412-.515-2.1268-1.3816L7.39 6.1024C6.867 4.9279 7.3955 3.5532 8.5686 3.03c1.173-.5218 2.5492.0054 3.0724 1.1785l6.0943 13.6888c.5232 1.1745-.0054 2.5492-1.1785 3.0724a2.3111 2.3111 0 01-.9456.2017zM24 5.195a2.3271 2.3271 0 01-2.3271 2.327 2.3271 2.3271 0 01-2.3271-2.327 2.3271 2.3271 0 012.327-2.3271A2.3271 2.3271 0 0124 5.1949zm-2.6119 5.116a2.4892 2.4892 0 01-2.4892 2.4893 2.4892 2.4892 0 01-2.4893-2.4892 2.4892 2.4892 0 012.4893-2.4893 2.4892 2.4892 0 012.4892 2.4893Z"
    />
  ),
};

function DownloadGlyph({ icon }: { icon: DownloadIcon }): ReactNode {
  return (
    <svg
      className={styles.downloadIcon}
      viewBox="0 0 24 24"
      fill="currentColor"
      aria-hidden="true"
    >
      {DOWNLOAD_ICON_PATHS[icon]}
    </svg>
  );
}

const DOWNLOADS: DownloadOption[] = [
  {
    label: "Google Play",
    icon: "play",
    detail: "Android beta",
    to: "/docs/using/install/google-play",
    primary: true,
  },
  {
    label: "F-Droid",
    icon: "package",
    detail: "Tandem repository",
    to: "/docs/using/install/f-droid",
  },
  {
    label: "App Store",
    icon: "phone",
    detail: "TestFlight beta",
    to: "/docs/using/install/iphone-and-ipad",
  },
  {
    label: "Wear OS",
    icon: "watch",
    detail: "Watch app",
    to: "/docs/using/install/wear-os",
  },
];

const TRUST_POINTS = [
  "Free forever, no account",
  "Local-first and offline-ready",
  "Open source under AGPL-3.0",
  "Works with your own Actual server",
];

function CheckIcon(): ReactNode {
  return (
    <svg
      viewBox="0 0 20 20"
      width="18"
      height="18"
      aria-hidden="true"
      focusable="false"
    >
      <circle cx="10" cy="10" r="9" fill="currentColor" opacity="0.16" />
      <path
        d="M6 10.4l2.6 2.6L14 7.6"
        fill="none"
        stroke="currentColor"
        strokeWidth="2"
        strokeLinecap="round"
        strokeLinejoin="round"
      />
    </svg>
  );
}

function ThemedScreenshot({
  lightSrc,
  darkSrc,
  alt,
  className,
  forcedMode,
}: {
  lightSrc: string;
  darkSrc?: string;
  alt: string;
  className?: string;
  forcedMode?: "light" | "dark";
}): ReactNode {
  const { colorMode } = useColorMode();
  const mode = forcedMode ?? colorMode;
  const resolved = mode === "dark" && darkSrc ? darkSrc : lightSrc;
  const src = useBaseUrl(resolved);
  return <img src={src} alt={alt} className={className} loading="lazy" />;
}

type PreviewMode = "auto" | "light" | "dark";

function TabBar({
  idPrefix,
  label,
  items,
  activeId,
  onSelect,
}: {
  idPrefix: string;
  label: string;
  items: ReadonlyArray<{ id: string; label: string }>;
  activeId: string;
  onSelect: (id: string) => void;
}): ReactNode {
  const onKeyDown = (event: KeyboardEvent<HTMLDivElement>): void => {
    const index = items.findIndex((item) => item.id === activeId);
    const next =
      event.key === "ArrowRight"
        ? (index + 1) % items.length
        : event.key === "ArrowLeft"
          ? (index - 1 + items.length) % items.length
          : event.key === "Home"
            ? 0
            : event.key === "End"
              ? items.length - 1
              : -1;
    if (next < 0) return;
    event.preventDefault();
    onSelect(items[next].id);
    document.getElementById(`${idPrefix}-tab-${items[next].id}`)?.focus();
  };
  return (
    <div className={styles.tabBarWrap}>
      <div
        className="segmented"
        role="tablist"
        aria-label={label}
        onKeyDown={onKeyDown}
      >
        {items.map((item) => (
          <button
            key={item.id}
            id={`${idPrefix}-tab-${item.id}`}
            type="button"
            role="tab"
            aria-selected={item.id === activeId}
            aria-controls={`${idPrefix}-panel`}
            tabIndex={item.id === activeId ? 0 : -1}
            className="segmented__option tactile"
            onClick={() => onSelect(item.id)}
          >
            {item.label}
          </button>
        ))}
      </div>
    </div>
  );
}

const tabPanel = (idPrefix: string, activeId: string) => ({
  id: `${idPrefix}-panel`,
  role: "tabpanel",
  "aria-labelledby": `${idPrefix}-tab-${activeId}`,
});

function PreviewModeToggle({
  mode,
  onChange,
}: {
  mode: PreviewMode;
  onChange: (mode: PreviewMode) => void;
}): ReactNode {
  return (
    <div className={styles.modeToggleRow}>
      <span className={styles.modeToggleLabel}>Preview theme</span>
      <div className="segmented" role="group" aria-label="Preview theme">
        {(["auto", "light", "dark"] as const).map((m) => (
          <button
            key={m}
            type="button"
            aria-pressed={mode === m}
            className="segmented__option tactile"
            onClick={() => onChange(m)}
          >
            {m === "auto" ? "Auto" : m === "light" ? "Light" : "Dark"}
          </button>
        ))}
      </div>
    </div>
  );
}

function SectionHeader({
  eyebrow,
  title,
  subtitle,
}: {
  eyebrow: string;
  title: string;
  subtitle?: ReactNode;
}): ReactNode {
  return (
    <div className={styles.sectionHeader}>
      <span className={styles.sectionEyebrow}>{eyebrow}</span>
      <h2 className={styles.sectionTitle}>{title}</h2>
      {subtitle && <p className={styles.sectionSubtitle}>{subtitle}</p>}
    </div>
  );
}

function FeatureBlock({
  group,
  index,
}: {
  group: CapabilityGroup;
  index: number;
}): ReactNode {
  return (
    <article
      className={clsx(
        styles.featureBlock,
        index % 2 === 1 && styles.featureBlockReverse,
      )}
    >
      <div className={styles.featureBlockMedia}>
        <ThemedScreenshot
          lightSrc={group.lightSrc}
          darkSrc={group.darkSrc}
          alt={group.alt}
          className={styles.featureBlockImg}
        />
        <p className={styles.featureBlockCaption}>{group.caption}</p>
      </div>
      <div className={styles.featureBlockCopy}>
        <span className={styles.sectionEyebrow}>{group.label}</span>
        <h2>{group.heading}</h2>
        <p>{group.summary}</p>
        <ul className={styles.featureList}>
          {group.items.map((item) => (
            <li key={item.name}>{item.name}</li>
          ))}
        </ul>
        <Link className={styles.textLink} to="/docs/using/features">
          Read the feature guide →
        </Link>
      </div>
    </article>
  );
}

function HomeContent(): ReactNode {
  const { colorMode } = useColorMode();

  const [activeAccent, setActiveAccent] = useState(ACCENTS[0].id);
  const [activeDevice, setActiveDevice] = useState(DEVICE_SHOTS[0].id);
  const [devicePreviewMode, setDevicePreviewMode] =
    useState<PreviewMode>("auto");
  const [accentPreviewMode, setAccentPreviewMode] =
    useState<PreviewMode>("auto");
  const [activeRecipe, setActiveRecipe] = useState(AUTOMATION_RECIPES[0].id);
  const [copyState, setCopyState] = useState<"idle" | "copied" | "failed">(
    "idle",
  );
  const copyTimer = useRef<number | undefined>(undefined);

  const currentAccent =
    ACCENTS.find((a) => a.id === activeAccent) ?? ACCENTS[0];
  const currentDevice =
    DEVICE_SHOTS.find((d) => d.id === activeDevice) ?? DEVICE_SHOTS[0];
  const currentRecipe =
    AUTOMATION_RECIPES.find((r) => r.id === activeRecipe) ??
    AUTOMATION_RECIPES[0];

  useEffect(() => {
    const accent = ACCENTS.find((a) => a.id === activeAccent) ?? ACCENTS[0];
    const root = document.documentElement;
    if (accent.id === "actual") {
      root.style.removeProperty("--ifm-color-primary");
      root.style.removeProperty("--tandem-live-accent");
    } else {
      const hex = colorMode === "dark" ? accent.dark : accent.light;
      root.style.setProperty("--ifm-color-primary", hex);
      root.style.setProperty("--tandem-live-accent", accent.light);
    }
    return () => {
      root.style.removeProperty("--ifm-color-primary");
      root.style.removeProperty("--tandem-live-accent");
    };
  }, [activeAccent, colorMode]);

  useEffect(() => () => window.clearTimeout(copyTimer.current), []);

  const showCopyState = (state: "copied" | "failed"): void => {
    setCopyState(state);
    window.clearTimeout(copyTimer.current);
    copyTimer.current = window.setTimeout(() => setCopyState("idle"), 1800);
  };

  const handleCopy = async (): Promise<void> => {
    try {
      await navigator.clipboard.writeText(currentRecipe.snippet);
      showCopyState("copied");
    } catch {
      showCopyState("failed");
    }
  };

  return (
    <main className={styles.page}>
      <section className={styles.hero}>
        <div className={styles.heroInner}>
          <h1 className={styles.heroTitle}>
            Your Actual Budget, <span>everywhere.</span>
          </h1>
          <p className={styles.heroSubtitle}>
            A free, local-first mobile app for your self-hosted Actual Budget
            server.
          </p>
          <div className={styles.downloads}>
            {DOWNLOADS.map((option) => (
              <Link
                key={option.label}
                to={option.to}
                className={clsx(
                  "tactile tactile-btn",
                  option.primary && "tactile-btn--accent",
                  styles.downloadBtn,
                )}
              >
                <DownloadGlyph icon={option.icon} />
                <span className={styles.downloadText}>
                  <span className={styles.downloadLabel}>{option.label}</span>
                  <span className={styles.downloadDetail}>{option.detail}</span>
                </span>
              </Link>
            ))}
          </div>
          <div className={styles.heroLinks}>
            <Link className={styles.textLink} to="/docs/">
              Read the docs →
            </Link>
            <Link
              className={styles.textLink}
              href="https://discord.gg/cFBCySFqvn"
            >
              <svg
                width="18"
                height="18"
                viewBox="0 0 24 24"
                fill="currentColor"
                aria-hidden="true"
              >
                <path d="M20.317 4.37a19.8 19.8 0 0 0-4.885-1.515c-.21.375-.455.88-.624 1.282a18.27 18.27 0 0 0-5.42 0 12.64 12.64 0 0 0-.63-1.282 19.74 19.74 0 0 0-4.888 1.52C.779 8.952-.06 13.416.36 17.817a19.9 19.9 0 0 0 5.993 3.025 14.2 14.2 0 0 0 1.283-2.077 12.93 12.93 0 0 1-2.02-.964c.17-.124.336-.253.497-.386 3.893 1.815 8.117 1.815 11.964 0 .163.133.33.262.498.386-.64.377-1.318.7-2.023.966a14.13 14.13 0 0 0 1.283 2.075 19.85 19.85 0 0 0 5.997-3.027c.493-5.102-.84-9.525-3.515-13.445ZM8.02 15.12c-1.17 0-2.132-1.074-2.132-2.39s.94-2.39 2.132-2.39c1.193 0 2.154 1.084 2.132 2.39 0 1.316-.939 2.39-2.132 2.39Zm7.88 0c-1.171 0-2.133-1.074-2.133-2.39s.94-2.39 2.132-2.39c1.193 0 2.154 1.084 2.132 2.39 0 1.316-.939 2.39-2.132 2.39Z" />
              </svg>
              Join our Discord
            </Link>
          </div>
        </div>
        <div className={styles.heroShot}>
          <ThemedScreenshot
            lightSrc="screenshots/hero-light.webp"
            darkSrc="screenshots/hero-dark.webp"
            alt="Tandem on iPhone and Android showing a budget, recent activity, spending reports, and category insights"
            className={styles.heroScreenshot}
          />
        </div>
        <ul className={styles.trustRow}>
          {TRUST_POINTS.map((point) => (
            <li key={point}>
              <CheckIcon />
              {point}
            </li>
          ))}
        </ul>
      </section>

      <section className={styles.section}>
        {CAPABILITY_GROUPS.map((group, index) => (
          <FeatureBlock key={group.id} group={group} index={index} />
        ))}
      </section>

      <section className={styles.section}>
        <SectionHeader
          eyebrow="What Tandem supports"
          title="Built for daily budgeting, engineered for self-hosters"
          subtitle="Actual remains your source of truth. Tandem brings native speed, offline resilience, deep platform integrations, and financial planning to every device you carry."
        />
        <div className={styles.cardGrid}>
          {FEATURES.map((item) => (
            <Link
              key={item.title}
              to={item.to}
              className={clsx("tactile tactile-card", styles.card)}
            >
              <span className={styles.cardBadge}>{item.badge}</span>
              <h3 className={styles.cardTitle}>{item.title}</h3>
              <p className={styles.cardText}>{item.description}</p>
              <span className={styles.cardLink}>{item.linkLabel}</span>
            </Link>
          ))}
        </div>
      </section>

      <section className={styles.section}>
        <SectionHeader
          eyebrow="Device tour"
          title="Tailored for phones, foldables, tablets, iPad, and watches"
          subtitle="Switch devices, flip between light and dark screenshots, and click any screenshot to zoom."
        />
        <TabBar
          idPrefix="devices"
          label="Device screenshots"
          items={DEVICE_SHOTS}
          activeId={currentDevice.id}
          onSelect={setActiveDevice}
        />
        <div
          className={clsx("tactile-card", styles.stage, styles.showcaseRow)}
          {...tabPanel("devices", currentDevice.id)}
        >
          <div className={styles.showcaseCopy}>
            <h3>{currentDevice.title}</h3>
            <p>{currentDevice.description}</p>
            <ul className={styles.showcaseBullets}>
              {currentDevice.bullets.map((bullet) => (
                <li key={bullet}>
                  <CheckIcon />
                  {bullet}
                </li>
              ))}
            </ul>
            {currentDevice.darkSrc && (
              <PreviewModeToggle
                mode={devicePreviewMode}
                onChange={setDevicePreviewMode}
              />
            )}
          </div>
          <div className={styles.showcaseMedia}>
            <ThemedScreenshot
              lightSrc={currentDevice.lightSrc}
              darkSrc={currentDevice.darkSrc}
              forcedMode={
                devicePreviewMode === "auto" ? undefined : devicePreviewMode
              }
              alt={currentDevice.alt}
              className={styles.showcaseImg}
            />
          </div>
        </div>
      </section>

      <section className={styles.section}>
        <SectionHeader
          eyebrow="Make it yours"
          title="Eight accents, with light, dark, and pure black themes"
          subtitle="Pick an accent to preview the real app and retheme this page in that palette."
        />
        <div className={clsx("tactile-card", styles.stage, styles.showcaseRow)}>
          <div className={styles.showcaseCopy}>
            <h3>{currentAccent.name}</h3>
            <p>
              Every built-in Tandem palette adjusts backgrounds, surfaces,
              borders, and controls across light, dark, and pure black modes
              while preserving high-contrast readability.
            </p>
            <div
              className={styles.accentSwatches}
              role="group"
              aria-label="Preview app accents"
            >
              {ACCENTS.map((accent) => (
                <button
                  key={accent.id}
                  type="button"
                  title={accent.name}
                  aria-label={accent.name}
                  aria-pressed={activeAccent === accent.id}
                  className={clsx("tactile", styles.swatch)}
                  style={{
                    backgroundColor:
                      colorMode === "dark" ? accent.dark : accent.light,
                  }}
                  onClick={() => setActiveAccent(accent.id)}
                />
              ))}
            </div>
            <PreviewModeToggle
              mode={accentPreviewMode}
              onChange={setAccentPreviewMode}
            />
          </div>
          <div className={styles.showcaseMedia}>
            <ThemedScreenshot
              lightSrc={currentAccent.lightShot}
              darkSrc={currentAccent.darkShot}
              forcedMode={
                accentPreviewMode === "auto" ? undefined : accentPreviewMode
              }
              alt={`Tandem shown in ${currentAccent.name} accent theme`}
              className={styles.accentScreenshot}
            />
          </div>
        </div>
      </section>

      <section className={styles.section}>
        <SectionHeader
          eyebrow="Two ways to run Tandem with Actual"
          title="Start with Actual alone, add Extension Sync when you want more"
          subtitle="You do not need an extra server to use Tandem. Add the optional Tandem Extension Sync service alongside Actual only if you want end-to-end encrypted cross-device sync for Tandem planning records."
        />
        <div className={styles.splitCompare}>
          <div className={clsx("tactile-card", styles.compareCard)}>
            <span className={styles.compareTag}>Zero extra server</span>
            <h3>Direct to Actual Budget</h3>
            <p>
              Point Tandem at your existing Actual Budget HTTPS address (with
              password, OpenID, custom headers, or self-signed cert trust).
            </p>
            <ul className={styles.compareList}>
              <li>
                <CheckIcon />
                All budgets, accounts, transactions, splits, and payees
              </li>
              <li>
                <CheckIcon />
                Envelope and Tracking budgets, schedules, and rules
              </li>
              <li>
                <CheckIcon />
                Encrypted Actual budgets with biometric unlock
              </li>
              <li>
                <CheckIcon />
                Bank sync, statement imports, widgets, watches and automations
              </li>
            </ul>
            <Link className={styles.textLink} to="/docs/using/install">
              Install and connect to Actual →
            </Link>
          </div>
          <div
            className={clsx(
              "tactile-card",
              styles.compareCard,
              styles.compareCardAccent,
            )}
          >
            <span className={styles.compareTag}>Optional add-on</span>
            <h3>+ Tandem Extension Sync Service</h3>
            <p>
              Run a tiny Node.js + PostgreSQL service behind your reverse proxy
              at <code>/extension/v1/*</code> to sync Tandem-only planning data
              as ciphertext.
            </p>
            <ul className={styles.compareList}>
              <li>
                <CheckIcon />
                Savings goals, timelines, and What-if scenarios
              </li>
              <li>
                <CheckIcon />
                Debt payoff plans and retirement / contribution tracking
              </li>
              <li>
                <CheckIcon />
                Shared bills, reimbursements, residence, and household data
              </li>
              <li>
                <CheckIcon />
                Zero-knowledge encrypted: server never sees plaintext
              </li>
            </ul>
            <Link className={styles.textLink} to="/docs/using/tandem-extension">
              Learn about Extension Sync →
            </Link>
          </div>
        </div>
      </section>

      <section className={styles.section}>
        <SectionHeader
          eyebrow="Automations"
          title="Log transactions without opening the app"
          subtitle="Opt-in, privacy-gated automations with 30-day duplicate protection, one-tap Undo notifications, and sealed inbox support for locked encrypted budgets."
        />
        <TabBar
          idPrefix="automations"
          label="Automation platforms"
          items={AUTOMATION_RECIPES}
          activeId={currentRecipe.id}
          onSelect={(id) => {
            setActiveRecipe(id);
            window.clearTimeout(copyTimer.current);
            setCopyState("idle");
          }}
        />
        <div
          className={clsx("tactile-card", styles.stage, styles.recipeStage)}
          {...tabPanel("automations", currentRecipe.id)}
        >
          <div className={styles.recipeHeader}>
            <h3>{currentRecipe.title}</h3>
            <p>{currentRecipe.summary}</p>
          </div>
          <div className={styles.recipeCodeWrap}>
            <button
              type="button"
              className={clsx("tactile tactile-btn", styles.copyBtn)}
              onClick={() => void handleCopy()}
              aria-live="polite"
            >
              {copyState === "copied"
                ? "Copied!"
                : copyState === "failed"
                  ? "Copy failed"
                  : "Copy"}
            </button>
            <pre className={styles.recipeCode}>
              <code>{currentRecipe.snippet}</code>
            </pre>
          </div>
          <Link className={styles.textLink} to={currentRecipe.to}>
            Read the full {currentRecipe.label} guide →
          </Link>
        </div>
      </section>

      <section className={styles.section}>
        <div className={clsx("tactile-card", styles.ctaBanner)}>
          <h2>Take Actual Budget everywhere</h2>
          <p>
            Install Tandem on Android, Wear OS, iPhone, iPad, or Apple Watch,
            free forever, or self-host the optional Extension Sync service
            alongside your Actual server.
          </p>
          <div className={styles.ctaActions}>
            <Link
              className="tactile tactile-btn tactile-btn--accent"
              to="/docs/using/install"
            >
              Install Tandem
            </Link>
            <Link className="tactile tactile-btn" to="/docs/deploy/install">
              Deploy Extension Sync
            </Link>
            <Link
              className="tactile tactile-btn"
              href="https://github.com/Nischay-Pro/tandem"
            >
              View on GitHub
            </Link>
          </div>
        </div>
      </section>
    </main>
  );
}

export default function Home(): ReactNode {
  return (
    <Layout
      title="Your Actual Budget, everywhere"
      description="Open-source, local-first mobile app for self-hosted Actual Budget servers across Android, iOS, iPad, foldables, Wear OS, and Apple Watch."
    >
      <HomeContent />
    </Layout>
  );
}
