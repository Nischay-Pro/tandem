// Frames captured screenshots for the Google Play listing and draws its icon and feature graphic.
// Usage: node scripts/screenshots/store-assets.mjs <captures-dir> [output-dir]
// <captures-dir> holds the screenshot workflow's artifacts, one folder per artifact; captions are in store-captions.json.
import {
  fitsInside,
  framedLayout,
  PHONE_CAPTION,
  phoneLayout,
} from "./store-layout.mjs";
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

function pixelsOf(png) {
  const [w, h] = size(png);
  return render(
    `<svg xmlns="http://www.w3.org/2000/svg" width="${w}" height="${h}"><image width="${w}" height="${h}" href="${href(png)}"/></svg>`,
  ).pixels;
}

// A capture taken with a smaller window size than the emulator's panel comes back letterboxed in black; this cuts the bars off.
function withoutLetterbox(png) {
  const [w, h] = size(png);
  const pixels = pixelsOf(png);
  const black = (x, y) =>
    pixels.subarray((y * w + x) * 4, (y * w + x) * 4 + 3).every((v) => v < 3);
  const blankColumn = (x) =>
    [0.25, 0.5, 0.75].every((f) => black(x, Math.floor(h * f)));
  const blankRow = (y) =>
    [0.25, 0.5, 0.75].every((f) => black(Math.floor(w * f), y));
  let left = 0;
  let right = w;
  let top = 0;
  let bottom = h;
  while (left < w / 3 && blankColumn(left)) left++;
  while (right > (w * 2) / 3 && blankColumn(right - 1)) right--;
  while (top < h / 3 && blankRow(top)) top++;
  while (bottom > (h * 2) / 3 && blankRow(bottom - 1)) bottom--;
  if (left === 0 && top === 0 && right === w && bottom === h) return png;
  const width = right - left;
  const height = bottom - top;
  return opaquePng(
    render(
      `<svg xmlns="http://www.w3.org/2000/svg" width="${width}" height="${height}"><image x="${-left}" y="${-top}" width="${w}" height="${h}" href="${href(png)}"/></svg>`,
    ),
  );
}

// Drops the device status bar: the rows from the top whose left edge matches the first row's color.
function withoutStatusBar(png) {
  const [w, h] = size(png);
  const pixels = pixelsOf(png);
  const at = (y) => pixels.subarray((y * w + 5) * 4, (y * w + 5) * 4 + 3);
  const first = at(2);
  let y = 3;
  while (y < h / 8 && at(y).every((v, i) => Math.abs(v - first[i]) < 3)) y++;
  return { png, w, h, top: y < h / 8 ? y : 0 };
}

function checked(layout, canvas, name) {
  if (!fitsInside(layout, canvas)) {
    throw new Error(
      `${name}: the framed device runs outside the ${canvas.join("x")} image`,
    );
  }
  return layout;
}

const background = (w, h) =>
  `<defs><linearGradient id="bg" x1="0" y1="0" x2="0" y2="1"><stop offset="0" stop-color="${PURPLE_TOP}"/><stop offset="1" stop-color="${PURPLE_BOTTOM}"/></linearGradient></defs><rect width="${w}" height="${h}" fill="url(#bg)"/>`;

function card({ png, w, h, top }, { x, y, width, height, radius, shadow }) {
  const scale = width / w;
  return `<defs><clipPath id="c"><rect x="${x}" y="${y}" width="${width}" height="${height}" rx="${radius}"/></clipPath>
<filter id="s" x="-20%" y="-20%" width="140%" height="140%"><feDropShadow dx="0" dy="${shadow}" stdDeviation="${shadow * 1.6}" flood-color="#1E0B4A" flood-opacity="0.45"/></filter></defs>
<rect x="${x}" y="${y}" width="${width}" height="${height}" rx="${radius}" fill="#FFFFFF" filter="url(#s)"/>
<image x="${x}" y="${y - top * scale}" width="${width}" height="${h * scale}" clip-path="url(#c)" href="${href(png)}"/>
<rect x="${x}" y="${y}" width="${width}" height="${height}" rx="${radius}" fill="none" stroke="#FFFFFF" stroke-opacity="0.35" stroke-width="${Math.max(2, radius / 18)}"/>`;
}

function phone(shot, [w, h], first, second, name) {
  const layout = checked(phoneLayout(shot, [w, h]), [w, h], name);
  const text = (y, line, opacity) =>
    `<text x="${w / 2}" y="${y}" text-anchor="middle" font-family="Inter" font-size="${PHONE_CAPTION.size}" fill="#FFFFFF" fill-opacity="${opacity}">${line}</text>`;
  const [one, two] = PHONE_CAPTION.lines;
  return `<svg xmlns="http://www.w3.org/2000/svg" width="${w}" height="${h}">${background(w, h)}${text(one, first, 1)}${text(two, second, 0.82)}${card(shot, layout)}</svg>`;
}

function framed(shot, [w, h], caption, name) {
  const layout = checked(framedLayout(shot, [w, h]), [w, h], name);
  return `<svg xmlns="http://www.w3.org/2000/svg" width="${w}" height="${h}">${background(w, h)}
<text x="${w / 2}" y="${layout.captionY}" text-anchor="middle" font-family="Inter" font-size="${layout.fontSize}" fill="#FFFFFF">${caption}</text>
${card(shot, layout)}</svg>`;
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
    phone({ png, w, h, top: 0 }, config.phone.size, first, second, path),
  );
});
config.foldable.shots.forEach(([canvas, path, caption], i) => {
  write(
    join(output, `foldableScreenshots/${i + 1}_en-US.png`),
    framed(
      withoutStatusBar(withoutLetterbox(capture(path))),
      canvas,
      caption,
      path,
    ),
  );
});
config.tablet.shots.forEach(([path, caption], i) => {
  const svg = framed(
    withoutStatusBar(capture(path)),
    config.tablet.size,
    caption,
    path,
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
