import Link from "@docusaurus/Link";
import Layout from "@theme/Layout";
import clsx from "clsx";
import type { ReactNode } from "react";
import styles from "./pricing.module.css";

export default function Pricing(): ReactNode {
  return (
    <Layout
      title="Pricing — Free"
      description="Tandem for Actual Budget is 100% free and open source under AGPL-3.0-or-later, with no subscriptions, no paywalls, and no feature gating."
    >
      <main className={styles.page}>
        <section className={styles.hero}>
          <span className={styles.badge}>
            Free &amp; Open Source · AGPL-3.0
          </span>
          <h1 className={styles.title}>$0. Zero. Zilch. Nada.</h1>
          <p className={styles.subtitle}>
            Tandem is 100% free — there is nothing to pay, ever. Zero. Zilch.
            Nada. No subscriptions, no paid tiers, no &ldquo;Pro&rdquo; unlock,
            no ads, and no telemetry. You host your own Actual Budget server and
            own all of your data.
          </p>
        </section>

        <section className={styles.section}>
          <div className={styles.grid}>
            <article className={clsx(styles.card, styles.cardHighlight)}>
              <span className={styles.planLabel}>Mobile &amp; Watch Apps</span>
              <h2 className={styles.planName}>Tandem App</h2>
              <div className={styles.priceRow}>
                <span className={styles.price}>$0</span>
                <span className={styles.priceNote}>Free forever</span>
              </div>
              <p className={styles.planDesc}>
                Everything you need to run your Actual Budget across Android,
                iOS, iPad, foldables, Wear OS, and Apple Watch.
              </p>
              <ul className={styles.list}>
                <li>
                  Direct offline-first sync with your Actual Budget server
                </li>
                <li>
                  Envelope &amp; Tracking budgets, goal templates, splits, and
                  schedules
                </li>
                <li>
                  Bank sync (5 providers), on-device statement import, and local
                  receipt OCR
                </li>
                <li>
                  Apple Shortcuts, Android Tasker plugin, Gemini AppFunctions,
                  and sealed inbox
                </li>
                <li>
                  Android, Samsung Cover, iOS widgets, Wear OS, and Apple Watch
                  apps
                </li>
                <li>
                  End-to-end encrypted budgets, biometric unlock, and privacy
                  mode
                </li>
              </ul>
              <Link className={styles.btnPrimary} to="/docs/using/install-app">
                Install Tandem
              </Link>
            </article>

            <article className={styles.card}>
              <span className={styles.planLabel}>
                Optional Self-Hosted Add-On
              </span>
              <h2 className={styles.planName}>Tandem Extension Sync</h2>
              <div className={styles.priceRow}>
                <span className={styles.price}>$0</span>
                <span className={styles.priceNote}>Self-hosted · Free</span>
              </div>
              <p className={styles.planDesc}>
                Run the lightweight extension service beside your Actual server
                if you want encrypted cross-device sync for Tandem planning
                records.
              </p>
              <ul className={styles.list}>
                <li>
                  Syncs savings goals, timelines, debt payoff, retirement, and
                  shared bills
                </li>
                <li>
                  Zero-knowledge AES-256-GCM encryption before records leave
                  your device
                </li>
                <li>
                  Uses your existing Actual session — no separate accounts or
                  billing
                </li>
                <li>
                  Single Docker Compose stack with PostgreSQL and automated
                  backup scripts
                </li>
                <li>Open-source AGPL-3.0 code and documented OpenAPI spec</li>
              </ul>
              <Link
                className={styles.btnSecondary}
                to="/docs/using/tandem-extension"
              >
                Explore Extension Sync
              </Link>
            </article>
          </div>

          <div className={styles.faqGrid}>
            <div className={styles.faqCard}>
              <h3>Are any features paywalled?</h3>
              <p>
                No. Every feature — including bank sync, receipt OCR, widgets,
                watch apps, automations, custom reports, and financial planning
                — is included at $0.
              </p>
            </div>
            <div className={styles.faqCard}>
              <h3>Do I need a Tandem account?</h3>
              <p>
                No. Tandem connects directly to your own Actual Budget server.
                There is no Tandem cloud service and no third-party account
                required.
              </p>
            </div>
            <div className={styles.faqCard}>
              <h3>How can I help the project?</h3>
              <p>
                Star the repository, report bugs, improve documentation, help
                with translations, or contribute code on{" "}
                <Link href="https://github.com/Nischay-Pro/tandem">GitHub</Link>
                .
              </p>
            </div>
          </div>
        </section>
      </main>
    </Layout>
  );
}
