import { createRequire } from 'node:module';
import { mkdirSync } from 'node:fs';
import { fileURLToPath } from 'node:url';

const require = createRequire(new URL('../../frontend/package.json', import.meta.url));
const { chromium } = require('playwright');

// Written next to the repository rather than an absolute sandbox path, so
// the same script runs locally and on a CI runner. Gitignored.
const OUT = process.env.SHOTS_DIR ?? fileURLToPath(new URL('../../shots/', import.meta.url));
// Must be localhost, not 127.0.0.1: a browser treats those as different
// origins, and the backend's dev CORS allowlist names localhost.
const BASE = process.env.APP_BASE_URL ?? 'http://localhost:5173';

mkdirSync(OUT, { recursive: true });

/*
 * Playwright normally downloads and manages its own Chromium, which is what
 * happens in CI after `npx playwright install chromium`. Some sandboxes have a
 * system Chromium instead and no way to download one, so CHROMIUM_PATH lets
 * you point at it. Unset is the normal case.
 */
const browser = await chromium.launch({
  ...(process.env.CHROMIUM_PATH ? { executablePath: process.env.CHROMIUM_PATH } : {}),
  /*
   * --no-sandbox is required inside a container, where Chromium's own sandbox
   * cannot acquire the kernel privileges it wants. It is safe HERE because
   * this browser only ever visits our own dev server; do not copy this flag
   * into anything that opens untrusted pages.
   *
   * --disable-dev-shm-usage because containers get a 64 MB /dev/shm by
   * default, and Chromium crashes when it runs out - which presents as the
   * browser closing mid-run with no error.
   */
  args: ['--no-sandbox', '--disable-dev-shm-usage'],
});

const problems = [];

/**
 * `expectTheme` is the data-theme value this account's seeded settings should
 * produce after sign-in. It is checked because the theme is applied from the
 * API response on sign-in, and getting that wrong is silent: the page renders
 * perfectly, just in somebody else's palette. A stale localStorage value from
 * a previous session is the obvious way for it to break, and the browser here
 * is a long-lived one that keeps localStorage between runs.
 */
async function session(label, email, password, pages, expectTheme) {
  const context = await browser.newContext({ viewport: { width: 1280, height: 900 } });
  const page = await context.newPage();

  page.on('console', (m) => { if (m.type() === 'error') problems.push(`[${label}] console: ${m.text()}`); });
  page.on('pageerror', (e) => problems.push(`[${label}] pageerror: ${e.message}`));
  page.on('response', (r) => {
    if (r.status() >= 400 && r.url().includes('/api/')) {
      problems.push(`[${label}] HTTP ${r.status()} ${r.url().replace(BASE, '')}`);
    }
  });

  if (email) {
    await page.goto(`${BASE}/login`, { waitUntil: 'domcontentloaded' });
    await page.fill('#signin-email', email);
    await page.fill('#signin-password', password);
    await page.click('button[type="submit"]');
    await page.waitForTimeout(2500);
    console.log(`${label} signed in -> ${page.url()}`);
    if (page.url().includes('/login')) {
      problems.push(`[${label}] SIGN IN FAILED, still on /login`);
      const text = await page.locator('body').innerText();
      console.log('  page said:', text.slice(0, 300).replace(/\n+/g, ' | '));
    }

    if (expectTheme) {
      const applied = await page.getAttribute('html', 'data-theme');
      if (applied !== expectTheme) {
        problems.push(
          `[${label}] the account's saved theme did not apply: `
          + `expected data-theme="${expectTheme}", got "${applied}"`);
      } else {
        console.log(`  theme from the server applied: ${applied}`);
      }
    }
  }

  for (const [name, path] of pages) {
    await page.goto(`${BASE}${path}`, { waitUntil: 'domcontentloaded' });
    await page.waitForTimeout(2200);
    await page.screenshot({ path: `${OUT}/${name}.png`, fullPage: true });
    const heading = await page.locator('h1').first().innerText().catch(() => '(no h1)');
    console.log(`  ${name.padEnd(28)} ${path.padEnd(26)} h1="${heading.replace(/\n/g, ' ')}"`);
  }

  await page.close();
  await context.close();
}

// Public pages, no sign-in.
await session('public', null, null, [
  ['01-landing', '/'],
  ['02-pricing', '/pricing'],
  ['03-support', '/support'],
  ['04-signin', '/login'],
  ['05-signup', '/signup'],
]);

await session('patient', 'patient@mindspace.local', 'PatientDemo!2026', [
  ['10-mood', '/app/mood'],
  ['11-feed', '/app/feed'],
  ['12-exercises', '/app/exercises'],
  ['13-library', '/app/library'],
  ['14-psychiatrists', '/app/psychiatrists'],
  ['15-appointments', '/app/appointments'],
  ['16-assistant', '/app/assistant'],
  ['17-settings', '/app/settings'],
  ['18-billing', '/app/billing'],
  ['19-notifications', '/app/notifications'],
], 'light');

await session('doctor', 'doctor@mindspace.local', 'DoctorDemo!2026', [
  ['20-diary', '/practice/diary'],
  ['21-availability', '/practice/availability'],
  ['22-practitioner-profile', '/practice/profile'],
], 'warm-sand');

await session('moderator', 'moderator@mindspace.local', 'ModeratorDemo!2026', [
  ['30-moderation', '/staff/moderation'],
  ['31-safety', '/staff/safety'],
  ['32-content-review', '/staff/content'],
], 'dark');

await session('admin', 'admin@mindspace.local', 'AdminDemo!2026', [
  ['40-applications', '/staff/applications'],
], 'high-contrast');


/*
 * Every theme, driven through the header control a user actually clicks.
 *
 * This is deliberately not "set localStorage and reload". Doing it through
 * the UI is what makes it a test of the switcher as well as the palettes: it
 * catches a menu that does not open, an option that does not fire, and a
 * theme name in the picker that the CSS has no block for - which is exactly
 * the bug that made the accessibility theme unusable earlier in this build.
 *
 * The assertion is on <html data-theme>, read in a later task than the click,
 * because reading it in the same task returns the previous value. That
 * measurement artefact cost real time earlier and is worth the comment.
 */
async function themeSweep(email, password, path, themes) {
  const context = await browser.newContext({ viewport: { width: 1280, height: 900 } });
  const page = await context.newPage();
  page.on('console', (m) => { if (m.type() === 'error') problems.push(`[themes] console: ${m.text()}`); });
  page.on('pageerror', (e) => problems.push(`[themes] pageerror: ${e.message}`));

  await page.goto(`${BASE}/login`, { waitUntil: 'domcontentloaded' });
  await page.fill('#signin-email', email);
  await page.fill('#signin-password', password);
  await page.click('button[type="submit"]');
  await page.waitForTimeout(2500);

  await page.goto(`${BASE}${path}`, { waitUntil: 'domcontentloaded' });
  await page.waitForTimeout(1500);

  for (const [label, attribute] of themes) {
    await page.click('.theme-switcher__trigger');
    await page.waitForTimeout(400);

    const option = page.locator('.theme-switcher__option', { hasText: label }).first();
    if ((await option.count()) === 0) {
      problems.push(`[themes] no option named "${label}" in the switcher`);
      await page.keyboard.press('Escape');
      continue;
    }
    await option.click();
    await page.waitForTimeout(700);

    const applied = await page.getAttribute('html', 'data-theme');
    if (applied !== attribute) {
      problems.push(`[themes] clicking "${label}" set data-theme="${applied}", expected "${attribute}"`);
    }

    // Prove the palette actually resolves. An unknown theme leaves every
    // custom property empty, and the resulting page looks close enough to the
    // light theme to pass a glance - so check the computed values, not the
    // attribute we just set.
    const palette = await page.evaluate(() => {
      const style = getComputedStyle(document.documentElement);
      const read = (name) => style.getPropertyValue(name).trim();
      return {
        bg: read('--bg'),
        surface: read('--surface'),
        text: read('--text'),
        accent: read('--accent'),
      };
    });
    const empty = Object.entries(palette).filter(([, value]) => value === '');
    if (empty.length > 0) {
      problems.push(
        `[themes] ${attribute} leaves ${empty.map(([k]) => k).join(', ')} unset `
        + `- this theme has no CSS block`);
    }

    await page.screenshot({ path: `${OUT}/50-theme-${attribute}.png`, fullPage: false });
    console.log(`  ${label.padEnd(16)} data-theme=${String(applied).padEnd(14)} `
      + `bg=${palette.bg.padEnd(8)} accent=${palette.accent}`);
  }

  await page.close();
  await context.close();
}

console.log('\n--- every theme, through the header switcher ---');
await themeSweep('patient@mindspace.local', 'PatientDemo!2026', '/app/mood', [
  ['Light', 'light'],
  ['Dark', 'dark'],
  ['Teal calm', 'teal-calm'],
  ['Lavender dusk', 'lavender-dusk'],
  ['Warm sand', 'warm-sand'],
  ['High contrast', 'high-contrast'],
]);

console.log('\n--- problems ---');
const unique = [...new Set(problems)];
if (unique.length === 0) console.log('none');
for (const p of unique) console.log(p);

await browser.close();
process.exit(0);
