import type * as Preset from "@docusaurus/preset-classic";
import type { Config } from "@docusaurus/types";
import { themes as prismThemes } from "prism-react-renderer";

const baseUrl = "/";

const config: Config = {
  title: "Tandem for Actual Budget",
  tagline:
    "Your Actual Budget, everywhere. Local-first, offline-ready, and open source.",
  favicon: "img/tandem-mark.svg",

  url: "https://tandem.nischay.pro",
  baseUrl,

  organizationName: "Nischay-Pro",
  projectName: "tandem",

  onBrokenLinks: "throw",
  staticDirectories: ["static", "../docs/images"],

  scripts: [
    {
      src: "https://static.cloudflareinsights.com/beacon.min.js",
      type: "module",
      "data-cf-beacon": '{"token": "beecdc2cb93f47a082bdc5b268639ef3"}',
    },
  ],

  i18n: {
    defaultLocale: "en",
    locales: ["en"],
  },

  markdown: {
    mermaid: true,
    hooks: {
      onBrokenMarkdownLinks: "throw",
    },
  },

  future: {
    faster: true,
    v4: true,
  },

  plugins: [
    "docusaurus-plugin-image-zoom",
    [
      "@docusaurus/plugin-client-redirects",
      {
        redirects: [
          { from: "/docs/using/install-app", to: "/docs/using/install" },
          { from: "/docs/using/features-overview", to: "/docs/using/features" },
          {
            from: "/docs/using/bank-sync-and-imports",
            to: "/docs/using/bank-sync",
          },
          {
            from: "/docs/using/widgets-and-watches",
            to: "/docs/using/widgets",
          },
          {
            from: "/docs/using/security-and-connectivity",
            to: "/docs/using/security",
          },
        ],
      },
    ],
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
            href: `${baseUrl}img/tandem-mark.svg`,
          },
          {
            tagName: "link",
            rel: "manifest",
            href: `${baseUrl}manifest.json`,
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
          editUrl: ({ docPath }) =>
            `https://github.com/Nischay-Pro/tandem/edit/main/docs/${docPath}`,
          showLastUpdateTime: true,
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
        light: "rgba(250, 249, 254, 0.94)",
        dark: "rgba(17, 13, 32, 0.94)",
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
    tableOfContents: {
      minHeadingLevel: 2,
      maxHeadingLevel: 4,
    },
    navbar: {
      title: "Tandem",
      hideOnScroll: true,
      logo: {
        alt: "Tandem for Actual Budget",
        src: "img/tandem-mark.svg",
      },
      items: [
        {
          to: "/docs/",
          activeBasePath: "docs",
          position: "left",
          label: "Docs",
        },
        {
          to: "/docs/using/features",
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
          href: "https://github.com/Nischay-Pro/tandem",
          label: "GitHub",
          position: "right",
        },
      ],
    },
    footer: {
      style: "light",
      links: [
        {
          title: "Download",
          items: [
            {
              label: "Android",
              to: "/docs/using/install",
            },
            {
              label: "iOS",
              to: "/docs/using/install/iphone-and-ipad",
            },
            {
              label: "Extension Sync",
              to: "/docs/deploy/install",
            },
          ],
        },
        {
          title: "Docs",
          items: [
            {
              label: "Features",
              to: "/docs/using/features",
            },
            {
              label: "Automations",
              to: "/docs/using/automations",
            },
            {
              label: "Architecture",
              to: "/docs/concepts/architecture-and-trust",
            },
            {
              label: "API",
              to: "/docs/develop/api-reference",
            },
          ],
        },
        {
          title: "Project",
          items: [
            {
              label: "GitHub",
              href: "https://github.com/Nischay-Pro/tandem",
            },
            {
              label: "Releases",
              href: "https://github.com/Nischay-Pro/tandem/releases/tag/nightly",
            },
            {
              label: "Build",
              to: "/docs/develop/build-from-source",
            },
          ],
        },
        {
          title: "More",
          items: [
            {
              label: "Privacy",
              to: "/docs/using/privacy",
            },
            {
              label: "Compatibility",
              to: "/docs/concepts/actual-compatibility",
            },
            {
              label: "Glossary",
              to: "/docs/concepts/glossary",
            },
          ],
        },
      ],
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
