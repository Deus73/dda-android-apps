#!/usr/bin/env bash
set -euo pipefail

# Hourly automated publish for ASK FOR HELP (klant), DDA SUPPORT (staff), DDA TV Receiver.
# Bumps patch version + versionCode, builds release APKs, creates GitHub releases,
# updates ask-for-help-dda download page/versions.json, pushes it, and syncs Firestore.
# Requires: gh (authenticated), Android SDK/build-tools, node+npm cache with firebase-tools,
# firebase-tools login tokens (~/.config/configstore/firebase-tools.json), debug keystore.

ROOT="/home/godlike/Documents/digital-dope-support"
SITE="/home/godlike/Documents/ask-for-help-dda"
DL_REPO="Deus73/digital-dope-support-downloads"
NODE="/home/godlike/.nvm/versions/node/v24.15.0/bin/node"
LOGDIR="$ROOT/.publish-logs"
LOCK="/tmp/dda-hourly-publish.lock"
DATE="$(date +%F)"
TS="$(date '+%Y-%m-%d %H:%M:%S %z')"

mkdir -p "$LOGDIR"
exec 9>"$LOCK"
if ! flock -n 9; then
  echo "[$TS] another publish run is active; skipping" >&2
  exit 0
fi

log() { echo "[$(date '+%Y-%m-%d %H:%M:%S')] $*"; }

cd "$ROOT"

bump_gradle() {
  local file="$1"
  python3 - "$file" <<'PY'
import re, sys, pathlib
p = pathlib.Path(sys.argv[1])
s = p.read_text()
m_code = re.search(r'versionCode\s*=\s*(\d+)', s)
m_name = re.search(r'versionName\s*=\s*"(\d+)\.(\d+)\.(\d+)"', s)
if not m_code or not m_name:
    raise SystemExit(f'cannot parse versions in {p}')
code = int(m_code.group(1)) + 1
maj, minr, pat = map(int, m_name.group(1,2,3))
pat += 1
name = f'{maj}.{minr}.{pat}'
s = re.sub(r'(versionCode\s*=\s*)\d+', r'\g<1>'+str(code), s, count=1)
s = re.sub(r'(versionName\s*=\s*")\d+\.\d+\.\d+(")', r'\g<1>'+name+r'\2', s, count=1)
p.write_text(s)
print(f'{name} {code}')
PY
}

log "bumping versions"
read -r APP_VER APP_CODE < <(bump_gradle app/build.gradle.kts)
read -r STAFF_VER STAFF_CODE < <(bump_gradle staff/build.gradle.kts)
read -r TV_VER TV_CODE < <(bump_gradle tv/build.gradle.kts)
read -r AFM_VER AFM_CODE < <(bump_gradle askformelite/build.gradle.kts)
read -r SL_VER SL_CODE < <(bump_gradle supportlite/build.gradle.kts)
log "versions: app=$APP_VER/$APP_CODE staff=$STAFF_VER/$STAFF_CODE tv=$TV_VER/$TV_CODE askformelite=$AFM_VER/$AFM_CODE supportlite=$SL_VER/$SL_CODE"

log "building release APKs"
./gradlew :app:assembleRelease :staff:assembleRelease :tv:assembleRelease :askformelite:assembleRelease :supportlite:assembleRelease -x :app:lintVitalRelease -x :app:lintVitalAnalyzeRelease -x :staff:lintVitalRelease -x :staff:lintVitalAnalyzeRelease -x :tv:lintVitalRelease -x :tv:lintVitalAnalyzeRelease -x :askformelite:lintVitalRelease -x :askformelite:lintVitalAnalyzeRelease -x :supportlite:lintVitalRelease -x :supportlite:lintVitalAnalyzeRelease --console=plain

STAGE="/tmp/dda-publish-${DATE}-$$"
mkdir -p "$STAGE"

copy_apks() {
  local module="$1" asset="$2" ver="$3"
  local out="$ROOT/$module/build/outputs/apk/release"
  # prefer universal + abi splits if present
  local uni
  uni=$(find "$out" -name '*universal*.apk' | head -1 || true)
  if [ -n "$uni" ]; then cp "$uni" "$STAGE/${asset}-${ver}.apk"; fi
  for abi in arm64-v8a armeabi-v7a; do
    local f
    f=$(find "$out" -name "*${abi}*.apk" | head -1 || true)
    if [ -n "$f" ]; then cp "$f" "$STAGE/${asset}-${ver}-${abi}.apk"; fi
  done
  # fallback: single apk
  if ! ls "$STAGE/${asset}-${ver}"* >/dev/null 2>&1; then
    local any
    any=$(find "$out" -name '*.apk' | head -1)
    cp "$any" "$STAGE/${asset}-${ver}.apk"
  fi
}
copy_apks app ASK-HELP-DDA "$APP_VER"
copy_apks staff DDA-SUPPORT "$STAFF_VER"
copy_apks tv DDA-TV-RECEIVER "$TV_VER"
copy_apks askformelite ASK-FOR-ME-LITE "$AFM_VER"
copy_apks supportlite SUPPORT-LITE "$SL_VER"

log "creating GitHub releases"
gh release create "v$APP_VER" "$STAGE"/ASK-HELP-DDA-"$APP_VER"* --repo "$DL_REPO" --title "ASK FOR HELP $APP_VER" --notes "ASK FOR HELP $APP_VER (klant, build $APP_CODE, automatische publicatie $TS)." || true
gh release create "staff-v$STAFF_VER" "$STAGE"/DDA-SUPPORT-"$STAFF_VER"* --repo "$DL_REPO" --title "DDA SUPPORT $STAFF_VER" --notes "DDA SUPPORT $STAFF_VER (medewerker, build $STAFF_CODE, automatische publicatie $TS)." || true
gh release create "tv-v$TV_VER" "$STAGE"/DDA-TV-RECEIVER-"$TV_VER"* --repo "$DL_REPO" --title "DDA TV Receiver $TV_VER" --notes "DDA TV Receiver $TV_VER (Android TV, build $TV_CODE, automatische publicatie $TS)." || true
gh release create "ask-for-me-lite-v$AFM_VER" "$STAGE"/ASK-FOR-ME-LITE-"$AFM_VER"* --repo "$DL_REPO" --title "ASK FOR ME LITE $AFM_VER" --notes "ASK FOR ME LITE $AFM_VER (Android, build $AFM_CODE, automatische publicatie $TS)." || true
gh release create "support-lite-v$SL_VER" "$STAGE"/SUPPORT-LITE-"$SL_VER"* --repo "$DL_REPO" --title "SUPPORT LITE $SL_VER" --notes "SUPPORT LITE $SL_VER (Android, build $SL_CODE, automatische publicatie $TS)." || true

log "updating download site"
cd "$SITE"
python3 - "$APP_VER" "$APP_CODE" "$STAFF_VER" "$STAFF_CODE" "$TV_VER" "$TV_CODE" "$AFM_VER" "$AFM_CODE" "$SL_VER" "$SL_CODE" "$DATE" <<'PY'
import json, sys, re
app_v, app_c, staff_v, staff_c, tv_v, tv_c, afm_v, afm_c, sl_v, sl_c, date = sys.argv[1:12]
with open('versions.json',encoding='utf-8') as f:
    d=json.load(f)
d['android_customer'].update({"version":app_v,"code":int(app_c),"title":f"ASK FOR HELP {app_v}","date":date,
  "page":f"https://github.com/Deus73/digital-dope-support-downloads/releases/tag/v{app_v}",
  "universal":f"https://github.com/Deus73/digital-dope-support-downloads/releases/download/v{app_v}/ASK-HELP-DDA-{app_v}.apk",
  "arm64":f"https://github.com/Deus73/digital-dope-support-downloads/releases/download/v{app_v}/ASK-HELP-DDA-{app_v}-arm64-v8a.apk",
  "armv7":f"https://github.com/Deus73/digital-dope-support-downloads/releases/download/v{app_v}/ASK-HELP-DDA-{app_v}-armeabi-v7a.apk",
  "download":f"https://github.com/Deus73/digital-dope-support-downloads/releases/download/v{app_v}/ASK-HELP-DDA-{app_v}.apk"})
d['android_staff'].update({"version":staff_v,"code":int(staff_c),"title":f"DDA SUPPORT {staff_v}","date":date,
  "page":f"https://github.com/Deus73/digital-dope-support-downloads/releases/tag/staff-v{staff_v}",
  "universal":f"https://github.com/Deus73/digital-dope-support-downloads/releases/download/staff-v{staff_v}/DDA-SUPPORT-{staff_v}.apk",
  "arm64":f"https://github.com/Deus73/digital-dope-support-downloads/releases/download/staff-v{staff_v}/DDA-SUPPORT-{staff_v}-arm64-v8a.apk",
  "armv7":f"https://github.com/Deus73/digital-dope-support-downloads/releases/download/staff-v{staff_v}/DDA-SUPPORT-{staff_v}-armeabi-v7a.apk",
  "download":f"https://github.com/Deus73/digital-dope-support-downloads/releases/download/staff-v{staff_v}/DDA-SUPPORT-{staff_v}.apk"})
d['android_tv_receiver'].update({"version":tv_v,"code":int(tv_c),"title":f"DDA TV Receiver {tv_v}","date":date,
  "page":f"https://github.com/Deus73/digital-dope-support-downloads/releases/tag/tv-v{tv_v}",
  "download":f"https://github.com/Deus73/digital-dope-support-downloads/releases/download/tv-v{tv_v}/DDA-TV-RECEIVER-{tv_v}.apk"})
d.setdefault('android_ask_for_me_lite', {})
d['android_ask_for_me_lite'].update({"version":afm_v,"code":int(afm_c),"title":f"ASK FOR ME LITE {afm_v}","date":date,
  "page":f"https://github.com/Deus73/digital-dope-support-downloads/releases/tag/ask-for-me-lite-v{afm_v}",
  "download":f"https://github.com/Deus73/digital-dope-support-downloads/releases/download/ask-for-me-lite-v{afm_v}/ASK-FOR-ME-LITE-{afm_v}.apk"})
d.setdefault('android_support_lite', {})
d['android_support_lite'].update({"version":sl_v,"code":int(sl_c),"title":f"SUPPORT LITE {sl_v}","date":date,
  "page":f"https://github.com/Deus73/digital-dope-support-downloads/releases/tag/support-lite-v{sl_v}",
  "download":f"https://github.com/Deus73/digital-dope-support-downloads/releases/download/support-lite-v{sl_v}/SUPPORT-LITE-{sl_v}.apk"})
with open('versions.json','w',encoding='utf-8') as f:
    json.dump(d,f,indent=2,ensure_ascii=False); f.write('\n')
print('versions.json updated')
PY
# best-effort index.html text updates
python3 - "$APP_VER" "$APP_CODE" "$STAFF_VER" "$STAFF_CODE" "$TV_VER" "$TV_CODE" "$AFM_VER" "$AFM_CODE" "$SL_VER" "$SL_CODE" "$DATE" <<'PY'
import re,sys
app_v,app_c,staff_v,staff_c,tv_v,tv_c,afm_v,afm_c,sl_v,sl_c,date=sys.argv[1:12]
try:
  s=open('index.html',encoding='utf-8').read()
  s=re.sub(r'ASK FOR HELP \d+\.\d+\.\d+', f'ASK FOR HELP {app_v}', s)
  s=re.sub(r'DDA SUPPORT \d+\.\d+\.\d+', f'DDA SUPPORT {staff_v}', s)
  s=re.sub(r'DDA TV Receiver \d+\.\d+\.\d+', f'DDA TV Receiver {tv_v}', s)
  s=re.sub(r'ASK FOR ME LITE \d+\.\d+\.\d+', f'ASK FOR ME LITE {afm_v}', s)
  s=re.sub(r'SUPPORT LITE \d+\.\d+\.\d+', f'SUPPORT LITE {sl_v}', s)
  open('index.html','w',encoding='utf-8').write(s)
  print('index.html updated')
except Exception as e:
  print('index.html skip',e)
PY

log "smoke test"
"$ROOT/tools/release-smoke-test.sh" "$APP_VER" "$APP_CODE" "$STAFF_VER" "$STAFF_CODE" "$TV_VER" "$TV_CODE" "$AFM_VER" "$AFM_CODE" "$SL_VER" "$SL_CODE" "$SITE" || { log "SMOKE TEST FAILED - aborting publish"; exit 1; }

git add versions.json index.html 2>/dev/null || true
if ! git diff --cached --quiet 2>/dev/null; then
  git -c user.name="Deus73" -c user.email="Deus73@users.noreply.github.com" commit -m "Publish $APP_VER / $STAFF_VER / $TV_VER ($DATE)" || true
  git push || true
fi

log "syncing Firestore"
cd "$ROOT"
timeout 300 "$NODE" tools/sync-app-releases.cjs || log "Firestore sync failed (check firebase-tools/tokens)"

rm -rf "$STAGE"
log "done"
