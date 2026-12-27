const fs = require('node:fs');
const path = require('node:path');
const os = require('node:os');
const { execFileSync } = require('node:child_process');
const crypto = require('node:crypto');

const home = os.homedir();
const repo = 'Deus73/digital-dope-support-downloads';
const database = 'projects/digital-dope-advisors-support/databases/(default)';
const base = `https://firestore.googleapis.com/v1/${database}/documents`;
const definitions = [
  { key: 'customer', id: 'ask-help-dda', title: 'ASK HELP DDA', prefix: 'v', asset: 'ASK-HELP-DDA', package: 'com.digitaldope.support', kind: 'apk',
    description: 'Klant-app voor Android-telefoons, tablets en Android TV. Download de APK en open het bestand om te installeren of bij te werken.' },
  { key: 'staff', id: 'dda-support', title: 'DDA SUPPORT', prefix: 'staff-v', asset: 'DDA-SUPPORT', package: 'com.digitaldope.support.staff', kind: 'apk',
    description: 'Medewerker-app voor Android. Een supportaccount is nodig om in te loggen. Download de APK en open het bestand om te installeren of bij te werken.' },
  { key: 'tv', id: 'dda-tv-receiver', title: 'DDA TV Receiver', prefix: 'tv-v', asset: 'DDA-TV-RECEIVER', package: 'com.digitaldope.support.tv', kind: 'apk_tv',
    description: 'Ontvangst- en afstandsbedieningsapp voor Android TV. Koppel met de DDA-app (zelfde netwerk, zelfde DDA-gebruiker) om apps/APK’s te sturen en de TV te bedienen. Schakel de toegankelijkheidsservice in voor systeem-brede bediening (waar ondersteund).' },
  { key: 'askForMeLite', id: 'ask-for-me-lite', title: 'Mecum Lite', prefix: 'ask-for-me-lite-v', asset: 'ASK-FOR-ME-LITE', package: 'com.digitaldope.support.askformelite', kind: 'apk',
    description: 'Lichte 1-op-1 chatapp. Berichten zijn end-to-end versleuteld.' },
  { key: 'supportLite', id: 'support-lite', title: 'SUPPORT LITE', prefix: 'support-lite-v', asset: 'SUPPORT-LITE', package: 'com.digitaldope.support.supportlite', kind: 'apk',
    description: 'Lichte support-chatapp. Log in met een supportaccount voor de beveiligde 1-op-1 lite chat.' },
  { key: 'loanerAdmin', id: 'dda-loaner-admin', title: 'DDA Loaner Admin', prefix: 'loaner-admin-v', asset: 'DDA-LOANER-ADMIN', package: 'com.digitaldope.support.loaneradmin', kind: 'apk',
    description: 'Support-admin app voor leentoestellen: inventaris, vergrendelen/ontgrendelen, locatie, alarm, foto/video en remote acties.' },
];

function version(tag, prefix) {
  if (!tag.startsWith(prefix)) return null;
  const value = tag.slice(prefix.length);
  return /^\d+\.\d+\.\d+$/.test(value) ? value : null;
}

async function main() {
  const cache = path.join(home, '.npm/_npx');
  const authPath = fs.readdirSync(cache).map(dir => path.join(cache, dir, 'node_modules/firebase-tools/lib/auth.js'))
    .find(file => fs.existsSync(file));
  if (!authPath) throw new Error('Firebase CLI ontbreekt. Installeer firebase-tools en log in.');
  const settings = JSON.parse(fs.readFileSync(path.join(home, '.config/configstore/firebase-tools.json'), 'utf8'));
  const token = (await require(authPath).getAccessToken(settings.tokens.refresh_token, settings.loginScopes || [])).access_token;
  async function request(suffix, body) {
    const response = await fetch(base + suffix, {
      method: body ? 'POST' : 'GET',
      headers: { Authorization: `Bearer ${token}`, 'Content-Type': 'application/json' },
      body: body ? JSON.stringify(body) : undefined,
      signal: AbortSignal.timeout(60000),
    });
    if (response.status === 404 && !body) return { fields: {} };
    if (!response.ok) throw new Error(`Firestore HTTP ${response.status}`);
    return response.json();
  }
  const releases = execFileSync('gh', ['api', '--paginate', `repos/${repo}/releases?per_page=100`, '--jq', '.[] | @json'],
    { encoding: 'utf8', timeout: 60000, maxBuffer: 50*1024*1024 }).trim().split('\n').filter(Boolean).map(line => JSON.parse(line))
    .filter(r => !r.draft && !r.prerelease);
  const config = await request('/appConfig/updates');
  const writes = [];
  const updateFields = {};
  const buildTools = path.join(home, 'Android/Sdk/build-tools');
  const aapt = fs.readdirSync(buildTools).sort((a, b) => b.localeCompare(a, undefined, { numeric: true }))
    .map(dir => path.join(buildTools, dir, 'aapt2')).find(file => fs.existsSync(file));
  for (const app of definitions) {
    const candidates = releases.filter(r => version(r.tag_name, app.prefix))
      .sort((a, b) => version(b.tag_name, app.prefix).localeCompare(version(a.tag_name, app.prefix), undefined, { numeric: true }));
    const release = candidates[0];
    if (!release) throw new Error(`Geen stabiele release voor ${app.title}`);
    const name = version(release.tag_name, app.prefix);
    const asset = release.assets.find(a => a.name === `${app.asset}-${name}.apk` && a.state === 'uploaded');
    if (!asset) throw new Error(`APK ontbreekt voor ${app.title} ${name}`);
    const url = asset.browser_download_url;
    const variants = {};
    for (const abi of ['arm64-v8a', 'armeabi-v7a', 'x86_64']) {
      const variant = release.assets.find(a => a.name === `${app.asset}-${name}-${abi}.apk` && a.state === 'uploaded');
      if (variant) variants[abi] = { stringValue: variant.browser_download_url };
    }
    const catalog = await request(`/appCatalog/${app.id}`);
    const fields = Object.fromEntries(Object.entries({ title: `${app.title} ${name}`, description: app.description, kind: app.kind || 'apk', url,
      updatedBy: 'release-sync' }).map(([key, value]) => [key, { stringValue: value }]));
    const catalogChanged = Object.entries(fields).some(([key, value]) => catalog.fields?.[key]?.stringValue !== value.stringValue) ||
      !catalog.fields?.iconBase64?.stringValue || catalog.fields?.packageName?.stringValue !== app.package ||
      catalog.fields?.sizeBytes?.integerValue !== String(asset.size) || !catalog.fields?.versionCode?.integerValue;
    const configChanged = config.fields?.[`${app.key}VersionName`]?.stringValue !== name ||
      config.fields?.[`${app.key}ApkUrl`]?.stringValue !== url || !config.fields?.[`${app.key}VersionCode`]?.integerValue ||
      JSON.stringify(config.fields?.[`${app.key}ApkVariants`]?.mapValue?.fields || {}) !== JSON.stringify(variants);
    if (!catalogChanged && !configChanged) {
      console.log(`${app.title} ${name}: actueel`);
      continue;
    }
    if (!aapt) throw new Error('aapt2 ontbreekt; installeer Android SDK build-tools.');
    const dir = fs.mkdtempSync('/tmp/opencode/release-sync-');
    let code;
    try {
      execFileSync('gh', ['release', 'download', release.tag_name, '--repo', repo, '--pattern', asset.name, '--dir', dir], { timeout: 240000, maxBuffer: 50*1024*1024 });
      const apk = path.join(dir, asset.name);
      if (fs.statSync(apk).size !== asset.size) throw new Error('APK-grootte komt niet overeen');
      const apkSha256 = crypto.createHash('sha256').update(fs.readFileSync(apk)).digest('hex');
      if (asset.digest?.startsWith('sha256:') && `sha256:${apkSha256}` !== asset.digest) throw new Error('APK-controlesom komt niet overeen');
      const badging = execFileSync(aapt, ['dump', 'badging', apk], { encoding: 'utf8', timeout: 30000, maxBuffer: 50*1024*1024 });
      const metadata = /package: name='([^']+)' versionCode='(\d+)' versionName='([^']+)'/.exec(badging);
      if (!metadata || metadata[1] !== app.package || metadata[3] !== name) throw new Error('APK-versie of pakketnaam klopt niet');
      code = metadata[2];
      if (Number(code) < Number(config.fields?.[`${app.key}VersionCode`]?.integerValue || 0)) throw new Error('Versiecode zou dalen');
      const iconEntries = [...badging.matchAll(/application-icon-(\d+):'([^']+\.(png|webp))'/g)]
        .sort((a, b) => Number(b[1]) - Number(a[1]))
        .map(m => m[2]);
      const fallbackEntries = ['res/mipmap-xxxhdpi-v4/ic_launcher.png','res/mipmap-xxhdpi-v4/ic_launcher.png','res/mipmap-xhdpi-v4/ic_launcher.png','res/mipmap-hdpi-v4/ic_launcher.png','res/mipmap-mdpi-v4/ic_launcher.png','res/mipmap-xxxhdpi/ic_launcher.png','res/mipmap-xxhdpi/ic_launcher.png'];
      for (const e of fallbackEntries) if (!iconEntries.includes(e)) iconEntries.push(e);
      let icon;
      for (const entry of iconEntries) {
        try {
          const bytes = execFileSync('unzip', ['-p', apk, entry], { timeout: 30000 });
          if (bytes && bytes.length > 0 && bytes.length <= 45000) { icon = bytes.toString('base64'); break; }
        } catch {}
      }
      if (!icon) {
        try {
          const listing = execFileSync('unzip', ['-l', apk], { encoding: 'utf8', timeout: 30000, maxBuffer: 50*1024*1024 });
          const pngs = [...listing.matchAll(/\s+(\d+)\s+\S+\s+\S+\s+(res\/[^\s]+\.png)/g)]
            .map(m => ({ size: Number(m[1]), path: m[2] }))
            .filter(x => x.size > 500 && x.size <= 45000)
            .sort((a,b) => b.size - a.size);
          for (const cand of pngs) {
            try {
              const bytes = execFileSync('unzip', ['-p', apk, cand.path], { timeout: 30000 });
              if (bytes.length > 500 && bytes.length <= 45000) { icon = bytes.toString('base64'); break; }
            } catch {}
          }
        } catch {}
      }
      if (icon) {
        fields.iconBase64 = { stringValue: icon };
      } else if (catalog.fields?.iconBase64?.stringValue) {
        console.warn(`${app.title}: geen passend APK-icoon gevonden, bestaand icoon behouden`);
      } else {
        console.warn(`${app.title}: geen passend APK-icoon gevonden, catalogus zonder nieuw icoon`);
      }
      fields.packageName = { stringValue: app.package };
      fields.sizeBytes = { integerValue: String(asset.size) };
      fields.versionCode = { integerValue: code };
      fields.sha256 = { stringValue: apkSha256 };
    } finally { fs.rmSync(dir, { recursive: true, force: true }); }
    writes.push({ update: { name: `${database}/documents/appCatalog/${app.id}`, fields },
      updateMask: { fieldPaths: Object.keys(fields) },
      updateTransforms: [{ fieldPath: 'updatedAt', setToServerValue: 'REQUEST_TIME' }] });
    updateFields[`${app.key}VersionName`] = { stringValue: name };
    updateFields[`${app.key}VersionCode`] = { integerValue: code };
    updateFields[`${app.key}ApkUrl`] = { stringValue: url };
    updateFields[`${app.key}ApkVariants`] = { mapValue: { fields: variants } };
    console.log(`${app.title} ${name}: gecontroleerd, klaar voor synchronisatie`);
  }
  if (writes.length) {
    writes.push({ update: { name: `${database}/documents/appConfig/updates`, fields: updateFields },
      updateMask: { fieldPaths: Object.keys(updateFields) } });
    await request(':commit', { writes });
    for (const app of definitions) {
      const saved = await request(`/appCatalog/${app.id}`);
      const update = updateFields[`${app.key}ApkUrl`];
      if (update && saved.fields?.url?.stringValue !== update.stringValue) throw new Error('Teruglezen van catalogus mislukt');
    }
    console.log('Apps-menu en updateverwijzingen bijgewerkt.');
  }
}

main().catch(error => {
  // Never include raw authentication responses or tokens in the service log.
  console.error('Synchronisatie mislukt:', error.message?.replace(/Bearer\s+\S+/g, 'Bearer [redacted]'));
  process.exitCode = 1;
});
