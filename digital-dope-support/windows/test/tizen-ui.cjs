const { _electron, expect } = require('playwright/test');
const path = require('node:path');
const fs = require('node:fs');
const assert = require('node:assert/strict');
function fixture() {
  const root = 'projects/digital-dope-advisors-support/databases/(default)/documents/';
  const docs = new Map();
  docs.set('tickets/tv-test', { name: root + 'tickets/tv-test', fields: { customerUid: { stringValue: 'tv-user' }, title: { stringValue: 'TV-bedieningstest' }, status: { stringValue: 'open' } } });
  window.fetch = async (target, options = {}) => {
    const url = new URL(target);
    const body = options.body ? JSON.parse(options.body) : {};
    const reply = (data, status = 200) => new Response(JSON.stringify(data), { status, headers: { 'Content-Type': 'application/json' } });
    if (url.pathname.includes('signInWithPassword')) return reply({ idToken: 'test', refreshToken: 'test-refresh', localId: 'tv-user', email: 'tv@example.invalid', expiresIn: 3600 });
    if (url.pathname.endsWith(':runQuery')) {
      return reply(body.structuredQuery.from[0].collectionId === 'tickets' ? [{ document: docs.get('tickets/tv-test') }] : []);
    }
    if (url.pathname.endsWith(':commit')) {
      for (const write of body.writes) {
        if (write.update) {
          const key = write.update.name.split('/documents/')[1];
          const fields = { ...(write.updateMask ? docs.get(key)?.fields : {}), ...write.update.fields };
          for (const field of write.updateTransforms || []) fields[field.fieldPath] = { timestampValue: new Date().toISOString() };
          docs.set(key, { name: write.update.name, fields });
        }
      }
      return reply({});
    }
    const id = decodeURIComponent(url.pathname.split('/documents/')[1] || '');
    if (docs.has(id)) return reply(docs.get(id));
    if (id.endsWith('/messages')) return reply({ documents: [...docs].filter(([key]) => key.startsWith(id + '/')).map(([, d]) => d) });
    return reply({ error: { message: 'not found' } }, 404);
  };
}
(async () => {
  const app = await _electron.launch({ args: [path.join(__dirname, 'tizen-harness.cjs')] });
  try {
    const page = await app.firstWindow();
    const errors = [];
    page.on('pageerror', (error) => errors.push(error.message));
    await page.addInitScript(fixture);
    await page.reload();
    await expect(page.locator('#login-view')).toBeVisible();
    await expect(page.locator('#email')).toBeFocused();
    await page.keyboard.press('ArrowDown');
    await expect(page.locator('#password')).toBeFocused();
    await page.keyboard.press('ArrowDown');
    await expect(page.locator('#login-btn')).toBeFocused();
    const output = path.resolve(__dirname, '../../build/tizen-tests');
    fs.mkdirSync(output, { recursive: true });
    await page.screenshot({ path: path.join(output, 'tv-login.png') });
    await page.fill('#email', 'tv@example.invalid');
    await page.fill('#password', 'throwaway-test-value');
    await page.focus('#login-btn');
    await page.keyboard.press('Enter');
    await expect(page.locator('#list-view')).toBeVisible();
    await expect(page.locator('[data-ticket="tv-test"]')).toBeVisible();
    await page.focus('[data-ticket="tv-test"]');
    await page.keyboard.press('Enter');
    await expect(page.locator('#chat-view')).toBeVisible();
    await page.fill('#message-input', 'Bericht van de TV-test');
    await page.keyboard.press('Enter');
    await expect(page.locator('#messages')).toContainText('Bericht van de TV-test');
    await page.screenshot({ path: path.join(output, 'tv-chat.png') });
    await page.focus('#chat-close');
    await page.keyboard.press('Enter');
    await expect(page.locator('#modal')).toBeVisible();
    await expect(page.locator('#modal-cancel')).toBeFocused();
    await page.keyboard.press('ArrowRight');
    await expect(page.locator('#modal-ok')).toBeFocused();
    await page.keyboard.press('Tab');
    assert.ok(['modal-ok', 'modal-cancel'].includes(await page.evaluate(() => document.activeElement.id)));
    const back = () => page.evaluate(() => document.dispatchEvent(new KeyboardEvent('keydown', { keyCode: 10009, bubbles: true })));
    await back();
    await expect(page.locator('#modal')).toBeHidden();
    await expect(page.locator('#chat-close')).toBeFocused();
    await back();
    await expect(page.locator('#list-view')).toBeVisible();
    await page.focus('#logout-btn');
    await page.keyboard.press('Enter');
    await page.click('#modal-ok');
    await expect(page.locator('#modal-title')).toContainText('Nog één keer');
    await back();
    await expect(page.locator('#list-view')).toBeVisible();
    assert.deepEqual(errors, []);
    console.log('PASS Tizen: ArrowDown login, OK/Enter, chat sturen, dialog/D-pad/Tab, Back 10009, focusherstel, dubbele uitlogbevestiging; gesimuleerde Firebase, geen fysieke tv.');
  } finally { await app.close(); }
})().catch((error) => { console.error(error); process.exitCode = 1; });
