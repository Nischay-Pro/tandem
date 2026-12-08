import type { SidebarsConfig } from "@docusaurus/plugin-content-docs";

const sidebars: SidebarsConfig = {
  docsSidebar: [
    {
      type: "category",
      label: "Using Tandem",
      collapsed: false,
      items: [
        { type: "doc", id: "using/install-app", label: "Install the app" },
        { type: "doc", id: "using/features-overview", label: "Features" },
        { type: "doc", id: "using/tandem-extension", label: "Extension Sync" },
        { type: "doc", id: "using/automations", label: "Automations" },
        {
          type: "doc",
          id: "using/bank-sync-and-imports",
          label: "Bank sync & backups",
        },
        {
          type: "doc",
          id: "using/widgets-and-watches",
          label: "Widgets & watches",
        },
        {
          type: "doc",
          id: "using/security-and-connectivity",
          label: "Security & connections",
        },
        {
          type: "doc",
          id: "using/offline-sync-and-conflicts",
          label: "Offline & conflicts",
        },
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
