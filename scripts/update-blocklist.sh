#!/bin/sh
# Memperbarui blocklist bawaan APK. Jalankan sebelum membuat rilis baru.
set -eu
cd "$(dirname "$0")/.."
url=$(sed -n 's/^adblock\.blocklistUrl=//p' gradle.properties)
target=app/src/main/assets/blocklist.txt
curl -fsSL --max-time 120 "$url" -o "$target.tmp"
mv "$target.tmp" "$target"
echo "$(grep -vc '^#' "$target") domain -> $target"
