#!/usr/bin/env bash
set -euo pipefail

ROOT="$(cd "$(dirname "${BASH_SOURCE[0]}")/.." && pwd)"
APP_VER="${1:-}"
APP_CODE="${2:-}"
STAFF_VER="${3:-}"
STAFF_CODE="${4:-}"
TV_VER="${5:-}"
TV_CODE="${6:-}"
AFM_VER="${7:-}"
AFM_CODE="${8:-}"
SL_VER="${9:-}"
SL_CODE="${10:-}"
SITE="${11:-$ROOT/../ask-for-help-dda}"

fail(){ echo "SMOKE FAIL: $*" >&2; exit 1; }
ok(){ echo "SMOKE OK: $*"; }

read_gradle(){ python3 - "$1" <<'PY'
import re,sys,pathlib
s=pathlib.Path(sys.argv[1]).read_text()
code=re.search(r'versionCode\s*=\s*(\d+)',s).group(1)
name=re.search(r'versionName\s*=\s*"([^"]+)"',s).group(1)
print(name,code)
PY
}

[[ -n "$APP_VER" ]] || read -r APP_VER APP_CODE < <(read_gradle "$ROOT/app/build.gradle.kts")
[[ -n "$STAFF_VER" ]] || read -r STAFF_VER STAFF_CODE < <(read_gradle "$ROOT/staff/build.gradle.kts")
[[ -n "$TV_VER" ]] || read -r TV_VER TV_CODE < <(read_gradle "$ROOT/tv/build.gradle.kts")
[[ -n "$AFM_VER" ]] || read -r AFM_VER AFM_CODE < <(read_gradle "$ROOT/askformelite/build.gradle.kts")
[[ -n "$SL_VER" ]] || read -r SL_VER SL_CODE < <(read_gradle "$ROOT/supportlite/build.gradle.kts")

echo "== Release smoke test =="
echo "app=$APP_VER/$APP_CODE staff=$STAFF_VER/$STAFF_CODE tv=$TV_VER/$TV_CODE askformelite=$AFM_VER/$AFM_CODE supportlite=$SL_VER/$SL_CODE"

# 1) Gradle versions
read -r g_app_v g_app_c < <(read_gradle "$ROOT/app/build.gradle.kts")
read -r g_staff_v g_staff_c < <(read_gradle "$ROOT/staff/build.gradle.kts")
read -r g_tv_v g_tv_c < <(read_gradle "$ROOT/tv/build.gradle.kts")
read -r g_afm_v g_afm_c < <(read_gradle "$ROOT/askformelite/build.gradle.kts")
read -r g_sl_v g_sl_c < <(read_gradle "$ROOT/supportlite/build.gradle.kts")
[[ "$g_app_v" == "$APP_VER" && "$g_app_c" == "$APP_CODE" ]] || fail "app gradle mismatch: $g_app_v/$g_app_c"
[[ "$g_staff_v" == "$STAFF_VER" && "$g_staff_c" == "$STAFF_CODE" ]] || fail "staff gradle mismatch: $g_staff_v/$g_staff_c"
[[ "$g_tv_v" == "$TV_VER" && "$g_tv_c" == "$TV_CODE" ]] || fail "tv gradle mismatch: $g_tv_v/$g_tv_c"
[[ "$g_afm_v" == "$AFM_VER" && "$g_afm_c" == "$AFM_CODE" ]] || fail "askformelite gradle mismatch: $g_afm_v/$g_afm_c"
[[ "$g_sl_v" == "$SL_VER" && "$g_sl_c" == "$SL_CODE" ]] || fail "supportlite gradle mismatch: $g_sl_v/$g_sl_c"
ok "Gradle versies komen overeen"

# 2) APKs present and non-empty
for apk in "$ROOT/app/build/outputs/apk/release/app-release.apk" "$ROOT/staff/build/outputs/apk/release/staff-release.apk" "$ROOT/tv/build/outputs/apk/release/tv-release.apk" "$ROOT/askformelite/build/outputs/apk/release/askformelite-release.apk" "$ROOT/supportlite/build/outputs/apk/release/supportlite-release.apk"; do
  [[ -s "$apk" ]] || fail "APK ontbreekt of leeg: $apk"
done
ok "Release APKs aanwezig"

# 3) versions.json valid and contains expected versions
VJSON="$SITE/versions.json"
[[ -f "$VJSON" ]] || fail "versions.json ontbreekt: $VJSON"
python3 - "$VJSON" "$APP_VER" "$APP_CODE" "$STAFF_VER" "$STAFF_CODE" "$TV_VER" "$TV_CODE" "$AFM_VER" "$AFM_CODE" "$SL_VER" "$SL_CODE" <<'PY'
import json,sys
p,app_v,app_c,staff_v,staff_c,tv_v,tv_c,afm_v,afm_c,sl_v,sl_c=sys.argv[1:12]
d=json.load(open(p,encoding='utf-8'))
def check(key,ver,code,prefix):
    x=d.get(key) or {}
    assert x.get('version')==ver, f'{key}.version {x.get("version")} != {ver}'
    assert int(x.get('code',-1))==int(code), f'{key}.code {x.get("code")} != {code}'
    for f in ('page','download'):
        u=x.get(f,'')
        assert u.startswith('https://github.com/Deus73/digital-dope-support-downloads/releases/'), f'{key}.{f} ongeldig: {u}'
    assert prefix in x.get('download',''), f'{key}.download mist {prefix}'
check('android_customer',app_v,app_c,f'ASK-HELP-DDA-{app_v}.apk')
check('android_staff',staff_v,staff_c,f'DDA-SUPPORT-{staff_v}.apk')
check('android_tv_receiver',tv_v,tv_c,f'DDA-TV-RECEIVER-{tv_v}.apk')
check('android_ask_for_me_lite',afm_v,afm_c,f'ASK-FOR-ME-LITE-{afm_v}.apk')
check('android_support_lite',sl_v,sl_c,f'SUPPORT-LITE-{sl_v}.apk')
print('ok')
PY
ok "versions.json geldig en bevat verwachte versies/URLs"

# 4) sync script parseable and firebase token present
NODE_BIN="$(command -v node || command -v nodejs || true)"
[[ -z "$NODE_BIN" && -x /usr/lib/goose/resources/bin/node ]] && NODE_BIN=/usr/lib/goose/resources/bin/node
[[ -n "$NODE_BIN" ]] || fail "node niet gevonden"
"$NODE_BIN" --check "$ROOT/tools/sync-app-releases.cjs" >/dev/null
ok "sync-app-releases.cjs syntax OK"
FBTOK="$HOME/.config/configstore/firebase-tools.json"
[[ -f "$FBTOK" ]] || fail "Firebase token ontbreekt: $FBTOK"
ok "Firebase token aanwezig"

echo "SMOKE PASS"
