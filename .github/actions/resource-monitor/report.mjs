import { log } from "node:console";
import { appendFileSync, existsSync, readFileSync } from "node:fs";
import process from "node:process";

const samples = process.env.STATE_samples;
const pid = Number(process.env.STATE_pid);
if (pid) {
  try {
    process.kill(pid);
  } catch {
    // The sampler already stopped.
  }
}
if (!samples || !existsSync(samples)) {
  process.exit(0);
}

const rows = readFileSync(samples, "utf8")
  .trim()
  .split("\n")
  .slice(1)
  .map((line) => line.split(",").map(Number));
if (rows.length === 0) {
  process.exit(0);
}

const column = (index) => rows.map((row) => row[index]);
const max = (values) => Math.max(...values);
const average = (values) =>
  values.reduce((sum, value) => sum + value, 0) / values.length;
const cpu = column(1);
const memory = column(2);
const [, , , memoryTotal, , , diskTotal] = rows.at(-1);
const disk = column(5);
const minutes = (rows.at(-1)[0] / 60).toFixed(1);

const summary = [
  `### Runner resources (${process.env.GITHUB_JOB})`,
  "",
  `${rows.length} samples over ${minutes} min.`,
  "",
  "| Resource | Average | Peak | Capacity |",
  "| --- | --- | --- | --- |",
  `| CPU | ${average(cpu).toFixed(0)}% | ${max(cpu).toFixed(0)}% | 100% |`,
  `| Memory | ${(average(memory) / 1024).toFixed(1)} GiB | ${(max(memory) / 1024).toFixed(1)} GiB | ${(memoryTotal / 1024).toFixed(1)} GiB |`,
  `| Swap | ${(average(column(4)) / 1024).toFixed(1)} GiB | ${(max(column(4)) / 1024).toFixed(1)} GiB | |`,
  `| Disk | ${average(disk).toFixed(1)} GiB | ${max(disk).toFixed(1)} GiB | ${diskTotal.toFixed(1)} GiB |`,
  "",
].join("\n");
appendFileSync(process.env.GITHUB_STEP_SUMMARY, summary);
log(summary);
