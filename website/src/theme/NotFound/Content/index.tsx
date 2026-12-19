import Link from "@docusaurus/Link";
import type { ReactNode } from "react";
import styles from "./styles.module.css";

const KEY_TIMES = "0;0.18;0.36;0.68;0.86;1";
const KEY_SPLINES = "0 0 1 1;0.65 0 0.35 1;0 0 1 1;0.65 0 0.35 1;0 0 1 1";
const DUR = "5s";

export default function NotFoundContent(): ReactNode {
  return (
    <main className={styles.page}>
      <div className={styles.card}>
        <div className={styles.codeRow} aria-label="404">
          <svg
            className={styles.tandemFour}
            viewBox="0 0 120 120"
            fill="none"
            aria-hidden="true"
          >
            <g
              stroke="var(--accent-face)"
              strokeWidth="11"
              strokeLinecap="butt"
            >
              {/* Rigid stem bar: Tandem T <-> collapsed 4 */}
              <line x1="56" y1="18" x2="82" y2="98">
                <animate
                  attributeName="x1"
                  values="60;60;56;56;60;60"
                  keyTimes={KEY_TIMES}
                  keySplines={KEY_SPLINES}
                  calcMode="spline"
                  dur={DUR}
                  repeatCount="indefinite"
                />
                <animate
                  attributeName="y1"
                  values="22;22;18;18;22;22"
                  keyTimes={KEY_TIMES}
                  keySplines={KEY_SPLINES}
                  calcMode="spline"
                  dur={DUR}
                  repeatCount="indefinite"
                />
                <animate
                  attributeName="x2"
                  values="60;60;82;82;60;60"
                  keyTimes={KEY_TIMES}
                  keySplines={KEY_SPLINES}
                  calcMode="spline"
                  dur={DUR}
                  repeatCount="indefinite"
                />
                <animate
                  attributeName="y2"
                  values="106;106;98;98;106;106"
                  keyTimes={KEY_TIMES}
                  keySplines={KEY_SPLINES}
                  calcMode="spline"
                  dur={DUR}
                  repeatCount="indefinite"
                />
              </line>

              {/* Rigid upper parallel bar: Tandem T <-> left arm of 4 */}
              <line x1="25" y1="76" x2="56" y2="17">
                <animate
                  attributeName="x1"
                  values="20;20;25;25;20;20"
                  keyTimes={KEY_TIMES}
                  keySplines={KEY_SPLINES}
                  calcMode="spline"
                  dur={DUR}
                  repeatCount="indefinite"
                />
                <animate
                  attributeName="y1"
                  values="34;34;76;76;34;34"
                  keyTimes={KEY_TIMES}
                  keySplines={KEY_SPLINES}
                  calcMode="spline"
                  dur={DUR}
                  repeatCount="indefinite"
                />
                <animate
                  attributeName="x2"
                  values="84;84;56;56;84;84"
                  keyTimes={KEY_TIMES}
                  keySplines={KEY_SPLINES}
                  calcMode="spline"
                  dur={DUR}
                  repeatCount="indefinite"
                />
                <animate
                  attributeName="y2"
                  values="15;15;17;17;15;15"
                  keyTimes={KEY_TIMES}
                  keySplines={KEY_SPLINES}
                  calcMode="spline"
                  dur={DUR}
                  repeatCount="indefinite"
                />
              </line>

              {/* Rigid lower parallel bar: Tandem T <-> crossbar of 4 */}
              <line x1="26" y1="86" x2="83" y2="51">
                <animate
                  attributeName="x1"
                  values="36;36;26;26;36;36"
                  keyTimes={KEY_TIMES}
                  keySplines={KEY_SPLINES}
                  calcMode="spline"
                  dur={DUR}
                  repeatCount="indefinite"
                />
                <animate
                  attributeName="y1"
                  values="46;46;86;86;46;46"
                  keyTimes={KEY_TIMES}
                  keySplines={KEY_SPLINES}
                  calcMode="spline"
                  dur={DUR}
                  repeatCount="indefinite"
                />
                <animate
                  attributeName="x2"
                  values="100;100;83;83;100;100"
                  keyTimes={KEY_TIMES}
                  keySplines={KEY_SPLINES}
                  calcMode="spline"
                  dur={DUR}
                  repeatCount="indefinite"
                />
                <animate
                  attributeName="y2"
                  values="27;27;51;51;27;27"
                  keyTimes={KEY_TIMES}
                  keySplines={KEY_SPLINES}
                  calcMode="spline"
                  dur={DUR}
                  repeatCount="indefinite"
                />
              </line>
            </g>
          </svg>
          <span className={styles.digits}>04</span>
        </div>

        <h1 className={styles.title}>This page isn&apos;t in your budget</h1>
        <p className={styles.body}>
          We checked every envelope, searched your pending outbox, and even
          checked the couch cushions. Nothing came back.
        </p>
        <div className={styles.actions}>
          <Link className={styles.primary} to="/">
            Home
          </Link>
          <Link className={styles.secondary} to="/docs/">
            Docs
          </Link>
          <Link className={styles.secondary} to="/docs/FAQ">
            FAQ
          </Link>
          <Link className={styles.secondary} to="/roadmap">
            Roadmap
          </Link>
        </div>
      </div>
    </main>
  );
}
