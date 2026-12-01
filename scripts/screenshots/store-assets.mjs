// Frames captured screenshots for the Google Play listing and draws its icon and feature graphic.
// Usage: node scripts/screenshots/store-assets.mjs <captures-dir> [output-dir]
// <captures-dir> holds the screenshot workflow's artifacts, one folder per artifact; captions are in store-captions.json.
import { Resvg } from "@resvg/resvg-js";
import { Buffer } from "node:buffer";
import { mkdirSync, readFileSync, rmSync, writeFileSync } from "node:fs";
import { dirname, join, resolve } from "node:path";
import process from "node:process";
import { fileURLToPath } from "node:url";
import { deflateSync } from "node:zlib";

const root = resolve(dirname(fileURLToPath(import.meta.url)), "../..");
const [
  captures,
  output = join(root, "fastlane/metadata/android/en-US/images"),
] = process.argv.slice(2);
if (!captures) {
  process.stderr.write(
    "Usage: node scripts/screenshots/store-assets.mjs <captures-dir> [output-dir]\n",
  );
  process.exit(1);
}
const config = JSON.parse(
  readFileSync(join(root, "scripts/screenshots/store-captions.json"), "utf8"),
);
const font = join(
  root,
  "mobile/composeApp/src/commonMain/composeResources/font/inter_variable.ttf",
);
const mark = readFileSync(
  join(root, "mobile/branding/tandem-mark.svg"),
  "utf8",
);
const PURPLE_TOP = "#7C55D3";
const PURPLE_BOTTOM = "#5B36B0";

const size = (png) => [png.readUInt32BE(16), png.readUInt32BE(20)];
const href = (png) => `data:image/png;base64,${png.toString("base64")}`;

function render(svg) {
  return new Resvg(svg, {
    font: {
      fontFiles: [font],
      loadSystemFonts: false,
      defaultFontFamily: "Inter",
    },
  }).render();
}

const crcTable = Array.from({ length: 256 }, (_, n) => {
  let c = n;
  for (let k = 0; k < 8; k++) c = c & 1 ? 0xedb88320 ^ (c >>> 1) : c >>> 1;
  return c >>> 0;
});

function crc(bytes) {
  let c = 0xffffffff;
  for (const b of bytes) c = crcTable[(c ^ b) & 0xff] ^ (c >>> 8);
  return (c ^ 0xffffffff) >>> 0;
}

function chunk(type, data) {
  const length = Buffer.alloc(4);
  length.writeUInt32BE(data.length);
  const body = Buffer.concat([Buffer.from(type), data]);
  const sum = Buffer.alloc(4);
  sum.writeUInt32BE(crc(body));
  return Buffer.concat([length, body, sum]);
}

// Play wants screenshots without transparency, so every image is written as 24-bit RGB.
function opaquePng({ width, height, pixels }) {
  const stride = width * 3 + 1;
  const raw = Buffer.alloc(stride * height);
  for (let y = 0; y < height; y++) {
    for (let x = 0; x < width; x++) {
      const from = (y * width + x) * 4;
      raw.set(pixels.subarray(from, from + 3), y * stride + 1 + x * 3);
    }
  }
  const header = Buffer.alloc(13);
  header.writeUInt32BE(width, 0);
  header.writeUInt32BE(height, 4);
  header[8] = 8;
  header[9] = 2;
  return Buffer.concat([
    Buffer.from([137, 80, 78, 71, 13, 10, 26, 10]),
    chunk("IHDR", header),
    chunk("IDAT", deflateSync(raw, { level: 9 })),
    chunk("IEND", Buffer.alloc(0)),
  ]);
}

function write(path, svg) {
  mkdirSync(dirname(path), { recursive: true });
  writeFileSync(path, opaquePng(render(svg)));
}

// Drops the device status bar: the rows from the top whose left edge matches the first row's color.
function withoutStatusBar(png) {
  const [w, h] = size(png);
  const { pixels } = render(
    `<svg xmlns="http://www.w3.org/2000/svg" width="${w}" height="${h}"><image width="${w}" height="${h}" href="${href(png)}"/></svg>`,
  );
  const at = (y) => pixels.subarray((y * w + 5) * 4, (y * w + 5) * 4 + 3);
  const first = at(2);
  let y = 3;
  while (y < h / 8 && at(y).every((v, i) => Math.abs(v - first[i]) < 3)) y++;
  return { png, w, h, top: y < h / 8 ? y : 0 };
}

const background = (w, h) =>
  `<defs><linearGradient id="bg" x1="0" y1="0" x2="0" y2="1"><stop offset="0" stop-color="${PURPLE_TOP}"/><stop offset="1" stop-color="${PURPLE_BOTTOM}"/></linearGradient></defs><rect width="${w}" height="${h}" fill="url(#bg)"/>`;

function card({ png, w, h, top }, x, y, width, height, radius, shadow) {
  const scale = width / w;
  return `<defs><clipPath id="c"><rect x="${x}" y="${y}" width="${width}" height="${height}" rx="${radius}"/></clipPath>
<filter id="s" x="-20%" y="-20%" width="140%" height="140%"><feDropShadow dx="0" dy="${shadow}" stdDeviation="${shadow * 1.6}" flood-color="#1E0B4A" flood-opacity="0.45"/></filter></defs>
<rect x="${x}" y="${y}" width="${width}" height="${height}" rx="${radius}" fill="#FFFFFF" filter="url(#s)"/>
<image x="${x}" y="${y - top * scale}" width="${width}" height="${h * scale}" clip-path="url(#c)" href="${href(png)}"/>
<rect x="${x}" y="${y}" width="${width}" height="${height}" rx="${radius}" fill="none" stroke="#FFFFFF" stroke-opacity="0.35" stroke-width="${Math.max(2, radius / 18)}"/>`;
}

function phone(shot, [w, h], first, second) {
  const shotWidth = Math.round(w * 0.7);
  const shotHeight = Math.round((shotWidth * shot.h) / shot.w);
  const text = (y, line, opacity) =>
    `<text x="${w / 2}" y="${y}" text-anchor="middle" font-family="Inter" font-size="76" fill="#FFFFFF" fill-opacity="${opacity}">${line}</text>`;
  return `<svg xmlns="http://www.w3.org/2000/svg" width="${w}" height="${h}">${background(w, h)}${text(190, first, 1)}${text(285, second, 0.82)}${card(shot, (w - shotWidth) / 2, 400, shotWidth, shotHeight, 56, 18)}</svg>`;
}

function framed(shot, [w, h], caption) {
  const visible = shot.h - shot.top;
  const fontSize = Math.round(h > w * 1.2 ? w * 0.07 : Math.min(w, h) * 0.055);
  const head = Math.round(fontSize * 2.6);
  const margin = Math.round(Math.min(w, h) * 0.06);
  const scale = Math.min(
    (w - 2 * margin) / shot.w,
    (h - head - margin) / visible,
  );
  const width = Math.round(shot.w * scale);
  const height = Math.round(visible * scale);
  const x = Math.round((w - width) / 2);
  const y = head + Math.round((h - head - margin - height) / 2);
  return `<svg xmlns="http://www.w3.org/2000/svg" width="${w}" height="${h}">${background(w, h)}
<text x="${w / 2}" y="${Math.round(head * 0.62)}" text-anchor="middle" font-family="Inter" font-size="${fontSize}" fill="#FFFFFF">${caption}</text>
${card(shot, x, y, width, height, Math.round(Math.min(width, height) * 0.03), Math.round(fontSize * 0.25))}</svg>`;
}

function plain(png, fill) {
  const [w, h] = size(png);
  return `<svg xmlns="http://www.w3.org/2000/svg" width="${w}" height="${h}"><rect width="${w}" height="${h}" fill="${fill}"/><image width="${w}" height="${h}" href="${href(png)}"/></svg>`;
}

const capture = (path) => readFileSync(join(captures, path));

for (const folder of [
  "phoneScreenshots",
  "foldableScreenshots",
  ...config.tablet.folders,
  "wearScreenshots",
]) {
  rmSync(join(output, folder), { recursive: true, force: true });
}
config.phone.shots.forEach(([path, first, second], i) => {
  const png = capture(path);
  const [w, h] = size(png);
  write(
    join(output, `phoneScreenshots/${i + 1}_en-US.png`),
    phone({ png, w, h, top: 0 }, config.phone.size, first, second),
  );
});
config.foldable.shots.forEach(([canvas, path, caption], i) => {
  write(
    join(output, `foldableScreenshots/${i + 1}_en-US.png`),
    framed(withoutStatusBar(capture(path)), canvas, caption),
  );
});
config.tablet.shots.forEach(([path, caption], i) => {
  const svg = framed(
    withoutStatusBar(capture(path)),
    config.tablet.size,
    caption,
  );
  config.tablet.folders.forEach((folder) =>
    write(join(output, `${folder}/${i + 1}_en-US.png`), svg),
  );
});
config.wear.forEach((path, i) =>
  write(
    join(output, `wearScreenshots/${i + 1}_en-US.png`),
    plain(capture(path), "#000000"),
  ),
);

mkdirSync(output, { recursive: true });
writeFileSync(
  join(output, "icon.png"),
  new Resvg(mark, { fitTo: { mode: "width", value: 512 } }).render().asPng(),
);
const strokes = mark.match(/<g[\s\S]*<\/g>/)[0];
write(
  join(output, "featureGraphic.png"),
  `<svg xmlns="http://www.w3.org/2000/svg" width="1024" height="500"><defs><radialGradient id="g" cx="50%" cy="45%" r="75%"><stop offset="0" stop-color="#8D6BDB"/><stop offset="1" stop-color="#6B46C1"/></radialGradient></defs><rect width="1024" height="500" fill="url(#g)"/><g transform="translate(512 250) scale(0.34) translate(-620 -638)">${strokes}</g></svg>`,
);
process.stdout.write(`Wrote store assets to ${output}\n`);
