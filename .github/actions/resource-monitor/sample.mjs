import { appendFileSync, readFileSync, statfsSync } from "node:fs";
import process from "node:process";
import { setInterval } from "node:timers";

const output = process.argv[2];
const workspace = process.env.GITHUB_WORKSPACE || "/";

function cpuTimes() {
  const fields = readFileSync("/proc/stat", "utf8")
    .split("\n")[0]
    .trim()
    .split(/\s+/)
    .slice(1)
    .map(Number);
  const idle = fields[3] + (fields[4] || 0);
  return { idle, total: fields.reduce((sum, value) => sum + value, 0) };
}

function memoryUsedMiB() {
  const info = Object.fromEntries(
    readFileSync("/proc/meminfo", "utf8")
      .split("\n")
      .filter(Boolean)
      .map((line) => {
        const [key, value] = line.split(":");
        return [key, Number.parseInt(value, 10)];
      }),
  );
  return {
    used: Math.round((info.MemTotal - info.MemAvailable) / 1024),
    total: Math.round(info.MemTotal / 1024),
    swap: Math.round((info.SwapTotal - info.SwapFree) / 1024),
  };
}

function diskUsedGiB() {
  const stats = statfsSync(workspace);
  const gib = 1024 ** 3;
  return {
    used: ((stats.blocks - stats.bfree) * stats.bsize) / gib,
    total: (stats.blocks * stats.bsize) / gib,
  };
}

let previous = cpuTimes();
appendFileSync(
  output,
  "seconds,cpu_percent,memory_used_mib,memory_total_mib,swap_used_mib,disk_used_gib,disk_total_gib\n",
);
const started = Date.now();
setInterval(() => {
  const current = cpuTimes();
  const total = current.total - previous.total;
  const cpu =
    total > 0 ? (100 * (total - (current.idle - previous.idle))) / total : 0;
  previous = current;
  const memory = memoryUsedMiB();
  const disk = diskUsedGiB();
  const seconds = Math.round((Date.now() - started) / 1000);
  appendFileSync(
    output,
    `${seconds},${cpu.toFixed(1)},${memory.used},${memory.total},${memory.swap},${disk.used.toFixed(2)},${disk.total.toFixed(2)}\n`,
  );
}, 5000);
