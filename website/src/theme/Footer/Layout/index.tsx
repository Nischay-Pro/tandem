import { ThemeClassNames, useColorMode } from "@docusaurus/theme-common";
import useBaseUrl from "@docusaurus/useBaseUrl";
import type { Props } from "@theme/Footer/Layout";
import clsx from "clsx";
import { type KeyboardEvent, type ReactNode, useRef } from "react";

const CHOICES = [
  { value: "light", label: "Light" },
  { value: "dark", label: "Dark" },
  { value: null, label: "System" },
] as const;

function AppearanceControl(): ReactNode {
  const { colorModeChoice, setColorMode } = useColorMode();
  const group = useRef<HTMLDivElement>(null);
  const activeIndex = CHOICES.findIndex((c) => c.value === colorModeChoice);

  const onKeyDown = (event: KeyboardEvent<HTMLDivElement>): void => {
    const step =
      event.key === "ArrowRight" || event.key === "ArrowDown"
        ? 1
        : event.key === "ArrowLeft" || event.key === "ArrowUp"
          ? -1
          : 0;
    if (!step) return;
    event.preventDefault();
    const next = (activeIndex + step + CHOICES.length) % CHOICES.length;
    setColorMode(CHOICES[next].value);
    group.current?.querySelectorAll<HTMLButtonElement>("button")[next]?.focus();
  };

  return (
    <div className="appearance">
      <span className="appearance__label" id="appearance-label">
        Appearance
      </span>
      <div
        ref={group}
        className="segmented"
        role="radiogroup"
        aria-labelledby="appearance-label"
        onKeyDown={onKeyDown}
      >
        {CHOICES.map((choice, index) => (
          <button
            key={choice.label}
            type="button"
            role="radio"
            aria-checked={index === activeIndex}
            tabIndex={index === activeIndex ? 0 : -1}
            className="segmented__option tactile"
            onClick={() => setColorMode(choice.value)}
          >
            {choice.label}
          </button>
        ))}
      </div>
    </div>
  );
}

export default function FooterLayout({ links }: Props): ReactNode {
  const markUrl = useBaseUrl("img/tandem-mark.svg");
  return (
    <footer className={clsx(ThemeClassNames.layout.footer.container, "footer")}>
      <div className="container container-fluid">
        {links}
        <div className="footer__bottom">
          <div className="footer__brand">
            <img src={markUrl} alt="" width={28} height={28} />
            <span>
              <strong>Tandem</strong> · Free and open source under AGPL-3.0
            </span>
          </div>
          <AppearanceControl />
        </div>
      </div>
    </footer>
  );
}
