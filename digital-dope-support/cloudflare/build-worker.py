#!/usr/bin/env python3
import base64
import json
from pathlib import Path

ROOT = Path(__file__).resolve().parent.parent
SOURCE = ROOT / 'ios' / 'www'
OUT = ROOT / 'build' / 'cloudflare'
TYPES = {'.html': 'text/html; charset=utf-8', '.js': 'text/javascript; charset=utf-8',
         '.css': 'text/css; charset=utf-8', '.svg': 'image/svg+xml', '.png': 'image/png'}
assets = {}
for path in sorted(SOURCE.rglob('*')):
    if path.is_symlink():
        raise ValueError(f'Symlink is not allowed: {path}')
    if not path.is_file():
        continue
    relative = path.relative_to(SOURCE)
    if relative.parts[0] not in ('js', 'css', 'icons') and str(relative) not in ('index.html', 'icon.png'):
        raise ValueError(f'Unexpected web asset: {relative}')
    assets['/' + relative.as_posix()] = {'type': TYPES[path.suffix], 'data': base64.b64encode(path.read_bytes()).decode()}
gate = (ROOT / 'cloudflare' / 'pages-worker.mjs').read_text()
if gate.count('export default {') != 1:
    raise ValueError('Unexpected certificate gate module')
gate = gate.replace('export default {', 'const protection = {')
issuer = json.loads((ROOT / 'cloudflare' / 'wrangler.jsonc').read_text())['vars']['DDA_CLIENT_ISSUER_SKI']
runtime = '''
const assetBinding = {
  async fetch(request) {
    const path = new URL(request.url).pathname;
    const asset = Object.hasOwn(SITE, path === '/' ? '/index.html' : path) ? SITE[path === '/' ? '/index.html' : path] : null;
    if (!asset) return new Response('Niet gevonden.', { status: 404 });
    const data = Uint8Array.from(atob(asset.data), character => character.charCodeAt(0));
    return new Response(request.method === 'HEAD' ? null : data, {
      headers: { 'Content-Type': asset.type, 'Content-Length': String(data.length) }
    });
  }
};
export default {
  fetch(request) {
    return protection.fetch(request, { DDA_CLIENT_ISSUER_SKI: ISSUER, ASSETS: assetBinding });
  }
};
'''
OUT.mkdir(parents=True, exist_ok=True)
target = OUT / 'secure-worker.mjs'
target.write_text('const SITE = ' + json.dumps(assets, separators=(',', ':')) + ';\nconst ISSUER = ' + json.dumps(issuer) + ';\n' + gate + runtime)
print(json.dumps({'worker': str(target), 'assets': len(assets), 'bytes': target.stat().st_size}))
