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
              label: "iPhone & iPad",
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
              label: "Navigation & layouts",
            },
            { type: "doc", id: "using/features/budgeting", label: "Budgeting" },
            { type: "doc", id: "using/features/accounts", label: "Accounts" },
            {
              type: "doc",
              id: "using/features/transactions",
              label: "Transactions",
            },
            {
              type: "doc",
              id: "using/features/schedules-and-rules",
              label: "Schedules & rules",
            },
            {
              type: "doc",
              id: "using/features/reports",
              label: "Reports & dashboards",
            },
            { type: "doc", id: "using/features/planning", label: "Planning" },
            {
              type: "doc",
              id: "using/features/appearance",
              label: "Appearance & alerts",
            },
            { type: "doc", id: "using/features/tags", label: "Tags" },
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
              label: "Gemini & Google Assistant",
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
          label: "Bank sync & backups",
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
              id: "using/bank-sync/receipt-scanning",
              label: "Receipt scanning",
            },
            {
              type: "doc",
              id: "using/bank-sync/backups",
              label: "Backups & export",
            },
          ],
        },
        {
          type: "category",
          label: "Widgets & watches",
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
          label: "Security & connections",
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
          label: "Offline & conflicts",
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
          label: "Back up & restore",
        },
        { type: "doc", id: "deploy/troubleshooting", label: "Troubleshooting" },
        { type: "doc", id: "deploy/trust", label: "Trust & security" },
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
    {
      type: "category",
      label: "Contribute",
      collapsed: true,
      items: [
        {
          type: "doc",
          id: "develop/build-from-source",
          label: "Build from source",
        },
        { type: "doc", id: "develop/testing", label: "Testing" },
        { type: "doc", id: "develop/pull-requests", label: "Pull requests" },
        { type: "doc", id: "develop/feature-docs", label: "Feature docs" },
        { type: "doc", id: "develop/toolchain", label: "Toolchain" },
        { type: "doc", id: "develop/api-reference", label: "API reference" },
        { type: "doc", id: "develop/versioning", label: "Versioning" },
        { type: "doc", id: "develop/sealed-inbox", label: "Sealed inbox" },
        {
          type: "doc",
          id: "develop/actual-compatibility-tests",
          label: "Compatibility tests",
        },
        { type: "doc", id: "develop/ui-writing", label: "UI theme & writing" },
      ],
    },
  ],
};

export default sidebars;
