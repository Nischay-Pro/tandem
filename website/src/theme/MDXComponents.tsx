import { useColorMode } from "@docusaurus/theme-common";
import useBaseUrl from "@docusaurus/useBaseUrl";
import MDXComponents from "@theme-original/MDXComponents";
import TabItem from "@theme/TabItem";
import Tabs from "@theme/Tabs";
import type { ImgHTMLAttributes, ReactNode } from "react";

const FEATURE_SCREENSHOTS = new Set([
  "automations-banking-security",
  "budgeting-control",
  "dashboards-subscriptions",
  "household-currencies",
  "insights-reports",
  "planning-goals-debt",
  "retirement-life",
  "rules-schedules-payees",
]);

const ROOT_SCREENSHOTS = new Set([
  "category-insights",
  "foldable-two-pane",
  "hero",
  "ipad-accounts",
  "ipad-reports",
  "phone-accounts-reports",
  "tablet-budget",
]);

function ThemedMdxImg(props: ImgHTMLAttributes<HTMLImageElement>): ReactNode {
  const { colorMode } = useColorMode();
  const baseUrl = useBaseUrl("screenshots/");
  const { width, height, ...rest } = props;
  void width;
  void height;
  const rawSrc = rest.src ?? "";

  let resolvedSrc = rawSrc;
  let isPageScreenshot = false;
  const match = rawSrc.match(
    /\/([a-z0-9-]+)-light(?:-[a-f0-9]+)?\.webp(?:\?.*)?$/i,
  );
  if (match) {
    const stem = match[1];
    const mode = colorMode === "dark" ? "dark" : "light";
    if (stem.startsWith("page-")) {
      resolvedSrc = `${baseUrl}pages/${stem}-${mode}.webp`;
      isPageScreenshot = true;
    } else if (FEATURE_SCREENSHOTS.has(stem)) {
      resolvedSrc = `${baseUrl}features/${stem}-${mode}.webp`;
    } else if (ROOT_SCREENSHOTS.has(stem)) {
      resolvedSrc = `${baseUrl}${stem}-${mode}.webp`;
    }
  }

  const img = (
    <img
      {...rest}
      className={
        isPageScreenshot
          ? [rest.className, "doc-page-screenshot"].filter(Boolean).join(" ")
          : rest.className
      }
      src={resolvedSrc}
      style={{
        ...rest.style,
        maxWidth: "100%",
        height: "auto",
      }}
    />
  );

  if (isPageScreenshot && rest.alt) {
    return (
      <span className="doc-page-figure">
        {img}
        <span className="doc-page-caption">{rest.alt}</span>
      </span>
    );
  }

  return img;
}

export default {
  ...MDXComponents,
  img: ThemedMdxImg,
  Tabs,
  TabItem,
};
