#!/usr/bin/env python3
import hashlib
import json
from pathlib import Path
import shutil
import zipfile

ROOT = Path(__file__).resolve().parent.parent
OUT = ROOT / 'build' / 'cloudflare'
SITE = OUT / 'site'
SITE.mkdir(parents=True, exist_ok=True)
source = ROOT / 'ios' / 'www'
expected = set()
for path in sorted(source.rglob('*')):
    if path.is_symlink():
        raise ValueError(f'Symlink is not allowed: {path}')
    if path.is_file():
        relative = path.relative_to(source)
        if relative.parts[0] not in ('js', 'css', 'icons') and str(relative) not in ('index.html', 'icon.png'):
            raise ValueError(f'Unexpected web asset: {relative}')
        expected.add(relative)
        destination = SITE / relative
        destination.parent.mkdir(parents=True, exist_ok=True)
        shutil.copyfile(path, destination)
shutil.copyfile(ROOT / 'cloudflare' / 'pages-worker.mjs', SITE / '_worker.js')
(SITE / '_routes.json').write_text(json.dumps({'version': 1, 'include': ['/*'], 'exclude': []}) + '\n')
shutil.copyfile(ROOT / 'cloudflare' / 'assets.ignore', SITE / '.assetsignore')
expected.update([Path('_worker.js'), Path('_routes.json'), Path('deployment.json'), Path('.assetsignore')])
for path in SITE.rglob('*'):
    if path.is_file() and path.relative_to(SITE) not in expected:
        raise ValueError(f'Stale deployment asset; use a fresh output directory: {path}')
hashes = {str(p.relative_to(SITE)): hashlib.sha256(p.read_bytes()).hexdigest()
          for p in sorted(SITE.rglob('*')) if p.is_file() and p.name != 'deployment.json'}
release = hashlib.sha256(json.dumps(hashes, sort_keys=True).encode()).hexdigest()
(SITE / 'deployment.json').write_text(json.dumps({'release': release, 'files': hashes}, indent=2) + '\n')
archive = OUT / 'ASK-FOR-HELP-webapp.zip'
with zipfile.ZipFile(archive, 'w', zipfile.ZIP_DEFLATED) as z:
    for path in sorted(SITE.rglob('*')):
        if path.is_file():
            z.write(path, path.relative_to(SITE))
print(json.dumps({'archive': str(archive), 'release': release, 'bytes': archive.stat().st_size}))
