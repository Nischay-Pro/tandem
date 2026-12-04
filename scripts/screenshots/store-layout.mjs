// Where store-assets.mjs places each captured screen; a shot is { w, h, top } with `top` rows of status bar hidden.

export const PHONE_CAPTION = { size: 76, lines: [160, 250] };

export function phoneLayout(shot, [w, h]) {
  const top = 330;
  const margin = 80;
  const visible = shot.h - shot.top;
  const width = Math.round(
    Math.min(w * 0.7, ((h - top - margin) * shot.w) / visible),
  );
  const height = Math.round((width * visible) / shot.w);
  return {
    x: Math.round((w - width) / 2),
    y: top,
    width,
    height,
    radius: Math.round(width * 0.074),
    shadow: 18,
  };
}

export function framedLayout(shot, [w, h]) {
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
  return {
    fontSize,
    captionY: Math.round(head * 0.62),
    x: Math.round((w - width) / 2),
    y: head + Math.round((h - head - margin - height) / 2),
    width,
    height,
    radius: Math.round(Math.min(width, height) * 0.03),
    shadow: Math.round(fontSize * 0.25),
  };
}

export const fitsInside = ({ x, y, width, height }, [w, h]) =>
  x >= 0 && y >= 0 && x + width <= w && y + height <= h;
