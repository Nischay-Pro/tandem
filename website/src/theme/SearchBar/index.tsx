import ExecutionEnvironment from "@docusaurus/ExecutionEnvironment";
import OriginalSearchBar from "@theme-original/SearchBar";
import { type ReactNode, useEffect, useRef, useState } from "react";
import { createPortal } from "react-dom";
import styles from "./styles.module.css";

export default function SearchBar(): ReactNode {
  const [open, setOpen] = useState(false);
  const modalRef = useRef<HTMLDivElement>(null);

  useEffect(() => {
    const onKeyDown = (event: KeyboardEvent): void => {
      if ((event.metaKey || event.ctrlKey) && event.key.toLowerCase() === "k") {
        event.preventDefault();
        setOpen((prev) => !prev);
      } else if (event.key === "Escape") {
        setOpen(false);
      }
    };
    window.addEventListener("keydown", onKeyDown);
    return () => window.removeEventListener("keydown", onKeyDown);
  }, []);

  useEffect(() => {
    if (!open) return;
    const timer = window.setTimeout(() => {
      const input = modalRef.current?.querySelector<HTMLInputElement>("input");
      input?.focus();
    }, 30);
    return () => window.clearTimeout(timer);
  }, [open]);

  const modal =
    open && ExecutionEnvironment.canUseDOM
      ? createPortal(
          <div
            className={styles.backdrop}
            role="dialog"
            aria-modal="true"
            aria-label="Search documentation"
            onClick={(event) => {
              if (event.target === event.currentTarget) setOpen(false);
            }}
          >
            <div className={styles.modal} ref={modalRef}>
              <div
                className={styles.modalBody}
                onClick={(event) => {
                  const target = event.target as HTMLElement;
                  if (target.closest("a")) setOpen(false);
                }}
              >
                <OriginalSearchBar />
              </div>
              <div className={styles.modalFooter}>
                <div className={styles.hints}>
                  <span>
                    <kbd className={styles.kbd}>↵</kbd> select
                  </span>
                  <span>
                    <kbd className={styles.kbd}>↑</kbd>{" "}
                    <kbd className={styles.kbd}>↓</kbd> navigate
                  </span>
                  <span>
                    <kbd className={styles.kbd}>esc</kbd> close
                  </span>
                </div>
                <button
                  type="button"
                  className={styles.closeBtn}
                  onClick={() => setOpen(false)}
                >
                  Close
                </button>
              </div>
            </div>
          </div>,
          document.body,
        )
      : null;

  return (
    <>
      <button
        type="button"
        className={styles.triggerBtn}
        aria-label="Search documentation"
        onClick={() => setOpen(true)}
      >
        <svg
          width="15"
          height="15"
          viewBox="0 0 24 24"
          fill="none"
          stroke="currentColor"
          strokeWidth="2.2"
          strokeLinecap="round"
          strokeLinejoin="round"
          aria-hidden="true"
        >
          <circle cx="11" cy="11" r="8" />
          <path d="m21 21-4.3-4.3" />
        </svg>
        <span className={styles.triggerText}>Search</span>
        <kbd className={styles.kbd}>⌘K</kbd>
      </button>
      {modal}
    </>
  );
}
