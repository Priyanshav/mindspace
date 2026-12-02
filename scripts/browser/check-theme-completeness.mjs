import { createRequire } from 'node:module';
import fs from 'node:fs';
import path from 'node:path';

const require = createRequire(new URL('../../frontend/package.json', import.meta.url));
const { chromium } = require('playwright');

/*
 * Checks that every theme defines the whole palette.
 *
 * Sets data-theme directly rather than going through sign-in and the API,
 * because the thing under test is the CSS, not the plumbing that chooses it.
 * A theme block that is missing a variable produces an empty computed value,
 * which is what made the WARM_SAND bug invisible.
 */
/*
 * CHROMIUM_PATH is for sandboxes that have a system Chromium and cannot
 * download one. In CI, Playwright manages its own after
 * `npx playwright install chromium`, so this is unset.
 */
const browser = await chromium.launch({
  ...(process.env.CHROMIUM_PATH ? { executablePath: process.env.CHROMIUM_PATH } : {}),
  args: ['--no-sandbox', '--disable-dev-shm-usage'],
});
const context = await browser.newContext({ viewport: { width: 1100, height: 820 } });
const page = await context.newPage();
const BASE = process.env.APP_BASE_URL ?? 'http://localhost:5173';
await page.goto(`${BASE}/login`, { waitUntil: 'domcontentloaded' });
await page.fill('#signin-email', 'patient@mindspace.local');
await page.fill('#signin-password', 'PatientDemo!2026');
await page.click('button[type="submit"]');
await page.waitForTimeout(2500);
await page.goto(`${BASE}/app/mood`, { waitUntil: 'domcontentloaded' });
await page.waitForTimeout(1500);
await page.getByRole('button', { name: /Earlier/i }).click();
await page.waitForTimeout(1200);

/*
 * WHY THE THEME LIST IS READ OUT OF THE JAVA ENUM RATHER THAN WRITTEN HERE
 *
 * This used to be a hardcoded array of five names. Warm Sand was then added
 * as a sixth theme - to the enum, to the SQL constraint, to the TypeScript
 * union and to themes.css - and this file went on checking the same five and
 * went on printing "All five themes define every property they use". It
 * passed, and the single theme nobody had verified was the new one.
 *
 * That is the very bug this checker exists to catch: a theme present in one
 * list and absent from another. A checker holding its own copy of the list is
 * just one more place for the list to be wrong, and the worst one, because a
 * green check gets believed.
 *
 * So the names come from ThemePreference.java, which is what the backend
 * actually stores. LAVENDER_DUSK -> lavender-dusk is the same transformation
 * the frontend applies when it sets data-theme.
 */
const ENUM_FILE = path.join(
  import.meta.dirname,
  '../../backend/src/main/java/com/mindspace/users/ThemePreference.java',
);
if (!fs.existsSync(ENUM_FILE)) {
  console.error(`ERROR: ${ENUM_FILE} is missing, so the list of themes to check is unknown.`);
  console.error('Run this from a full checkout - it reads the backend enum on purpose.');
  process.exit(1);
}
/*
 * Matches an indented all-caps constant followed by a comma or the closing
 * semicolon. Anchored to the line start with at least two spaces of indent so
 * that constants inside javadoc examples, and the enum's own name, are not
 * picked up.
 */
const THEMES = [...fs.readFileSync(ENUM_FILE, 'utf8').matchAll(/^ {4}([A-Z][A-Z_]*)\s*(?:,|;|$)/gm)]
  .map((match) => match[1].toLowerCase().replaceAll('_', '-'));
if (THEMES.length === 0) {
  console.error('ERROR: parsed no theme names out of ThemePreference.java.');
  console.error('The enum format probably changed; fix the regex above rather than');
  console.error('pasting the list back in here.');
  process.exit(1);
}
console.log(`themes to check, from ThemePreference.java: ${THEMES.join(', ')}`);

// Every variable any stylesheet reads. Collected from the CSS itself so the
// list cannot fall behind.
const needed = await page.evaluate(() => {
  const names = new Set();
  for (const sheet of document.styleSheets) {
    let rules;
    try { rules = sheet.cssRules; } catch { continue; }
    for (const rule of rules) {
      if (!rule.style) continue;
      for (const match of rule.style.cssText.matchAll(/var\(\s*(--[\w-]+)/g)) {
        names.add(match[1]);
      }
    }
  }
  /*
   * Keep only the properties a stylesheet actually declares.
   *
   * Some properties are supplied per-element by a component through an
   * inline style - --this-mood on each mood button, and the two layout
   * numbers the mood chart hands to its own CSS. Those are element-scoped
   * by design, so they are correctly absent from :root and from every theme
   * block, and requiring them here reported all five themes as broken.
   *
   * "Used but declared nowhere at all" is a real bug, and it is caught
   * statically by scripts/check-css-variables.py, which can see the inline
   * styles in the components. This check has a narrower job: whatever the
   * palette declares, every theme must declare.
   */
  const declared = new Set();
  for (const sheet of document.styleSheets) {
    let rules;
    try { rules = sheet.cssRules; } catch { continue; }
    for (const rule of rules) {
      if (!rule.style) continue;
      for (const property of rule.style) {
        if (property.startsWith('--')) declared.add(property);
      }
    }
  }
  return [...names].filter((name) => declared.has(name));
});
console.log(`checking ${needed.length} custom properties per theme\n`);

const SHOTS_DIR = process.env.SHOTS_DIR ?? path.join(import.meta.dirname, '../../shots');
fs.mkdirSync(SHOTS_DIR, { recursive: true });

let anyFailure = false;
for (const theme of THEMES) {
  await page.evaluate((t) => document.documentElement.setAttribute('data-theme', t), theme);

  // Wait BEFORE reading. Setting the attribute and reading
  // getComputedStyle(document.body) in the same task returned the previous
  // theme's colours - the root's custom properties had updated but body's
  // resolved background had not yet been recalculated. That made the output
  // lag one theme behind and looked exactly like a real bug.
  await page.waitForTimeout(500);

  const result = await page.evaluate(({ needed }) => {
    const cs = getComputedStyle(document.documentElement);
    const empty = needed.filter((name) => cs.getPropertyValue(name).trim() === '');
    const body = getComputedStyle(document.body);
    return { empty, bg: body.backgroundColor, text: body.color };
  }, { needed });

  await page.screenshot({ path: path.join(SHOTS_DIR, `theme-${theme}.png`), fullPage: false });

  const gap = await page.evaluate(() => {
    const el = document.querySelector('.mood-graph__column--missed .mood-graph__empty');
    if (!el) return 'NO GAP ELEMENT';
    const cs = getComputedStyle(el);
    return `${cs.borderTopStyle} ${cs.borderTopColor}`;
  });

  const status = result.empty.length === 0 ? 'ok' : 'MISSING';
  if (result.empty.length) anyFailure = true;
  console.log(`[${status}] ${theme.padEnd(14)} bg=${result.bg.padEnd(22)} text=${result.text.padEnd(20)} gap=${gap}`);
  if (result.empty.length) console.log(`         undefined here: ${result.empty.join(', ')}`);
}

console.log(anyFailure
  ? '\nFAIL: at least one theme is incomplete.'
  : `\nAll ${THEMES.length} themes define every property they use.`);
await page.close(); await context.close(); await browser.close();
process.exit(anyFailure ? 1 : 0);
