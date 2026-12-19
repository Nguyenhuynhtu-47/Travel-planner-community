// Reads JaCoCo CSV reports and writes a Markdown coverage summary for the CI job log.
// Non-blocking: missing reports are reported, never fail the build.
import fs from "node:fs";
import path from "node:path";

const sites = ["jacoco-offline", "jacoco-mysql", "jacoco-e2e", "jacoco-combined"];
const lines = ["## Backend coverage summary", ""];
lines.push("| Report | Line % | Branch % | Lines (cov/total) | Branches (cov/total) |");
lines.push("| --- | --- | --- | --- | --- |");
let any = false;
const target = path.resolve("target");
for (const s of sites) {
  const csv = path.join(target, "site", s, "jacoco.csv");
  if (!fs.existsSync(csv)) {
    lines.push(`| ${s} | _not generated in this run_ | | | |`);
    continue;
  }
  any = true;
  let lm = 0, lc = 0, bm = 0, bc = 0;
  for (const row of fs.readFileSync(csv, "utf8").trim().split(/\r?\n/).slice(1)) {
    const c = row.split(",");
    bm += Number(c[5]); bc += Number(c[6]); lm += Number(c[7]); lc += Number(c[8]);
  }
  const lp = ((100 * lc) / (lc + lm)).toFixed(1);
  const bp = bc + bm === 0 ? "n/a" : ((100 * bc) / (bc + bm)).toFixed(1);
  lines.push(`| ${s} | ${lp}% | ${bp}% | ${lc}/${lc + lm} | ${bc}/${bc + bm} |`);
}
lines.push("");
if (any) lines.push("_Seeder and one-shot migration runners are excluded from coverage reports by design (see docs/plans/test-refactor-plan.md). Coverage gate is report-only by owner decision; no threshold is enforced here._");
if (process.env.GITHUB_STEP_SUMMARY) fs.appendFileSync(process.env.GITHUB_STEP_SUMMARY, lines.join("\n") + "\n");
console.log(lines.join("\n"));
