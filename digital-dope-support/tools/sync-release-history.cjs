const fs = require('node:fs');
const path = require('node:path');
const os = require('node:os');
const { execFileSync } = require('node:child_process');

async function main() {
  const home = os.homedir();
  const repo = 'Deus73/digital-dope-support-downloads';
  const database = 'projects/digital-dope-advisors-support/databases/(default)';
  const cache = path.join(home, '.npm/_npx');
  const authPath = fs.readdirSync(cache).map(dir => path.join(cache, dir, 'node_modules/firebase-tools/lib/auth.js'))
    .find(file => fs.existsSync(file));
  if (!authPath) throw new Error('Firebase CLI ontbreekt');
  const settings = JSON.parse(fs.readFileSync(path.join(home, '.config/configstore/firebase-tools.json'), 'utf8'));
  const token = (await require(authPath).getAccessToken(settings.tokens.refresh_token, settings.loginScopes || [])).access_token;
  const releases = execFileSync('gh', ['api', '--paginate', `repos/${repo}/releases?per_page=100`, '--jq', '.[] | @json'],
    { encoding: 'utf8', timeout: 60000 }).trim().split('\n').filter(Boolean).map(JSON.parse).filter(r => !r.draft && !r.prerelease);
  const writes = [];
  const newest = {};
  for (const release of releases) {
    const m = /^(staff-)?v(\d+\.\d+\.\d+)$/.exec(release.tag_name);
    if (!m) continue;
    const key = m[1] || 'customer-';
    if (!newest[key] || m[2].localeCompare(newest[key], undefined, { numeric: true }) > 0) newest[key] = m[2];
  }
  for (const release of releases) {
    const match = /^(staff-|tizen-|windows-|linux-)?v(\d+\.\d+\.\d+)$/.exec(release.tag_name);
    if (!match) continue;
    const platform = match[1] || 'customer-';
    const version = match[2];
    const expected = platform === 'tizen-' ? 'wgt' : platform === 'windows-' ? 'exe' : platform === 'linux-' ? 'deb' : 'apk';
    if (expected === 'apk' && newest[platform] === version) continue;
    const assets = release.assets.filter(a => a.state === 'uploaded' && a.name.endsWith('.' + expected));
    const universal = assets.find(a => !/(arm64-v8a|armeabi-v7a|x86_64)\./.test(a.name));
    if (!universal) continue;
    const app = platform === 'staff-' ? 'DDA SUPPORT' : 'ASK FOR HELP';
    const title = `${app} ${version}` + (platform === 'tizen-' ? ' TV' : '');
    const fields = {
      title: { stringValue: title },
      description: { stringValue: 'Versiearchief. Oudere versies kunnen functies of oplossingen missen. Android staat een downgrade meestal niet toe. Kies bij voorkeur de nieuwste versie. ' +
        (expected === 'wgt' ? 'Dit Tizen-pakket is niet ondertekend; installatie op een retail-TV vereist een passend Samsung-certificaat.' : '') },
      kind: { stringValue: expected }, url: { stringValue: universal.browser_download_url },
      sizeBytes: { integerValue: String(universal.size) }, updatedBy: { stringValue: 'release-history-sync' },
    };
    if (expected === 'apk') fields.packageName = { stringValue: platform === 'staff-' ? 'com.digitaldope.support.staff' : 'com.digitaldope.support' };
    writes.push({ update: { name: `${database}/documents/appCatalog/release-${platform}${version.replaceAll('.', '-')}`, fields },
      updateTransforms: [{ fieldPath: 'updatedAt', setToServerValue: 'REQUEST_TIME' }] });
  }
  if (!writes.length) throw new Error('Geen versies gevonden');
  const response = await fetch(`https://firestore.googleapis.com/v1/${database}/documents:commit`, {
    method: 'POST', headers: { Authorization: `Bearer ${token}`, 'Content-Type': 'application/json' }, body: JSON.stringify({ writes }),
    signal: AbortSignal.timeout(60000),
  });
  if (!response.ok) throw new Error(`Firestore HTTP ${response.status}`);
  console.log(`${writes.length} gepubliceerde versies toegevoegd aan de appstore; bestaande handmatige vermeldingen zijn behouden.`);
}

main().catch(error => { console.error('Versiearchief synchroniseren mislukt:', error.message); process.exitCode = 1; });
