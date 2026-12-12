// Builds the documentation site's screenshots in docs/images/screenshots/ from the screenshot workflow's captures.
// Usage: node scripts/screenshots/site-assets.mjs <captures-dir> [output-dir]
// site-images.json maps each site image to its captures, and page-captures.py adds one image per docs page screen
// declared in docs/features.yml; an image whose captures are missing is left as it is.
import encodeWebp, { init as initWebp } from "@jsquash/webp/encode.js";
import { Resvg } from "@resvg/resvg-js";
import { Buffer } from "node:buffer";
import { execFileSync } from "node:child_process";
import { mkdirSync, readdirSync, readFileSync, writeFileSync } from "node:fs";
import { createRequire } from "node:module";
import { basename, dirname, join, resolve, sep } from "node:path";
import process from "node:process";
import { fileURLToPath } from "node:url";

const root = resolve(dirname(fileURLToPath(import.meta.url)), "../..");
const [captures, output = join(root, "docs/images/screenshots")] =
  process.argv.slice(2);
if (!captures) {
  process.stderr.write(
    "Usage: node scripts/screenshots/site-assets.mjs <captures-dir> [output-dir]\n",
  );
  process.exit(1);
}
const { layouts, images: galleryImages } = JSON.parse(
  readFileSync(join(root, "scripts/screenshots/site-images.json"), "utf8"),
);
const images = {
  ...galleryImages,
  ...JSON.parse(
    execFileSync(
      "python3",
      [join(root, "scripts/screenshots/page-captures.py"), "site-images"],
      { encoding: "utf8" },
    ),
  ),
};
const SHADOW = { offset: 10, blur: 14, opacity: 0.3 };
const WEBP = { quality: 85, alpha_quality: 90, method: 6 };

await initWebp(
  await globalThis.WebAssembly.compile(
    readFileSync(
      createRequire(import.meta.url).resolve(
        "@jsquash/webp/codec/enc/webp_enc.wasm",
      ),
    ),
  ),
);

// The Play listing folders hold copies of the raw captures, so only the raw ones are indexed.
const found = new Map();
for (const entry of readdirSync(captures, {
  recursive: true,
  withFileTypes: true,
}).sort((a, b) =>
  join(a.parentPath, a.name).localeCompare(join(b.parentPath, b.name)),
)) {
  const path = join(entry.parentPath, entry.name);
  if (!entry.isFile() || !entry.name.endsWith(".png")) continue;
  if (path.split(sep).includes("play")) continue;
  const stem = basename(entry.name, ".png");
  if (!found.has(stem)) found.set(stem, path);
}

const size = (png) => [png.readUInt32BE(16), png.readUInt32BE(20)];

function compose(pngs, { height, margin, gap, radius, round }) {
  const shots = pngs.map((png) => {
    const [w, h] = size(png);
    const width = Math.round((w * height) / h);
    return { png, width, rx: round ? Math.min(width, height) / 2 : radius };
  });
  const width =
    2 * margin +
    shots.reduce((sum, shot) => sum + shot.width, 0) +
    gap * (shots.length - 1);
  const canvas = [width, height + 2 * margin];
  let x = margin;
  const placed = shots.map((shot) => {
    const at = { ...shot, x };
    x += shot.width + gap;
    return at;
  });
  const rect = ({ x, width, rx }, y, attrs) =>
    `<rect x="${x}" y="${y}" width="${width}" height="${height}" rx="${rx}" ${attrs}/>`;
  const svg = `<svg xmlns="http://www.w3.org/2000/svg" width="${canvas[0]}" height="${canvas[1]}">
<defs><filter id="shadow" filterUnits="userSpaceOnUse" x="0" y="0" width="${canvas[0]}" height="${canvas[1]}"><feGaussianBlur stdDeviation="${SHADOW.blur}"/></filter>
${placed.map((shot, i) => `<clipPath id="c${i}">${rect(shot, margin, "")}</clipPath>`).join("")}</defs>
<g filter="url(#shadow)">${placed.map((shot) => rect(shot, margin + SHADOW.offset, `fill="#000000" fill-opacity="${SHADOW.opacity}"`)).join("")}</g>
${placed.map((shot, i) => `<image x="${shot.x}" y="${margin}" width="${shot.width}" height="${height}" preserveAspectRatio="none" clip-path="url(#c${i})" href="data:image/png;base64,${shot.png.toString("base64")}"/>`).join("\n")}
</svg>`;
  return new Resvg(svg).render();
}

function unpremultiply(pixels) {
  const data = new Uint8ClampedArray(pixels);
  for (let i = 0; i < data.length; i += 4) {
    const alpha = data[i + 3];
    if (alpha === 0 || alpha === 255) continue;
    for (let c = 0; c < 3; c++) {
      data[i + c] = Math.round((data[i + c] * 255) / alpha);
    }
  }
  return data;
}

const skipped = [];
let written = 0;
for (const [name, { layout, shots }] of Object.entries(images)) {
  for (const mode of name.includes("{mode}") ? ["light", "dark"] : [null]) {
    const file = `${name.replace("{mode}", mode)}.webp`;
    const stems = shots.map((stem) => stem.replace("{mode}", mode));
    const missing = stems.filter((stem) => !found.has(stem));
    if (missing.length > 0) {
      skipped.push(`${file} (missing ${missing.join(", ")})`);
      continue;
    }
    const image = compose(
      stems.map((stem) => readFileSync(found.get(stem))),
      layouts[layout],
    );
    const webp = Buffer.from(
      await encodeWebp(
        {
          data: unpremultiply(image.pixels),
          width: image.width,
          height: image.height,
        },
        WEBP,
      ),
    );
    const target = join(output, file);
    mkdirSync(dirname(target), { recursive: true });
    writeFileSync(target, webp);
    written++;
    process.stdout.write(
      `${file}: ${image.width}x${image.height}, ${webp.length} bytes from ${stems.join(", ")}\n`,
    );
  }
}
const warn = process.env.GITHUB_ACTIONS ? "::warning::" : "";
for (const line of skipped) process.stdout.write(`${warn}Kept ${line}\n`);
process.stdout.write(`Wrote ${written} site images to ${output}\n`);
