#!/usr/bin/env bash
# Bouwt het Tizen-widget (.wgt) voor ASK HELP DDA TV.
# Ondertekening voor een Samsung-tv gaat met Tizen Studio en een Samsung-certificaat.
set -euo pipefail

root="$(cd "$(dirname "${BASH_SOURCE[0]}")/.." && pwd)"
src="$root/tizen"
dist="$root/build/tizen"
version="$(sed -n 's/^[[:space:]]*version="\([^"]*\)".*/\1/p' "$src/config.xml" | head -1)"
name="ASK-HELP-DDA-TV-${version}.wgt"

mkdir -p "$dist"
rm -f "$dist/$name" "$dist/ASK-HELP-DDA-TV-${version}-source.zip"

(
    cd "$src"
    zip -qr "$dist/$name" . \
        -x 'README.md' 'test/*' '*.log' '.DS_Store'
    zip -qr "$dist/ASK-HELP-DDA-TV-${version}-source.zip" . \
        -x '*.log' '.DS_Store'
)

if command -v tizen >/dev/null 2>&1 && [ -n "${TIZEN_PROFILE:-}" ]; then
    echo "Ondertekenen met Tizen-profiel $TIZEN_PROFILE…"
    tizen package -t wgt -s "$TIZEN_PROFILE" -o "$dist" "$src"
fi

echo "Gebouwd: $dist/$name"
sha256sum "$dist/$name"
