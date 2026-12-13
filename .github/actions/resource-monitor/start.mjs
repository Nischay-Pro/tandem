import { spawn } from "node:child_process";
import { log } from "node:console";
import { appendFileSync } from "node:fs";
import { join } from "node:path";
import process from "node:process";
import { fileURLToPath, URL } from "node:url";

if (process.platform !== "linux") {
  log(`Resource monitoring needs Linux; skipping on ${process.platform}.`);
  process.exit(0);
}

const samples = join(
  process.env.RUNNER_TEMP,
  `resource-samples-${process.pid}.csv`,
);
const sampler = spawn(
  process.execPath,
  [fileURLToPath(new URL("sample.mjs", import.meta.url)), samples],
  {
    detached: true,
    stdio: "ignore",
  },
);
sampler.unref();
appendFileSync(
  process.env.GITHUB_STATE,
  `samples=${samples}\npid=${sampler.pid}\n`,
);
log(`Sampling CPU, memory and disk every 5 seconds into ${samples}.`);
