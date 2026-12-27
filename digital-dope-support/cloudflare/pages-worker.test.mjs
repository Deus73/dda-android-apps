import { test } from 'node:test';
import assert from 'node:assert/strict';
import worker from './pages-worker.mjs';

const ski = 'A'.repeat(40);
const valid = { certPresented: '1', certVerified: 'SUCCESS', certRevoked: '0', certIssuerSKI: ski };
function request(host, cert = valid, path = '/', method = 'GET') {
  const req = new Request(`https://${host}${path}`, { method });
  Object.defineProperty(req, 'cf', { value: { tlsClientAuth: cert } });
  return req;
}
const env = {
  DDA_CLIENT_ISSUER_SKI: ski,
  ASSETS: { fetch: async () => new Response('testasset', { headers: { 'Content-Type': 'text/html' } }) }
};

test('both approved hosts return the same protected asset', async () => {
  for (const host of ['help.digitaldopeadvisors.com', 'help.sluus.nl']) {
    const response = await worker.fetch(request(host), env);
    assert.equal(response.status, 200);
    assert.equal(await response.text(), 'testasset');
    assert.equal(response.headers.get('Cache-Control'), 'no-store');
    assert.ok(response.headers.get('Content-Security-Policy').includes("frame-ancestors 'none'"));
  }
});
test('pages.dev and arbitrary hosts are denied even with a certificate', async () => {
  for (const host of ['ask-for-help-dda.pages.dev', 'preview.ask-for-help-dda.pages.dev', 'example.invalid']) {
    assert.equal((await worker.fetch(request(host), env)).status, 403);
  }
});
test('no issuer configured fails closed', async () => {
  assert.equal((await worker.fetch(request('help.sluus.nl'), { ...env, DDA_CLIENT_ISSUER_SKI: '' })).status, 503);
});
test('missing, invalid, revoked and wrong-issuer certificates are denied', async () => {
  for (const cert of [undefined, {}, { ...valid, certPresented: '0' }, { ...valid, certVerified: 'NONE' },
    { ...valid, certRevoked: '1' }, { ...valid, certRevoked: undefined }, { ...valid, certIssuerSKI: 'B'.repeat(40) }]) {
    const req = request('help.sluus.nl', cert === undefined ? null : cert);
    assert.equal((await worker.fetch(req, env)).status, 403);
  }
});
test('scripts and deployment metadata are protected too', async () => {
  for (const path of ['/js/firebase.js', '/deployment.json', '/icon.png']) {
    assert.equal((await worker.fetch(request('help.sluus.nl', null, path), env)).status, 403);
  }
});
test('client-supplied certificate headers do not grant access', async () => {
  const req = new Request('https://help.sluus.nl/', { headers: { 'Cf-Client-Cert-Verified': 'SUCCESS' } });
  assert.equal((await worker.fetch(req, env)).status, 403);
});

test('HTTP and unsupported methods never reach the asset binding', async () => {
  const never = { ...env, ASSETS: { fetch: async () => { throw new Error('unauthorized asset access'); } } };
  const insecure = new Request('http://help.digitaldopeadvisors.com/');
  Object.defineProperty(insecure, 'cf', { value: { tlsClientAuth: valid } });
  assert.equal((await worker.fetch(insecure, never)).status, 403);
  assert.equal((await worker.fetch(request('help.digitaldopeadvisors.com', valid, '/', 'POST'), never)).status, 405);
});

test('Worker deployment invokes authentication before every asset and disables public alternate URLs', async () => {
  const { readFile } = await import('node:fs/promises');
  const config = JSON.parse(await readFile(new URL('./wrangler.jsonc', import.meta.url), 'utf8'));
  assert.equal(config.assets.run_worker_first, true);
  assert.equal(config.assets.binding, 'ASSETS');
  assert.equal(config.workers_dev, false);
  assert.equal(config.preview_urls, false);
});
