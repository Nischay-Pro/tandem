import type * as Preset from "@docusaurus/preset-classic";
import type { Config } from "@docusaurus/types";
import { themes as prismThemes } from "prism-react-renderer";

const config: Config = {
  title: "Tandem for Actual Budget",
  tagline:
    "Your Actual Budget, everywhere. Local-first, offline-ready, and open source.",
  favicon: "img/tandem-mark.svg",

  url: "https://nischay-pro.github.io",
  baseUrl: "/tandem/",

  organizationName: "Nischay-Pro",
  projectName: "tandem",

  onBrokenLinks: "warn",
  staticDirectories: ["static", "../docs/images"],

  i18n: {
    defaultLocale: "en",
    locales: ["en"],
  },

  markdown: {
    mermaid: true,
    hooks: {
      onBrokenMarkdownLinks: "warn",
    },
  },

  future: {
    faster: true,
    v4: true,
  },

  plugins: [
    "docusaurus-plugin-image-zoom",
    [
      "@docusaurus/plugin-pwa",
      {
        debug: false,
        offlineModeActivationStrategies: [
          "appInstalled",
          "standalone",
          "queryString",
        ],
        pwaHead: [
          {
            tagName: "link",
            rel: "icon",
            href: "/tandem/img/tandem-mark.svg",
          },
          {
            tagName: "link",
            rel: "manifest",
            href: "/tandem/manifest.json",
          },
          {
            tagName: "meta",
            name: "theme-color",
            content: "#7047e8",
          },
        ],
      },
    ],
  ],

  themes: [
    "@docusaurus/theme-mermaid",
    [
      "@easyops-cn/docusaurus-search-local",
      {
        hashed: true,
        indexBlog: false,
        docsDir: "../docs",
        docsRouteBasePath: "/docs",
        highlightSearchTermsOnTargetPage: true,
      },
    ],
  ],

  presets: [
    [
      "classic",
      {
        docs: {
          path: "../docs",
          routeBasePath: "docs",
          sidebarPath: "./sidebars.ts",
          editUrl: "https://github.com/Nischay-Pro/tandem/tree/main/",
          exclude: ["api/**"],
        },
        blog: false,
        theme: {
          customCss: "./src/css/custom.css",
        },
      } satisfies Preset.Options,
    ],
  ],

  themeConfig: {
    image: "screenshots/hero-dark.webp",
    zoom: {
      selector: ".markdown img, main img:not([width='72'])",
      background: {
        light: "rgba(246, 244, 252, 0.92)",
        dark: "rgba(16, 15, 25, 0.92)",
      },
      config: {
        margin: 24,
      },
    },
    colorMode: {
      defaultMode: "dark",
      disableSwitch: false,
      respectPrefersColorScheme: true,
    },
    navbar: {
      title: "Tandem",
      logo: {
        alt: "Tandem for Actual Budget",
        src: "img/tandem-mark.svg",
      },
      items: [
        {
          type: "docSidebar",
          sidebarId: "docsSidebar",
          position: "left",
          label: "Docs",
        },
        {
          to: "/docs/using/features-overview",
          label: "Features",
          position: "left",
        },
        {
          to: "/docs/using/automations",
          label: "Automations",
          position: "left",
        },
        {
          to: "/docs/using/tandem-extension",
          label: "Extension Sync",
          position: "left",
        },
        {
          to: "/docs/deploy/install",
          label: "Deploy",
          position: "left",
        },
        {
          to: "/pricing",
          label: "Pricing",
          position: "left",
        },
        {
          href: "https://github.com/Nischay-Pro/tandem",
          label: "GitHub",
          position: "right",
        },
      ],
    },
    footer: {
      style: "dark",
      links: [
        {
          title: "Get Started",
          items: [
            {
              label: "Install the App",
              to: "/docs/using/install-app",
            },
            {
              label: "Features Overview",
              to: "/docs/using/features-overview",
            },
            {
              label: "Tandem Extension Sync",
              to: "/docs/using/tandem-extension",
            },
            {
              label: "Offline Sync & Conflicts",
              to: "/docs/using/offline-sync-and-conflicts",
            },
          ],
        },
        {
          title: "Power Features",
          items: [
            {
              label: "Shortcuts, Tasker & Gemini",
              to: "/docs/using/automations",
            },
            {
              label: "Bank Sync & Statement Imports",
              to: "/docs/using/bank-sync-and-imports",
            },
            {
              label: "Widgets, Wear OS & Apple Watch",
              to: "/docs/using/widgets-and-watches",
            },
            {
              label: "Privacy, Security & Proxies",
              to: "/docs/using/security-and-connectivity",
            },
          ],
        },
        {
          title: "Self-Host & Architecture",
          items: [
            {
              label: "Install Extension Sync",
              to: "/docs/deploy/install",
            },
            {
              label: "Configuration Reference",
              to: "/docs/deploy/configuration",
            },
            {
              label: "Architecture & Trust",
              to: "/docs/concepts/architecture-and-trust",
            },
            {
              label: "Actual Compatibility",
              to: "/docs/concepts/actual-compatibility",
            },
          ],
        },
        {
          title: "Project",
          items: [
            {
              label: "GitHub Repository",
              href: "https://github.com/Nischay-Pro/tandem",
            },
            {
              label: "Nightly Releases",
              href: "https://github.com/Nischay-Pro/tandem/releases/tag/nightly",
            },
            {
              label: "Build from Source",
              to: "/docs/develop/build-from-source",
            },
            {
              label: "Extension Sync API",
              to: "/docs/develop/api-reference",
            },
          ],
        },
      ],
      copyright: `Copyright © ${new Date().getFullYear()} Tandem for Actual Budget. Licensed under AGPL-3.0-or-later.`,
    },
    mermaid: {
      theme: {
        light: "neutral",
        dark: "dark",
      },
      options: {
        themeVariables: {
          primaryColor: "#7047e8",
          primaryTextColor: "#ffffff",
          primaryBorderColor: "#5b35cc",
          lineColor: "#8d899d",
          secondaryColor: "#faf9ff",
          tertiaryColor: "#f6f4fc",
        },
      },
    },
    prism: {
      theme: prismThemes.github,
      darkTheme: prismThemes.dracula,
      additionalLanguages: [
        "bash",
        "docker",
        "json",
        "kotlin",
        "nginx",
        "swift",
        "yaml",
      ],
    },
  } satisfies Preset.ThemeConfig,
};

export default config;
