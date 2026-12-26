#!/bin/bash
# Signs an APK: sign-apk.sh <unsigned.apk> <signed.apk>. Also writes <signed.apk>.sha256.
# From the environment: KEYSTORE (a file), KEYSTORE_PASSWORD, KEY_PASSWORD, KEY_ALIAS, and CERTIFICATE, the SHA-256 the
# signing certificate must have. The passwords reach apksigner through its environment, never on a command line.
set -euo pipefail

unsigned="$1"
signed="$2"
tools="$(find "$ANDROID_HOME/build-tools" -mindepth 1 -maxdepth 1 -type d | sort -V | tail -1)"

mkdir -p "$(dirname "$signed")"
aligned="$(mktemp -d)/aligned.apk"
"$tools/zipalign" -P 16 4 "$unsigned" "$aligned"
"$tools/apksigner" sign --ks "$KEYSTORE" --ks-key-alias "$KEY_ALIAS" \
  --v2-signing-enabled true --v3-signing-enabled true --min-sdk-version 24 \
  --ks-pass env:KEYSTORE_PASSWORD --key-pass env:KEY_PASSWORD --v4-signing-enabled false --out "$signed" "$aligned"
rm "$aligned"

"$tools/apksigner" verify --print-certs "$signed" > "$signed.certs"
found="$(sed -n 's/.*certificate SHA-256 digest: //p' "$signed.certs" | sort -u)"
rm "$signed.certs"
if [ "$found" != "$CERTIFICATE" ]; then
  echo "::error::The APK is signed with the certificate $found, not $CERTIFICATE."
  rm "$signed"
  exit 1
fi

cd "$(dirname "$signed")"
if command -v sha256sum > /dev/null; then sum=(sha256sum); else sum=(shasum -a 256); fi
"${sum[@]}" "$(basename "$signed")" > "$(basename "$signed").sha256"
cat "$(basename "$signed").sha256"
