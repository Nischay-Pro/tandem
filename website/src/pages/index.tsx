import Link from "@docusaurus/Link";
import { useColorMode } from "@docusaurus/theme-common";
import useBaseUrl from "@docusaurus/useBaseUrl";
import Layout from "@theme/Layout";
import clsx from "clsx";
import type { ReactNode } from "react";
import styles from "./index.module.css";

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
    title: "Shortcuts, Tasker & Gemini",
    description:
      "Log purchases automatically with iOS App Intents, the native Android Tasker plugin, Android 16+ AppFunctions for Gemini, Google Assistant, and custom bank alert regexes.",
    to: "/docs/using/automations",
    linkLabel: "Build automations →",
  },
  {
    badge: "Banking & OCR",
    title: "Bank Sync & On-Device Receipts",
    description:
      "Connect SimpleFIN, GoCardless, Enable Banking, Pluggy.ai, or Akahu. Import CSV, TSV, OFX, QFX, and QIF statements on-device and scan receipts with bundled local OCR.",
    to: "/docs/using/bank-sync-and-imports",
    linkLabel: "Imports & bank sync →",
  },
  {
    badge: "Every Screen",
    title: "Widgets, Wear OS & Apple Watch",
    description:
      "Check left-to-spend, upcoming bills, net worth, and account balances from Android, Samsung Cover, iOS Home & Lock Screen widgets, Wear OS tiles, and Apple Watch complications.",
    to: "/docs/using/widgets-and-watches",
    linkLabel: "Widgets & watch apps →",
  },
  {
    badge: "Zero-Knowledge",
    title: "Encrypted Budgets & Privacy Mode",
    description:
      "Biometric unlock on Android and iOS, two-finger double tap to hide amounts, optional name masking, custom proxy headers, LAN fallback, and self-signed certificate trust.",
    to: "/docs/using/security-and-connectivity",
    linkLabel: "Security & connectivity →",
  },
];

const AUTOMATION_ITEMS: FeatureItem[] = [
  {
    badge: "iOS & iPadOS",
    title: "Apple Shortcuts, Siri & Spotlight",
    description:
      "Seven native App Intents for logging expenses, transferring money, marking cleared, checking left-to-spend, and querying balances — plus iOS 18 Control Center controls and Apple Pay tap automations.",
    to: "/docs/using/automations#2-apple-shortcuts--siri-ios--ipados",
    linkLabel: "iOS Shortcuts recipes →",
  },
  {
    badge: "Android",
    title: "Native Tasker Plugin",
    description:
      "Built-in Tasker actions (Add transaction, Read budget), events (Category overspent, Schedule due today, Sync failed), and states (Category over budget) with rich %tandem_* output variables.",
    to: "/docs/using/automations#3-android-tasker-plugin-native-integration",
    linkLabel: "Tasker variables & recipes →",
  },
  {
    badge: "Android 16+ & Voice",
    title: "Gemini AppFunctions & Google Assistant",
    description:
      "Expose logTransaction, transferMoney, leftToSpend, and accountBalance to Gemini via Android 16 AppFunctions, alongside Google Assistant App Actions and app.tandemforactual:// deep links.",
    to: "/docs/using/automations#4-gemini--google-assistant-android",
    linkLabel: "Gemini & Assistant setup →",
  },
  {
    badge: "Encrypted Budgets",
    title: "Sealed Automation Inbox",
    description:
      "Automations can still log transactions while an encrypted budget is locked. Entries are sealed locally with P-256 ECDH + AES-256-GCM and decrypted automatically the next time you unlock Tandem.",
    to: "/docs/using/automations#6-encrypted-budgets--the-sealed-automation-inbox",
    linkLabel: "How the sealed inbox works →",
  },
];

interface CapabilityGroup {
  title: string;
  description: string;
  items: string[];
}

const CAPABILITY_GROUPS: CapabilityGroup[] = [
  {
    title: "Budgeting, Rules & Daily Control",
    description:
      "Everything you need to run your day-to-day budget with precision and zero friction.",
    items: [
      "Envelope & Tracking Budgets",
      "Goal Templates & Auto-Assign",
      "Budget Rules & Diagnostics",
      "Schedules & Bill Discovery",
      "Payee Management & Cleanup",
      "Budget Checkup & Cleanup",
      "One-Tap Transaction Templates",
      "Splits, Transfers & Reconcile Guard",
      "Change History (Undo Any Edit)",
      "Home Personalization & Pinned Menu",
      "Multi-Currency & Exchange Rates",
      "On-Device Receipt OCR",
    ],
  },
  {
    title: "Reports, Forecasts & Insights",
    description:
      "Understand where your money goes and where it is headed — computed locally on your device.",
    items: [
      "Custom Reports Builder",
      "Custom Dashboards",
      "Monthly Review",
      "Spending Trends",
      "Spending Forecast",
      "Cash Flow",
      "Subscriptions Tracker",
      "Bill Calendar",
      "Category Pacing & Comparisons",
      "Saved Activity Searches",
      "Transaction Review Queue",
    ],
  },
  {
    title: "Financial Planning & Life Events",
    description:
      "Model long-term decisions alongside your real budget, with optional encrypted sync via Tandem Extension.",
    items: [
      "What If Scenarios",
      "Extra Money Allocator",
      "Goal Timeline",
      "Debt Payoff (Snowball & Avalanche)",
      "Loan & Term Deposit Tracking",
      "Retirement & Savings (401k, IRA, HSA, RRSP)",
      "Employer Match, Plan Limits & Pensions",
      "Where You’ve Lived & Relocation",
      "Reimbursements Tracker",
      "Shared Bills & Split Payments",
      "Household Management",
    ],
  },
  {
    title: "Connectivity, Privacy & Platforms",
    description:
      "Built for self-hosters with zero-knowledge security across every device you own.",
    items: [
      "SimpleFIN, GoCardless & Enable Banking",
      "Pluggy.ai & Akahu Bank Sync",
      "CSV, TSV, OFX, QFX & QIF Imports",
      "Encrypted & WebDAV Automatic Backups",
      "OpenID & Password Sign-In",
      "Custom Proxy Headers & LAN Fallback",
      "Self-Signed Certificate Trust",
      "Biometric App Lock & Encrypted Vaults",
      "Two-Finger Double Tap Privacy Mode",
      "Hide Names Mode for Screen Sharing",
      "Android, iOS, iPad, Foldables & Tablets",
      "Wear OS, Apple Watch & Widgets",
    ],
  },
];

function ThemedScreenshot({
  lightSrc,
  darkSrc,
  alt,
  className,
}: {
  lightSrc: string;
  darkSrc: string;
  alt: string;
  className?: string;
}): ReactNode {
  const { colorMode } = useColorMode();
  const src = useBaseUrl(colorMode === "dark" ? darkSrc : lightSrc);
  return <img src={src} alt={alt} className={className} loading="lazy" />;
}

function HomeContent(): ReactNode {
  const markUrl = useBaseUrl("img/tandem-mark.svg");

  return (
    <main className={styles.page}>
      <section className={styles.hero}>
        <div className={styles.heroInner}>
          <img
            src={markUrl}
            alt="Tandem mark"
            className={styles.heroMark}
            width={72}
            height={72}
          />
          <div>
            <span className={styles.heroBadge}>
              100% Free (Zero. Zilch. Nada.) · Local-first · AGPL-3.0
            </span>
          </div>
          <h1 className={styles.heroTitle}>
            Your Actual Budget,{" "}
            <span className={styles.heroAccent}>everywhere.</span>
          </h1>
          <p className={styles.heroSubtitle}>
            Tandem is an open-source mobile app for your self-hosted Actual
            Budget server across Android, iOS, iPad, foldables, Wear OS, and
            Apple Watch. Work offline, automate expenses, and optionally add
            encrypted planning sync across your devices.
          </p>
          <div className={styles.heroActions}>
            <Link className={styles.btnPrimary} to="/docs/using/install-app">
              Get Started
            </Link>
            <Link
              className={styles.btnSecondary}
              to="/docs/using/features-overview"
            >
              Explore Features
            </Link>
            <Link
              className={styles.btnSecondary}
              to="/docs/using/tandem-extension"
            >
              Extension Sync
            </Link>
          </div>
          <div className={styles.heroScreenshotWrap}>
            <ThemedScreenshot
              lightSrc="screenshots/hero-light.webp"
              darkSrc="screenshots/hero-dark.webp"
              alt="Tandem on iPhone and Android showing a budget, recent activity, spending reports, and category insights"
              className={styles.heroScreenshot}
            />
          </div>
        </div>
      </section>

      <section className={styles.section}>
        <div className={styles.sectionHeader}>
          <span className={styles.sectionEyebrow}>What Tandem Supports</span>
          <h2 className={styles.sectionTitle}>
            Built for daily budgeting, engineered for self-hosters
          </h2>
          <p className={styles.sectionSubtitle}>
            Actual remains your source of truth. Tandem brings native speed,
            offline resilience, deep platform integrations, and financial
            planning to every device you carry.
          </p>
        </div>
        <div className={styles.cardGrid}>
          {FEATURES.map((item) => (
            <article key={item.title} className={styles.card}>
              <span className={styles.cardBadge}>{item.badge}</span>
              <h3 className={styles.cardTitle}>{item.title}</h3>
              <p className={styles.cardText}>{item.description}</p>
              <Link className={styles.cardLink} to={item.to}>
                {item.linkLabel}
              </Link>
            </article>
          ))}
        </div>
      </section>

      <section className={styles.section}>
        <div className={styles.sectionHeader}>
          <span className={styles.sectionEyebrow}>Full Feature Suite</span>
          <h2 className={styles.sectionTitle}>
            Everything built into Tandem — all $0
          </h2>
          <p className={styles.sectionSubtitle}>
            From rules, schedules, and payee cleanup to spending forecasts,
            what-if modeling, retirement planning, shared bills, and home
            personalization — every tool is included out of the box.
          </p>
        </div>
        <div className={styles.capabilityGrid}>
          {CAPABILITY_GROUPS.map((group) => (
            <article key={group.title} className={styles.capabilityCard}>
              <h3>{group.title}</h3>
              <p className={styles.capabilityDesc}>{group.description}</p>
              <ul className={styles.pillList}>
                {group.items.map((item) => (
                  <li key={item} className={styles.pill}>
                    {item}
                  </li>
                ))}
              </ul>
            </article>
          ))}
        </div>
        <div
          className={styles.heroActions}
          style={{ marginTop: "2rem", marginBottom: 0 }}
        >
          <Link
            className={styles.btnSecondary}
            to="/docs/using/features-overview"
          >
            Read the complete feature guide →
          </Link>
        </div>
      </section>

      <section className={styles.section}>
        <div className={styles.sectionHeader}>
          <span className={styles.sectionEyebrow}>Adaptive Design</span>
          <h2 className={styles.sectionTitle}>
            Tailored for phones, foldables, tablets, and iPad
          </h2>
          <p className={styles.sectionSubtitle}>
            One codebase with native layouts that expand gracefully to two-pane
            views, hardware keyboard shortcuts, and glanceable insights.
          </p>
        </div>
        <div className={styles.showcaseList}>
          <div className={styles.showcaseRow}>
            <div className={styles.showcaseCopy}>
              <h3>Two-pane editing on foldables and tablets</h3>
              <p>
                Unfold your device or open Tandem on a tablet to inspect
                activity and edit transactions side by side without losing your
                place in the register.
              </p>
              <ul className={styles.showcaseBullets}>
                <li>Hinge-aware and tabletop layouts on foldables</li>
                <li>Full splits, transfers, and one-tap templates</li>
                <li>Reconciled transaction edit protection</li>
              </ul>
            </div>
            <div className={styles.showcaseMedia}>
              <ThemedScreenshot
                lightSrc="screenshots/foldable-two-pane-light.webp"
                darkSrc="screenshots/foldable-two-pane-dark.webp"
                alt="Activity list and transaction detail side by side on an unfolded foldable"
                className={styles.showcaseImg}
              />
            </div>
          </div>

          <div className={clsx(styles.showcaseRow, styles.showcaseRowReverse)}>
            <div className={styles.showcaseMedia}>
              <ThemedScreenshot
                lightSrc="screenshots/ipad-accounts-light.webp"
                darkSrc="screenshots/ipad-accounts-dark.webp"
                alt="Accounts on iPad showing balances, quick actions, and recent activity beside the account list"
                className={styles.showcaseImg}
              />
            </div>
            <div className={styles.showcaseCopy}>
              <h3>Desktop-class account registers on iPad</h3>
              <p>
                Review on-budget, off-budget, loan, and term-deposit accounts
                with running balances, custom account symbols, and hardware
                keyboard shortcuts.
              </p>
              <ul className={styles.showcaseBullets}>
                <li>On-device CSV, TSV, OFX, QFX, and QIF statement import</li>
                <li>Direct bank sync via 5 supported providers</li>
                <li>Multi-currency accounts with exchange rate lookups</li>
              </ul>
            </div>
          </div>

          <div className={styles.showcaseRow}>
            <div className={styles.showcaseCopy}>
              <h3>Pacing, goal templates, and category insights</h3>
              <p>
                See immediately when a category is pacing over budget, compare
                against last month, move money to cover overspending, or run
                goal templates and auto-assign.
              </p>
              <ul className={styles.showcaseBullets}>
                <li>Envelope and Tracking budget modes</li>
                <li>Custom reports, dashboards, and bill calendar</li>
                <li>Monthly review, spending forecast, and Budget Checkup</li>
              </ul>
            </div>
            <div className={styles.showcaseMedia}>
              <ThemedScreenshot
                lightSrc="screenshots/category-insights-light.webp"
                darkSrc="screenshots/category-insights-dark.webp"
                alt="Category insights showing over-budget pacing and comparison with last month"
                className={styles.showcaseImg}
              />
            </div>
          </div>

          <div className={clsx(styles.showcaseRow, styles.showcaseRowReverse)}>
            <div className={styles.showcaseMedia}>
              <ThemedScreenshot
                lightSrc="screenshots/tablet-budget-light.webp"
                darkSrc="screenshots/tablet-budget-dark.webp"
                alt="Android tablet showing the two-pane monthly budget grid and category details"
                className={styles.showcaseImg}
              />
            </div>
            <div className={styles.showcaseCopy}>
              <h3>Full-width budget grids on Android tablets</h3>
              <p>
                Plan the month across a spacious landscape layout with quick
                access to Assigned, Activity, and Available balances alongside
                category details.
              </p>
              <ul className={styles.showcaseBullets}>
                <li>
                  Bulk grid actions, Copy Last Month, and Hold for Next Month
                </li>
                <li>One-tap Move Money to cover overspending</li>
                <li>Seamless light, dark, and pure black themes</li>
              </ul>
            </div>
          </div>

          <div className={styles.showcaseRow}>
            <div className={styles.showcaseCopy}>
              <h3>Reports, cash flow, and dashboards on iPad and phones</h3>
              <p>
                Track net worth, spending trends, cash flow, and custom reports
                across every screen size — all calculated locally on your
                device.
              </p>
              <ul className={styles.showcaseBullets}>
                <li>Built-in and custom saved reports with flexible filters</li>
                <li>Monthly review, spending forecast, and bill calendar</li>
                <li>
                  Budget Checkup to catch uncategorized or mismatched items
                </li>
              </ul>
            </div>
            <div className={styles.showcaseMedia}>
              <ThemedScreenshot
                lightSrc="screenshots/ipad-reports-light.webp"
                darkSrc="screenshots/ipad-reports-dark.webp"
                alt="iPad showing Tandem spending and cash flow reports"
                className={styles.showcaseImg}
              />
            </div>
          </div>

          <div className={clsx(styles.showcaseRow, styles.showcaseRowReverse)}>
            <div className={styles.showcaseMedia}>
              <img
                src={useBaseUrl("screenshots/apple-watch-showcase.webp")}
                alt="Apple Watch showing Tandem glance, upcoming bills, and quick add screens"
                className={styles.showcaseImg}
                loading="lazy"
              />
            </div>
            <div className={styles.showcaseCopy}>
              <h3>Apple Watch on your wrist</h3>
              <p>
                Check your left-to-spend balance, see upcoming bills, and log
                quick purchases right from Apple Watch — plus complications and
                Smart Stack relevance on bill due days.
              </p>
              <ul className={styles.showcaseBullets}>
                <li>
                  Glance view with per-day allowance and pinned categories
                </li>
                <li>Upcoming bills screen and due-day Smart Stack widgets</li>
                <li>Fast keypad Quick Add synced back to your iPhone</li>
              </ul>
            </div>
          </div>

          <div className={styles.showcaseRow}>
            <div className={styles.showcaseCopy}>
              <h3>Wear OS app, Tiles, and Complications</h3>
              <p>
                Glance at your budget tile, check upcoming bills, or log an
                expense by keypad or voice on Wear OS watches — with watch-face
                complications for Left to Spend, To Budget, and Next Bill.
              </p>
              <ul className={styles.showcaseBullets}>
                <li>Native Wear OS Tiles for Left to Spend and Next Bill</li>
                <li>
                  Configurable watch-face complications with category picker
                </li>
                <li>Keypad and voice Quick Add straight from your wrist</li>
              </ul>
            </div>
            <div className={styles.showcaseMedia}>
              <img
                src={useBaseUrl("screenshots/wear-os-showcase.webp")}
                alt="Wear OS showing Tandem glance, tile, upcoming bills, and quick add screens"
                className={styles.showcaseImg}
                loading="lazy"
              />
            </div>
          </div>
        </div>
      </section>

      <section className={styles.section}>
        <div className={styles.sectionHeader}>
          <span className={styles.sectionEyebrow}>
            Two Ways to Run Tandem with Actual
          </span>
          <h2 className={styles.sectionTitle}>
            Start directly with Actual — add Extension Sync when you want more
          </h2>
          <p className={styles.sectionSubtitle}>
            You do not need an extra server to use Tandem. Add the optional
            Tandem Extension Sync service alongside Actual only if you want
            end-to-end encrypted cross-device sync for Tandem planning records.
          </p>
        </div>
        <div className={styles.splitCompare}>
          <div className={styles.compareCard}>
            <span className={styles.compareTag}>Zero Extra Server</span>
            <h3>Direct to Actual Budget</h3>
            <p>
              Point Tandem at your existing Actual Budget HTTPS address (with
              password, OpenID, custom headers, or self-signed cert trust).
            </p>
            <ul className={styles.compareList}>
              <li>All budgets, accounts, transactions, splits, and payees</li>
              <li>Envelope &amp; Tracking budgets, schedules, and rules</li>
              <li>Encrypted Actual budgets with biometric unlock</li>
              <li>
                Bank sync, statement imports, widgets, watches &amp; automations
              </li>
            </ul>
            <Link className={styles.cardLink} to="/docs/using/install-app">
              Install &amp; connect to Actual →
            </Link>
          </div>
          <div className={clsx(styles.compareCard, styles.compareCardAccent)}>
            <span className={styles.compareTag}>Optional Add-On</span>
            <h3>+ Tandem Extension Sync Service</h3>
            <p>
              Run a tiny Node.js + PostgreSQL service behind your reverse proxy
              at <code>/extension/v1/*</code> to sync Tandem-only planning data
              as ciphertext.
            </p>
            <ul className={styles.compareList}>
              <li>Savings goals, timelines, and What-if scenarios</li>
              <li>Debt payoff plans and retirement / contribution tracking</li>
              <li>
                Shared bills, reimbursements, residence, and household data
              </li>
              <li>Zero-knowledge encrypted: server never sees plaintext</li>
            </ul>
            <Link className={styles.cardLink} to="/docs/using/tandem-extension">
              Learn about Extension Sync →
            </Link>
          </div>
        </div>
      </section>

      <section className={styles.section}>
        <div className={styles.sectionHeader}>
          <span className={styles.sectionEyebrow}>Automations</span>
          <h2 className={styles.sectionTitle}>
            Log transactions without even opening the app
          </h2>
          <p className={styles.sectionSubtitle}>
            Opt-in, privacy-gated automations with 30-day duplicate protection,
            one-tap Undo notifications, and sealed inbox support for locked
            encrypted budgets.
          </p>
        </div>
        <div className={styles.automationGrid}>
          {AUTOMATION_ITEMS.map((item) => (
            <article key={item.title} className={styles.card}>
              <span className={styles.cardBadge}>{item.badge}</span>
              <h3 className={styles.cardTitle}>{item.title}</h3>
              <p className={styles.cardText}>{item.description}</p>
              <Link className={styles.cardLink} to={item.to}>
                {item.linkLabel}
              </Link>
            </article>
          ))}
        </div>
      </section>

      <section className={styles.section}>
        <div className={styles.ctaBanner}>
          <h2>Ready to take Actual Budget everywhere?</h2>
          <p>
            Install the latest nightly build on Android, Wear OS, iPhone, iPad,
            or Apple Watch, or self-host the optional Extension Sync service
            alongside your Actual server.
          </p>
          <div className={styles.heroActions} style={{ marginBottom: 0 }}>
            <Link className={styles.btnPrimary} to="/docs/using/install-app">
              Install Tandem
            </Link>
            <Link className={styles.btnSecondary} to="/docs/deploy/install">
              Deploy Extension Sync
            </Link>
            <Link
              className={styles.btnSecondary}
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
