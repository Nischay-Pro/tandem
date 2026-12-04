import { fitsInside, framedLayout, phoneLayout } from "./store-layout.mjs";
import assert from "node:assert/strict";
import { readFileSync } from "node:fs";
import test from "node:test";
import { URL } from "node:url";

const config = JSON.parse(
  readFileSync(new URL("./store-captions.json", import.meta.url), "utf8"),
);

const phones = [
  [1080, 2400],
  [1080, 2340],
  [1440, 3120],
  [1080, 1920],
  [1140, 2208],
];
const largeScreens = [
  [2480, 2200],
  [2208, 1768],
  [2560, 1600],
  [1600, 2560],
  ...phones,
];
const shots = (sizes) =>
  sizes.flatMap(([w, h]) => [
    { w, h, top: 0 },
    { w, h, top: 63 },
  ]);

test("phone images show the whole device", () => {
  for (const shot of shots(phones)) {
    const layout = phoneLayout(shot, config.phone.size);
    assert.ok(
      fitsInside(layout, config.phone.size),
      `${shot.w}x${shot.h} runs outside ${config.phone.size.join("x")}`,
    );
  }
});

test("foldable and tablet images show the whole device", () => {
  const canvases = [
    ...config.foldable.shots.map(([canvas]) => canvas),
    config.tablet.size,
  ];
  for (const canvas of canvases) {
    for (const shot of shots(largeScreens)) {
      const layout = framedLayout(shot, canvas);
      assert.ok(
        fitsInside(layout, canvas),
        `${shot.w}x${shot.h} runs outside ${canvas.join("x")}`,
      );
    }
  }
});

test("a device past any edge is caught", () => {
  assert.equal(
    fitsInside({ x: 0, y: 400, width: 756, height: 1680 }, [1080, 1920]),
    false,
  );
  assert.equal(
    fitsInside({ x: -1, y: 0, width: 10, height: 10 }, [10, 10]),
    false,
  );
  assert.equal(
    fitsInside({ x: 0, y: 0, width: 10, height: 10 }, [10, 10]),
    true,
  );
});
