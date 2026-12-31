import type { SidebarsConfig } from "@docusaurus/plugin-content-docs";

const sidebars: SidebarsConfig = {
  docsSidebar: [
    {
      type: "category",
      label: "Using Tandem",
      collapsed: false,
      items: [
        {
          type: "category",
          label: "Install",
          link: { type: "doc", id: "using/install/index" },
          items: [
            {
              type: "doc",
              id: "using/install/google-play",
              label: "Google Play",
            },
            { type: "doc", id: "using/install/f-droid", label: "F-Droid" },
            { type: "doc", id: "using/install/obtainium", label: "Obtainium" },
            {
              type: "doc",
              id: "using/install/android-nightly",
              label: "Android nightly",
            },
            { type: "doc", id: "using/install/wear-os", label: "Wear OS" },
            {
              type: "doc",
              id: "using/install/iphone-and-ipad",
              label: "iPhone and iPad",
            },
            {
              type: "doc",
              id: "using/install/ios-nightly",
              label: "iOS nightly",
            },
            {
              type: "doc",
              id: "using/install/connect",
              label: "Connect to your budget",
            },
          ],
        },
        {
          type: "category",
          label: "Features",
          link: { type: "doc", id: "using/features/index" },
          items: [
            {
              type: "doc",
              id: "using/features/navigation",
              label: "Navigation and layouts",
            },
            { type: "doc", id: "using/features/home", label: "Home" },
            {
              type: "category",
              label: "Budgeting",
              link: { type: "doc", id: "using/features/budgeting" },
              items: [
                {
                  type: "doc",
                  id: "using/features/categories",
                  label: "Categories",
                },
                {
                  type: "doc",
                  id: "using/features/goal-templates",
                  label: "Goal templates",
                },
              ],
            },
            {
              type: "category",
              label: "Accounts",
              link: { type: "doc", id: "using/features/accounts" },
              items: [
                {
                  type: "doc",
                  id: "using/features/reconcile",
                  label: "Reconcile",
                },
                {
                  type: "doc",
                  id: "using/features/credit-cards",
                  label: "Credit cards",
                },
                {
                  type: "doc",
                  id: "using/features/loans-and-deposits",
                  label: "Loans and deposits",
                },
                {
                  type: "doc",
                  id: "using/features/holdings",
                  label: "Holdings",
                },
                {
                  type: "doc",
                  id: "using/features/currencies",
                  label: "Currencies",
                },
              ],
            },
            {
              type: "category",
              label: "Transactions",
              link: { type: "doc", id: "using/features/transactions" },
              items: [
                {
                  type: "doc",
                  id: "using/features/activity",
                  label: "Activity",
                },
                {
                  type: "doc",
                  id: "using/features/review-queue",
                  label: "Review queue",
                },
                { type: "doc", id: "using/features/tags", label: "Tags" },
              ],
            },
            {
              type: "category",
              label: "Schedules and rules",
              link: { type: "doc", id: "using/features/schedules-and-rules" },
              items: [
                {
                  type: "doc",
                  id: "using/features/schedules",
                  label: "Schedules",
                },
                { type: "doc", id: "using/features/rules", label: "Rules" },
                { type: "doc", id: "using/features/payees", label: "Payees" },
              ],
            },
            {
              type: "category",
              label: "Reports and dashboards",
              link: { type: "doc", id: "using/features/reports" },
              items: [
                {
                  type: "doc",
                  id: "using/features/age-of-money",
                  label: "Age of Money",
                },
                {
                  type: "doc",
                  id: "using/features/insights",
                  label: "Insights",
                },
                {
                  type: "doc",
                  id: "using/features/checkup",
                  label: "Budget checkup",
                },
              ],
            },
            {
              type: "category",
              label: "Planning",
              link: { type: "doc", id: "using/features/planning" },
              items: [
                { type: "doc", id: "using/features/what-if", label: "What if" },
                {
                  type: "doc",
                  id: "using/features/extra-money",
                  label: "Extra money",
                },
                {
                  type: "doc",
                  id: "using/features/paychecks",
                  label: "Paycheck planner",
                },
                {
                  type: "doc",
                  id: "using/features/goal-timeline",
                  label: "Goal timeline",
                },
                {
                  type: "doc",
                  id: "using/features/debt-payoff",
                  label: "Debt payoff",
                },
                {
                  type: "doc",
                  id: "using/features/retirement",
                  label: "Retirement",
                },
                {
                  type: "doc",
                  id: "using/features/residence",
                  label: "Where you've lived",
                },
                {
                  type: "doc",
                  id: "using/features/shared-bills",
                  label: "Shared bills",
                },
                {
                  type: "doc",
                  id: "using/features/reimbursements",
                  label: "Reimbursements",
                },
                {
                  type: "doc",
                  id: "using/features/household",
                  label: "Household",
                },
              ],
            },
            {
              type: "doc",
              id: "using/features/appearance",
              label: "Appearance and alerts",
            },
            {
              type: "doc",
              id: "using/features/change-history",
              label: "Change history",
            },
            {
              type: "doc",
              id: "using/features/settings",
              label: "Settings reference",
            },
          ],
        },
        { type: "doc", id: "using/tandem-extension", label: "Extension Sync" },
        {
          type: "category",
          label: "Automations",
          link: { type: "doc", id: "using/automations/index" },
          items: [
            {
              type: "doc",
              id: "using/automations/apple-shortcuts",
              label: "Apple Shortcuts",
            },
            { type: "doc", id: "using/automations/tasker", label: "Tasker" },
            {
              type: "doc",
              id: "using/automations/gemini",
              label: "Gemini and Google Assistant",
            },
            {
              type: "doc",
              id: "using/automations/payment-messages",
              label: "Payment messages",
            },
            {
              type: "doc",
              id: "using/automations/encrypted-budgets",
              label: "Encrypted budgets",
            },
            {
              type: "doc",
              id: "using/automations/error-codes",
              label: "Error codes",
            },
          ],
        },
        {
          type: "category",
          label: "Bank sync and backups",
          link: { type: "doc", id: "using/bank-sync/index" },
          items: [
            {
              type: "doc",
              id: "using/bank-sync/bank-connections",
              label: "Bank sync",
            },
            {
              type: "doc",
              id: "using/bank-sync/statement-imports",
              label: "Statement imports",
            },
            {
              type: "doc",
              id: "using/bank-sync/migrations",
              label: "Import and Start fresh",
            },
            {
              type: "doc",
              id: "using/bank-sync/receipt-scanning",
              label: "Receipt scanning",
            },
            {
              type: "doc",
              id: "using/bank-sync/order-matching",
              label: "Order matching",
            },
            {
              type: "doc",
              id: "using/bank-sync/backups",
              label: "Backups and export",
            },
          ],
        },
        {
          type: "category",
          label: "Widgets and watches",
          link: { type: "doc", id: "using/widgets/index" },
          items: [
            {
              type: "doc",
              id: "using/widgets/android",
              label: "Android widgets",
            },
            { type: "doc", id: "using/widgets/ios", label: "iOS widgets" },
            { type: "doc", id: "using/widgets/wear-os", label: "Wear OS app" },
            {
              type: "doc",
              id: "using/widgets/apple-watch",
              label: "Apple Watch app",
            },
          ],
        },
        {
          type: "category",
          label: "Security and connections",
          link: { type: "doc", id: "using/security/index" },
          items: [
            {
              type: "doc",
              id: "using/security/privacy-mode",
              label: "Privacy mode",
            },
            { type: "doc", id: "using/security/app-lock", label: "App lock" },
            {
              type: "doc",
              id: "using/security/server-connections",
              label: "Server connections",
            },
            {
              type: "doc",
              id: "using/security/server-and-device",
              label: "Server and device",
            },
          ],
        },
        {
          type: "doc",
          id: "using/offline-sync-and-conflicts",
          label: "Offline and conflicts",
        },
        { type: "doc", id: "using/sync-center", label: "Sync Center" },
        { type: "doc", id: "using/sync-status", label: "Sync status" },
        { type: "doc", id: "using/privacy", label: "Privacy policy" },
      ],
    },
    {
      type: "category",
      label: "Deploy Extension Sync",
      collapsed: false,
      items: [
        { type: "doc", id: "deploy/install", label: "Install" },
        { type: "doc", id: "deploy/configuration", label: "Configuration" },
        { type: "doc", id: "deploy/reverse-proxy", label: "Reverse proxy" },
        { type: "doc", id: "deploy/upgrade", label: "Upgrade" },
        {
          type: "doc",
          id: "deploy/backup-restore",
          label: "Back up and restore",
        },
        { type: "doc", id: "deploy/troubleshooting", label: "Troubleshooting" },
        { type: "doc", id: "deploy/trust", label: "Trust and security" },
      ],
    },
    {
      type: "category",
      label: "Concepts",
      collapsed: false,
      items: [
        {
          type: "doc",
          id: "concepts/architecture-and-trust",
          label: "Architecture",
        },
        {
          type: "doc",
          id: "concepts/actual-compatibility",
          label: "Actual compatibility",
        },
        { type: "doc", id: "concepts/decisions", label: "Design decisions" },
        { type: "doc", id: "concepts/glossary", label: "Glossary" },
      ],
    },
    { type: "doc", id: "faq", label: "FAQ" },
    {
      type: "category",
      label: "Contributing",
      collapsed: true,
      link: { type: "doc", id: "contributing" },
      items: [
        {
          type: "doc",
          id: "develop/ai-contributions",
          label: "AI contribution policy",
        },
        {
          type: "doc",
          id: "develop/build-from-source",
          label: "Build from source",
        },
        { type: "doc", id: "develop/testing", label: "Testing" },
        { type: "doc", id: "develop/pull-requests", label: "Pull requests" },
        { type: "doc", id: "develop/feature-docs", label: "Feature docs" },
        { type: "doc", id: "develop/toolchain", label: "Toolchain" },
        {
          type: "doc",
          id: "develop/dependency-verification",
          label: "Dependency verification",
        },
        { type: "doc", id: "develop/api-reference", label: "API reference" },
        { type: "doc", id: "develop/versioning", label: "Versioning" },
        { type: "doc", id: "develop/sealed-inbox", label: "Sealed inbox" },
        {
          type: "doc",
          id: "develop/actual-compatibility-tests",
          label: "Compatibility tests",
        },
        { type: "doc", id: "develop/ui-components", label: "UI parts" },
        {
          type: "doc",
          id: "develop/ui-writing",
          label: "UI theme and writing",
        },
      ],
    },
  ],
};

export default sidebars;
