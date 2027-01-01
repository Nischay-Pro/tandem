// Records what Actual's REGEX formula functions give, from its own plugin running in the spreadsheet engine it ships,
// and what JavaScript's regular expressions find for generated patterns. Run from the repository root, naming a folder
// where `npm install hyperformula@3.5.0` was run.
import { Buffer } from "node:buffer";
import console from "node:console";
import crypto from "node:crypto";
import fs from "node:fs";
import {
  createRequire,
  registerHooks,
  stripTypeScriptTypes,
} from "node:module";
import path from "node:path";
import process from "node:process";
import { fileURLToPath, pathToFileURL, URL } from "node:url";

// The plugin isn't published to npm, so it is read from Actual's repository. It runs here, so each release names its
// commit and the file's SHA-256, and a file that differs stops the script before anything runs.
const releases = {
  "v27.1.0": {
    commit: "c48ca7a8de21d94e6e23f36ea536993189a5132f",
    sha256: "985ca0200835f12b349cb463ab08f1e71be6ca190c071f201c413752e4159947",
  },
};
const version = process.env.ACTUAL_VERSION ?? "v27.1.0";
const release = releases[version];
if (!release) throw new Error(`Add ${version} and its file hash`);
const engineFolder = process.argv[2];
if (!engineFolder) throw new Error("Name the folder holding hyperformula");
const response = await globalThis.fetch(
  `https://raw.githubusercontent.com/actualbudget/actual/${release.commit}/packages/loot-core/src/shared/formulas/customFunctions.ts`,
);
if (!response.ok) throw new Error(`HTTP ${response.status}`);
const bytes = Buffer.from(await response.arrayBuffer());
const found = crypto.createHash("sha256").update(bytes).digest("hex");
if (found !== release.sha256) {
  throw new Error(`SHA-256 is ${found}, expected ${release.sha256}`);
}

const require = createRequire(path.resolve(engineFolder, "package.json"));
const engine = pathToFileURL(require.resolve("hyperformula")).href;
const stubs = {
  "#shared/currencies":
    "export const getCurrency = () => ({ symbol: '$', decimalPlaces: 2 });",
  "#shared/util": "export const integerToAmount = (a, d = 2) => a / 10 ** d;",
};
registerHooks({
  resolve(specifier, context, nextResolve) {
    if (specifier === "hyperformula") {
      return { url: engine, shortCircuit: true };
    }
    if (specifier === "actual:functions" || specifier in stubs) {
      const url = specifier.startsWith("actual:")
        ? specifier
        : `actual:${specifier}`;
      return { url, shortCircuit: true };
    }
    return nextResolve(specifier, context);
  },
  load(url, context, nextLoad) {
    if (!url.startsWith("actual:")) return nextLoad(url, context);
    const source =
      url === "actual:functions"
        ? stripTypeScriptTypes(bytes.toString("utf8"))
        : stubs[url.slice("actual:".length)];
    return { format: "module", source, shortCircuit: true };
  },
});
const functions = await import("actual:functions");
const { HyperFormula } = require("hyperformula");
HyperFormula.registerLanguage(
  "enUS",
  require("hyperformula/i18n/languages/enUS").default,
);
HyperFormula.registerFunctionPlugin(
  functions.CustomFunctionsPlugin,
  functions.customFunctionsTranslations,
);

function evaluate(formula) {
  const book = HyperFormula.buildEmpty({
    licenseKey: "gpl-v3",
    language: "enUS",
    localeLang: "en-US",
    dateFormats: ["DD/MM/YYYY", "YYYY-MM-DD", "YYYY/MM/DD"],
  });
  const sheet = book.getSheetId(book.addSheet("Sheet1"));
  book.setCellContents({ sheet, col: 0, row: 0 }, [[formula]]);
  const value = book.getCellValue({ sheet, col: 0, row: 0 });
  book.destroy();
  return value !== null && typeof value === "object"
    ? { formula, error: value.type }
    : { formula, value };
}

const r = String.raw;
const formulas = [
  r`=REGEXMATCH("Rent 2027","\d+")`,
  r`=IFERROR(IF(REGEXMATCH("Rent 2027","\d+"),100,0),0)`,
  r`=REGEXMATCH("ABC","abc")`,
  r`=REGEXMATCH("ABC","abc","i")`,
  r`=REGEXMATCH("ABC","abc",)`,
  r`=REGEXMATCH("ÉCOLE","école","i")`,
  r`=REGEXMATCH(1234,2)`,
  r`=REGEXMATCH(0.1,"^0\.1$")`,
  r`=REGEXMATCH(A5,"^$")`,
  r`=REGEXMATCH("abc","(")`,
  r`=REGEXMATCH("abc","[a")`,
  r`=REGEXMATCH("abc","a{2,1}")`,
  r`=REGEXMATCH("abc","a","gg")`,
  r`=REGEXMATCH("abc","a","z")`,
  r`=REGEXMATCH("abc","a","uv")`,
  r`=REGEXMATCH("abc","a","dims")`,
  r`=REGEXMATCH("abc","b","y")`,
  r`=IFERROR(REGEXMATCH("abc","+"),"bad")`,
  r`=REGEXMATCH(1/0,"x")`,
  r`=REGEXMATCH("x",1/0)`,
  r`=REGEXREPLACE(1/0,"(","x")`,
  r`=REGEXMATCH("x")`,
  r`=REGEXMATCH("x","x","g","g")`,
  r`=REGEXEXTRACT("a1b22","\d+")`,
  r`=REGEXEXTRACT("a1b22","x")`,
  r`=REGEXEXTRACT("a1b22","x","g")`,
  r`=REGEXEXTRACT("a1","(\d)","g")`,
  r`=REGEXEXTRACT("ab","(x)?b")`,
  r`=REGEXEXTRACT("Total: 45.10 EUR","([\d.]+) EUR")`,
  r`=REGEXEXTRACT("Total: 45.10 EUR","[\d.]+ (?=EUR)")+1`,
  r`=REGEXEXTRACT("a1","(z)(y)")`,
  r`=REGEXEXTRACT("a1b22","(\d)","g")`,
  r`=REGEXEXTRACT("a1b22","(\w)(\d+)")`,
  r`=REGEXEXTRACT("ab","(a)|(b)")`,
  r`=CONCATENATE(REGEXEXTRACT("a1b22","\d+","g"))`,
  r`=CONCATENATE(REGEXEXTRACT("a1b22","(\w)(\d+)"))`,
  r`=CONCATENATE("<",REGEXEXTRACT("a1b22c333","(\w)(\d+)","g"),">")`,
  r`=CONCATENATE(REGEXEXTRACT("ab","(a)|(b)"))`,
  r`=CONCATENATE(REGEXEXTRACT("ab","","g"),"|")`,
  r`=SUM(REGEXEXTRACT("12","\d+"),1)`,
  r`=REGEXEXTRACT("12","\d+")=12`,
  r`=REGEXEXTRACT("a1","x")&"-"`,
  r`=REGEXREPLACE("a1b22","\d","#")`,
  r`=REGEXREPLACE("a1b22","\d")`,
  r`=REGEXREPLACE("a1b22","\d",)`,
  r`=REGEXREPLACE("a1b22","\d","#",)`,
  r`=REGEXREPLACE("a1b22","\d","#","")`,
  r`=REGEXREPLACE("abc","(b)","[$1$&$$]")`,
  r`=REGEXREPLACE("abab","ab","x","y")`,
  r`=REGEXREPLACE("1,234.50",",")*2`,
  r`=REGEXREPLACE("John Smith","(?<first>\w+) (?<last>\w+)","$<last>, $<first>")`,
  r`=REGEXREPLACE("abc","","-")`,
  r`=LEN(REGEXREPLACE("a\b","\\",""))`,
];

// A seeded generator, so that a second run writes the same file.
let seed = 27;
function random(limit) {
  seed = (seed * 48271) % 2147483647;
  return seed % limit;
}
const pick = (list) => list[random(list.length)];
const several = (list, most) =>
  Array.from({ length: random(most + 1) }, () => pick(list)).join("");

const letters = ["a", "b", "A", "1", "2", "_", " ", "-", "é", "É", ".", "\n"];
const atoms = [
  ..."aabbA12_ -é",
  ".",
  ".",
  r`\d`,
  r`\w`,
  r`\s`,
  r`\D`,
  r`\W`,
  r`\S`,
  r`\.`,
  r`\-`,
  r`\n`,
  r`\x41`,
  r`\u00e9`,
  r`\1`,
  r`\2`,
  "[ab]",
  "[^a]",
  "[a-z]",
  "[^A-Z0-9]",
  r`[\d.]`,
  "[-a]",
  "[a-]",
  "[]",
  "[^]",
  "À",
];
const anchors = ["^", "$", r`\b`, r`\B`];
const quantifiers = ["*", "+", "?", "{2}", "{1,}", "{0,2}", "{1,3}"];

function term(depth) {
  const roll = random(depth > 2 ? 8 : 12);
  if (roll === 0) return pick(anchors);
  if (roll === 9) {
    return `${pick(["(", "(", "(?:"])}${alternation(depth + 1)})`;
  }
  if (roll === 10) return `(${alternation(depth + 1)})`;
  if (roll === 11) return `(${pick(["?=", "?!"])}${alternation(depth + 1)})`;
  const atom = roll > 8 ? `(${alternation(depth + 1)})` : pick(atoms);
  return atom;
}
function sequence(depth) {
  return Array.from({ length: random(4) + 1 }, () => {
    const next = term(depth);
    const quantifiable = !anchors.includes(next) && !/^\(\?[=!]/.test(next);
    return quantifiable && random(3) === 0
      ? `${next}${pick(quantifiers)}${random(4) === 0 ? "?" : ""}`
      : next;
  }).join("");
}
function alternation(depth) {
  const first = sequence(depth);
  return random(5) === 0 ? `${first}|${sequence(depth)}` : first;
}

const garbage = [..."()[]{}*+?|\\^$.-a1,<>=!:kd"];
const replacements = [
  "$1",
  "$2",
  "$&",
  "$`",
  "$'",
  "$$",
  "$0",
  "$10",
  "$<n>",
  "$<",
  "$",
  "x",
  "-",
];

function javascript(pattern, flags, text, replacement) {
  let regex;
  try {
    regex = new RegExp(pattern, flags);
  } catch {
    return { pattern, flags, invalid: true };
  }
  const matches = regex.global
    ? [...text.matchAll(new RegExp(pattern, flags))]
    : [text.match(new RegExp(pattern, flags))].filter(Boolean);
  const extract = matches.flatMap((match) =>
    match.length === 1 ? [match[0]] : match.slice(1).map((m) => m ?? ""),
  );
  return {
    pattern,
    flags,
    text,
    replacement,
    test: text.match(new RegExp(pattern, flags)) !== null,
    extract,
    replaced: text.replace(new RegExp(pattern, flags), replacement),
  };
}

const patterns = [];
for (let i = 0; i < 900; i++) {
  const named = random(12) === 0 ? `(?<n>${sequence(2)})` : "";
  patterns.push(
    javascript(
      named + alternation(0),
      several(["g", "i", "m", "s", "y"], 2).replace(/(.)\1/g, "$1"),
      several(letters, 12),
      several(replacements, 3),
    ),
  );
}
for (let i = 0; i < 300; i++) {
  patterns.push(
    javascript(
      several(garbage, 7),
      pick(["", "g", "i"]),
      several(letters, 6),
      "x",
    ),
  );
}

const out = fileURLToPath(
  new URL(
    `../../mobile/data/src/jvmTest/resources/actual/formula-regex/${version}.json`,
    import.meta.url,
  ),
);
fs.mkdirSync(path.dirname(out), { recursive: true });
fs.writeFileSync(
  out,
  `${JSON.stringify({ formulas: formulas.map(evaluate), patterns })}\n`,
);
console.log(`Wrote ${out}`);
