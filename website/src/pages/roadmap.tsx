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
}

const MILESTONES: Milestone[] = [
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
      "Public beta open across Google Play (tandem-testers), TestFlight, F-Droid, Obtainium, and GitHub nightly builds.",
  },
  {
    id: "closed-testing",
    date: "November 2026",
    title: "Closed testing",
    status: "done",
    badge: "Done",
    description:
      "Initial Android and iOS builds tested privately with early users to shake out sync, offline, and platform bugs.",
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
      description="Tandem for Actual Budget milestones from first commit to public release."
    >
      <main className={styles.page}>
        <header className={styles.hero}>
          <h1 className={styles.title}>Roadmap</h1>
          <p className={styles.subtitle}>
            A simple timeline of where Tandem is today and what comes next.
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
      </main>
    </Layout>
  );
}
