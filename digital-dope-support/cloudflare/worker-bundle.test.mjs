import { test } from 'node:test';
import assert from 'node:assert/strict';
import { readFile } from 'node:fs/promises';
import worker from '../build/cloudflare/secure-worker.mjs';

const config = JSON.parse(await readFile(new URL('./wrangler.jsonc', import.meta.url), 'utf8'));
function request(path, authenticated = true, method = 'GET') {
  const result = new Request('https://help.digitaldopeadvisors.com' + path, { method });
  if (authenticated) Object.defineProperty(result, 'cf', { value: { tlsClientAuth: {
    certPresented: '1', certVerified: 'SUCCESS', certRevoked: '0', certIssuerSKI: config.vars.DDA_CLIENT_ISSUER_SKI
  } } });
  return result;
}

test('bundled assets are byte-for-byte equal and all require a certificate', async () => {
  for (const path of ['/index.html', '/js/app.js', '/css/app.css', '/icons/os-exe.svg', '/icon.png']) {
    assert.equal((await worker.fetch(request(path, false))).status, 403);
    const response = await worker.fetch(request(path));
    assert.equal(response.status, 200);
    assert.deepEqual(Buffer.from(await response.arrayBuffer()), await readFile(new URL('../ios/www' + path, import.meta.url)));
  }
});

test('bundle serves root and HEAD but no source, key or unknown files', async () => {
  assert.equal((await worker.fetch(request('/'))).status, 200);
  const head = await worker.fetch(request('/index.html', true, 'HEAD'));
  assert.equal(head.status, 200);
  assert.equal(await head.text(), '');
  for (const path of ['/secure-worker.mjs', '/.env', '/_worker.js', '/missing', '/__proto__']) {
    assert.equal((await worker.fetch(request(path))).status, 404);
  }
});
