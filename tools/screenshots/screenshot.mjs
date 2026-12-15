import { chromium } from "playwright";
import fs from "node:fs";
import path from "node:path";
import { fileURLToPath } from "node:url";

const __dirname = path.dirname(fileURLToPath(import.meta.url));
const ROOT = path.resolve(__dirname, "../..");
const OUT = path.join(ROOT, "docs/screenshots");
const UI = process.env.UI_URL || "http://localhost:5175";
const API = process.env.API_URL || "http://localhost:8080";
const phase = process.argv[2] || "phase1";

fs.mkdirSync(OUT, { recursive: true });

const browser = await chromium.launch({ channel: "chrome", headless: true });
const page = await browser.newPage({ viewport: { width: 1440, height: 900 } });

let index = 0;
async function must(text, timeout = 15000) {
  await page.getByText(text, { exact: false }).first().waitFor({ state: "visible", timeout });
}
async function shot(name, fullPage = false) {
  const file = path.join(OUT, `${name}.png`);
  await page.screenshot({ path: file, fullPage });
  const size = fs.statSync(file).size;
  if (size < 5000) throw new Error(`Screenshot looks blank (${size} bytes): ${file}`);
  index += 1;
  console.log(`OK ${name}.png (${size} bytes)`);
}
function escapeHtml(s) {
  return s.replaceAll("&", "&amp;").replaceAll("<", "&lt;").replaceAll(">", "&gt;");
}
async function darkTextShot(name, title, text) {
  const dark = await browser.newPage({ viewport: { width: 1440, height: 900 } });
  await dark.setContent(`<!doctype html><html><body style="margin:0;background:#0d1117;color:#c9d1d9;font-family:Menlo,Monaco,Consolas,monospace;font-size:11px;line-height:1.45;">
    <div style="padding:18px 24px;border-bottom:1px solid #30363d;color:#58a6ff;font-size:14px;">${escapeHtml(title)}</div>
    <pre style="padding:18px 24px;margin:0;white-space:pre-wrap;">${escapeHtml(text)}</pre>
  </body></html>`);
  const file = path.join(OUT, `${name}.png`);
  await dark.screenshot({ path: file });
  const size = fs.statSync(file).size;
  if (size < 5000) throw new Error(`Screenshot looks blank (${size} bytes): ${file}`);
  console.log(`OK ${name}.png (${size} bytes)`);
  await dark.close();
}

try {
  if (phase === "phase1") {
    await page.goto(`${UI}/`);
    await must("Dashboard");
    await must("Pending pairs");
    await shot("01-dashboard-empty");

    await page.goto(`${UI}/duplicates`);
    await must("Duplicate pairs");
    await must("No pairs found.");
    await shot("02-duplicates-empty");

    await page.goto(`${UI}/detect`);
    await must("Detection");
    await page.getByRole("button", { name: "Dry run" }).click();
    await must("Sources scanned");
    await must("Qualifying pairs");
    await must("Qualifying sample");
    await shot("03-detection-dryrun-result");

    await page.getByRole("button", { name: /Persist/ }).click();
    await must("Persist blocked (409)");
    await must("synthetic-only");
    await shot("04-detection-persist-blocked-409");
  } else if (phase === "phase2") {
    await page.goto(`${UI}/detect`);
    await must("Detection");
    await page.getByRole("button", { name: /Persist/ }).click();
    await must("Inserted");
    await shot("05-detection-persist-success");

    await page.goto(`${UI}/duplicates`);
    await must("Duplicate pairs");
    await page.locator("table tbody tr").first().waitFor({ timeout: 15000 });
    await must("%");
    await shot("06-duplicates-list-pending");

    await page.locator("select").selectOption("PENDING");
    await page.waitForTimeout(800);
    await page.locator("table tbody tr").first().waitFor({ timeout: 15000 });
    await shot("07-duplicates-filter-status");

    await page.locator("table tbody tr a").first().click();
    await must("Review history");
    await must("Field");
    await shot("08-pair-detail");

    await page.locator('input[maxlength="4000"]').fill("QA screenshot review: fields differ only in typo/contact");
    await page.locator('input[maxlength="120"]').fill("qa.reviewer");
    await shot("09-review-form-filled");

    const pairUrl = page.url();
    await page.getByRole("button", { name: "Confirm" }).click();
    await must("CONFIRMED");
    await page.waitForTimeout(800);
    await shot("10-pair-confirmed-with-history");

    await page.getByRole("button", { name: "Reject" }).click();
    await must("REJECTED");
    await page.waitForTimeout(800);
    await shot("11-pair-rejected-with-history");
    console.log(`pair reviewed at ${pairUrl}`);

    await page.goto(`${UI}/`);
    await must("Dashboard");
    await must("Total reviews");
    await page.waitForTimeout(800);
    await shot("12-dashboard-after-review");

  } else if (phase === "remaining") {
    await page.goto(`${API}/swagger-ui.html`);
    await must("Smart Duplicate Detection API", 30000);
    await page.waitForTimeout(1500);
    await shot("13-swagger-ui", true);

    await page.goto(`${API}/api/health`);
    await must("status");
    await shot("14-health-json");

    const unitLog = fs.readFileSync(path.join(ROOT, "docs/evidence/test-unit.log"), "utf8");
    const unitLines = unitLog.split("\n").filter((l) => /Tests run:|BUILD |Total time|Results:/.test(l));
    await darkTextShot("16-unit-test-summary", "backend: DB-independent unit/MVC slice suite", unitLines.join("\n"));

    const e2eLog = fs.readFileSync(path.join(ROOT, "docs/evidence/e2e-smoke.log"), "utf8");
    const e2eLines = e2eLog.split("\n").filter((l) => /^PASS|^FAIL|^=====|^PASS=|^RESULT:|Endpoint mappings/.test(l));
    await darkTextShot("17-e2e-smoke-pass-list", "scripts/e2e_smoke.sh — PASS list", e2eLines.join("\n"));
  } else {
    throw new Error(`Unknown phase: ${phase}`);
  }
  console.log(`DONE ${phase}: ${index} screenshots`);
} finally {
  await browser.close();
}
