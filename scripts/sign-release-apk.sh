#!/usr/bin/env bash
set -euo pipefail

if [[ $# != 3 ]]; then
    echo "Usage: $0 unsigned-apk tag output-apk" >&2
    exit 2
fi

unsigned_apk="$1"
tag="$2"
output_apk="$3"
build_tools="${ANDROID_HOME:?Set ANDROID_HOME}/build-tools/35.0.0"
if [[ ! "$tag" =~ ^v[0-9]+\.[0-9]+\.[0-9]+([-+][A-Za-z0-9._-]+)?$ ]]; then
    echo "Invalid Android release tag: $tag" >&2
    exit 2
fi
: "${RUVI_KEYSTORE_BASE64:?Missing release keystore}"
: "${RUVI_KEYSTORE_PASSWORD:?Missing keystore password}"
: "${RUVI_KEY_ALIAS:?Missing release key alias}"
: "${RUVI_KEY_PASSWORD:?Missing release key password}"
: "${RUVI_CERT_SHA256:?Missing release certificate SHA-256}"

expected="${RUVI_CERT_SHA256//:/}"
expected="${expected,,}"
if [[ ! "$expected" =~ ^[0-9a-f]{64}$ ]]; then
    echo "Invalid release certificate SHA-256" >&2
    exit 2
fi

metadata=$("$build_tools/aapt" dump badging "$unsigned_apk")
if ! grep -q "^package: name='io.github.ruvi.dictionary' " <<< "$metadata" ||
    grep -qx 'application-debuggable' <<< "$metadata"; then
    echo "Expected a non-debuggable RuVi Dictionary APK" >&2
    exit 1
fi
version=$(sed -n "s/^package:.* versionName='\([^']*\)'.*/\1/p" <<< "$metadata")
if [[ "$version" != "${tag#v}" ]]; then
    echo "Tag $tag does not match APK version $version" >&2
    exit 1
fi

umask 077
temp_dir=$(mktemp -d)
trap 'rm -rf -- "$temp_dir"' EXIT
printf '%s' "$RUVI_KEYSTORE_BASE64" | base64 --decode > "$temp_dir/release.keystore"
"$build_tools/zipalign" -P 16 -f 4 "$unsigned_apk" "$temp_dir/aligned.apk"
"$build_tools/apksigner" sign --ks "$temp_dir/release.keystore" --ks-key-alias "$RUVI_KEY_ALIAS" \
    --ks-pass env:RUVI_KEYSTORE_PASSWORD --key-pass env:RUVI_KEY_PASSWORD \
    --v4-signing-enabled false --out "$temp_dir/signed.apk" "$temp_dir/aligned.apk"

actual=$("$build_tools/apksigner" verify --print-certs "$temp_dir/signed.apk" |
    awk '/^Signer #1 certificate SHA-256 digest:/ { print $NF }')
if [[ "${actual,,}" != "$expected" ]]; then
    echo "APK signer does not match the configured release certificate" >&2
    exit 1
fi
mv -- "$temp_dir/signed.apk" "$output_apk"
