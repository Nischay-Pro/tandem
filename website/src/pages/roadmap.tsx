import Layout from "@theme/Layout";
import clsx from "clsx";
import type { ReactNode } from "react";
import styles from "./roadmap.module.css";

type MilestoneStatus = "done" | "current" | "upcoming";

interface Milestone {
  id: string;
  date: string;
  title: string;
  status: MilestoneStatus;
  badge: string;
  description: string;
  compact?: boolean;
}

const MILESTONES: Milestone[] = [
  {
    id: "local-mcp",
    date: "Future",
    title: "Local-first MCP server",
    status: "upcoming",
    badge: "Exploring",
    compact: true,
    description:
      "Read-only local MCP access for deterministic queries from Ollama, Claude, or scripts.",
  },
  {
    id: "subscription-defense",
    date: "Future",
    title: "Duplicate subscriptions & trial alerts",
    status: "upcoming",
    badge: "Later",
    compact: true,
    description:
      "Flag duplicate recurring charges and expiring free trials alongside price-rise alerts.",
  },
  {
    id: "paperless-ngx",
    date: "Future",
    title: "Paperless-ngx & PDF attachments",
    status: "upcoming",
    badge: "Later",
    compact: true,
    description:
      "Encrypted PDF attachments linked directly with your Paperless-ngx instance.",
  },
  {
    id: "app-wide-undo",
    date: "Future",
    title: "App-wide undo/redo & snapshot diff",
    status: "upcoming",
    badge: "Later",
    compact: true,
    description:
      "Multi-level undo for transactions, splits, and bulk edits, with backup diffs.",
  },
  {
    id: "retail-matching",
    date: "Future",
    title: "Expanded retail order matching",
    status: "upcoming",
    badge: "Later",
    compact: true,
    description:
      "Match e-receipts to existing transactions, plus Target, Costco, Venmo, and PayPal parsers.",
  },
  {
    id: "webhooks",
    date: "Future",
    title: "Outbound webhooks & homelab bridge",
    status: "upcoming",
    badge: "Later",
    compact: true,
    description: "Signed events for n8n, Node-RED, and Home Assistant.",
  },
  {
    id: "financekit",
    date: "Planned",
    title: "Apple Wallet sync (FinanceKit)",
    status: "upcoming",
    badge: "Next",
    compact: true,
    description:
      "On-device Apple Card, Cash, and Savings import (waiting on Apple's entitlement).",
  },
  {
    id: "auto-post-loans",
    date: "Planned",
    title: "Auto-post loan splits & HYSA interest",
    status: "upcoming",
    badge: "Next",
    compact: true,
    description:
      "Automatically post monthly principal, interest, escrow, and fixed-APY interest.",
  },
  {
    id: "power-search",
    date: "Planned",
    title: "Power search & savings-rate chart",
    status: "upcoming",
    badge: "Next",
    compact: true,
    description:
      "OR/NOT and exclude filters, live result totals, and a savings-rate chart over time.",
  },
  {
    id: "macos-desktop",
    date: "Planned",
    title: "macOS desktop app",
    status: "upcoming",
    badge: "Next",
    compact: true,
    description:
      "Native macOS app with multi-pane layouts, menu bar, and keyboard shortcuts.",
  },
  {
    id: "sync-health",
    date: "Planned",
    title: "Sync gap detection & account merge",
    status: "upcoming",
    badge: "Next",
    compact: true,
    description:
      "Catch missing date ranges, alert on expiring MFA, and merge duplicate accounts.",
  },
  {
    id: "public-release",
    date: "Next",
    title: "Public release",
    status: "upcoming",
    badge: "Soon™",
    description:
      "Stable public release across Android, Wear OS, iPhone, iPad, and Apple Watch.",
  },
  {
    id: "open-testing",
    date: "December 2026",
    title: "Open testing",
    status: "current",
    badge: "Current",
    description:
      "Public beta open across Google Play (tandem-testers), TestFlight, F-Droid, Obtainium, and nightly builds.",
  },
  {
    id: "year-in-review",
    date: "December 2026",
    title: "Year in review",
    status: "done",
    badge: "Shipped",
    compact: true,
    description:
      "A tandem ride through your year: spending peaks, top places, fun facts, and a picture to share.",
  },
  {
    id: "migration-suite",
    date: "December 26, 2026",
    title: "Migration suite & Fresh Start",
    status: "done",
    badge: "Shipped",
    compact: true,
    description:
      "Guided YNAB, YNAB4, Mint, Monarch, Simplifi, and Firefly III imports, plus one-click Fresh Start cloning.",
  },
  {
    id: "safe-rule-apply",
    date: "December 22, 2026",
    title: "Safe rule apply & comparisons",
    status: "done",
    badge: "Shipped",
    compact: true,
    description:
      "Future-only vs. retroactive rule preview and missing rule comparison operators.",
  },
  {
    id: "reports-counting",
    date: "December 16–18, 2026",
    title: "Custom reports & refund netting",
    status: "done",
    badge: "Shipped",
    compact: true,
    description:
      "Refund netting, incomplete-month toggle, and Actual-compatible custom reports.",
  },
  {
    id: "orders-ocr",
    date: "December 11, 2026",
    title: "On-device OCR & retail CSV matching",
    status: "done",
    badge: "Shipped",
    compact: true,
    description:
      "Local receipt scanning with item splits and Amazon 1-to-N / N-to-1 matching.",
  },
  {
    id: "card-readiness",
    date: "December 5–11, 2026",
    title: "Card readiness & guided payments",
    status: "done",
    badge: "Shipped",
    compact: true,
    description:
      "Statement-cycle readiness, carried debt, guided payments, and wrong-sign checks.",
  },
  {
    id: "drilldowns-price-rise",
    date: "December 1–3, 2026",
    title: "Report drill-downs & price-rise alerts",
    status: "done",
    badge: "Shipped",
    compact: true,
    description:
      "Tap charts to filter transactions and get alerted when a subscription rises.",
  },
  {
    id: "closed-testing",
    date: "November 2026",
    title: "Closed testing",
    status: "done",
    badge: "Done",
    description:
      "Private Android and iOS builds tested with early users to harden sync and offline support.",
  },
  {
    id: "payee-cleanup",
    date: "November 28, 2026",
    title: "Smart payee cleanup",
    status: "done",
    badge: "Shipped",
    compact: true,
    description:
      "Duplicate detection, merchant-merge suggestions, and processor text cleanup.",
  },
  {
    id: "templates-watches",
    date: "November 27, 2026",
    title: "Goal templates & Wear OS app",
    status: "done",
    badge: "Shipped",
    compact: true,
    description:
      "Actual-compatible #template goals plus Wear OS and Apple Watch quick add.",
  },
  {
    id: "local-first-sync",
    date: "November 22, 2026",
    title: "Direct Actual sync & E2EE planning",
    status: "done",
    badge: "Shipped",
    compact: true,
    description:
      "Local-first Actual sync, encrypted planning records, and timezone-safe dates.",
  },
  {
    id: "first-commit",
    date: "October 31, 2026",
    title: "First commit",
    status: "done",
    badge: "Done",
    description:
      "Project foundation established (a9133a4da). Core repository, tooling, and local-first architecture kicked off.",
  },
];

export default function Roadmap(): ReactNode {
  return (
    <Layout
      title="Roadmap"
      description="Tandem for Actual Budget milestones and upcoming major features."
    >
      <main className={styles.page}>
        <header className={styles.hero}>
          <h1 className={styles.title}>Roadmap</h1>
          <p className={styles.subtitle}>
            Where Tandem is today, the major features coming after public
            release, and what we are exploring next.
          </p>
        </header>

        <section className={styles.timeline} aria-label="Project milestones">
          <div className={styles.spine} aria-hidden="true" />
          {MILESTONES.map((milestone, index) => (
            <article
              key={milestone.id}
              className={clsx(
                styles.item,
                index % 2 === 0 ? styles.left : styles.right,
                milestone.status === "current" && styles.current,
                milestone.status === "upcoming" && styles.upcoming,
                milestone.compact && styles.compact,
              )}
            >
              <div className={styles.node} aria-hidden="true">
                {milestone.status === "done" ? (
                  <svg
                    className={styles.checkIcon}
                    viewBox="0 0 16 16"
                    fill="none"
                    stroke="currentColor"
                    strokeWidth="2.4"
                    strokeLinecap="round"
                    strokeLinejoin="round"
                  >
                    <path d="M3.5 8.5L6.5 11.5L12.5 4.5" />
                  </svg>
                ) : (
                  <span className={styles.nodeDot} />
                )}
              </div>
              <div className={styles.card}>
                <div className={styles.meta}>
                  <span className={styles.date}>{milestone.date}</span>
                  <span
                    className={clsx(
                      styles.badge,
                      milestone.status === "done" && styles.badgeDone,
                      milestone.status === "current" && styles.badgeCurrent,
                      milestone.status === "upcoming" && styles.badgeUpcoming,
                    )}
                  >
                    {milestone.status === "done" ? "✓ " : ""}
                    {milestone.badge}
                  </span>
                </div>
                <h2 className={styles.cardTitle}>{milestone.title}</h2>
                <p className={styles.cardBody}>{milestone.description}</p>
              </div>
            </article>
          ))}
        </section>

        <p className={styles.footerNote}>
          Have a feature idea or priority? Share it on{" "}
          <a href="https://github.com/Nischay-Pro/tandem/issues">
            GitHub Issues
          </a>
          .
        </p>
      </main>
    </Layout>
  );
}
