import type { SidebarsConfig } from "@docusaurus/plugin-content-docs";

const sidebars: SidebarsConfig = {
  docsSidebar: [
    {
      type: "doc",
      id: "README",
      label: "Documentation Index",
    },
    {
      type: "category",
      label: "Using Tandem",
      collapsed: false,
      items: [
        "using/install-app",
        "using/features-overview",
        "using/tandem-extension",
        "using/automations",
        "using/bank-sync-and-imports",
        "using/widgets-and-watches",
        "using/security-and-connectivity",
        "using/offline-sync-and-conflicts",
        "using/sync-status",
        "using/privacy",
      ],
    },
    {
      type: "category",
      label: "Deploy Extension Sync",
      collapsed: false,
      items: [
        "deploy/install",
        "deploy/configuration",
        "deploy/reverse-proxy",
        "deploy/upgrade",
        "deploy/backup-restore",
        "deploy/troubleshooting",
        "deploy/trust",
      ],
    },
    {
      type: "category",
      label: "Concepts & Architecture",
      collapsed: false,
      items: [
        "concepts/architecture-and-trust",
        "concepts/actual-compatibility",
        "concepts/decisions",
        "concepts/glossary",
      ],
    },
    {
      type: "category",
      label: "Build & Contribute",
      collapsed: true,
      items: [
        "develop/build-from-source",
        "develop/testing",
        "develop/pull-requests",
        "develop/toolchain",
        "develop/api-reference",
        "develop/versioning",
        "develop/sealed-inbox",
        "develop/actual-compatibility-tests",
        "develop/ui-writing",
        "develop/store-screenshots",
        "develop/play-internal-testing",
      ],
    },
  ],
};

export default sidebars;
